package com.example.updater

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.util.PhotoAttachmentUtils
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

@JsonClass(generateAdapter = true)
data class UpdateManifest(
    val versionCode: Int,
    val versionName: String,
    val changelog: String = "",
    val apkUrl: String
)

object AppUpdater {
    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }
    private val manifestAdapter by lazy {
        moshi.adapter(UpdateManifest::class.java)
    }

    fun parseUpdateManifest(json: String): UpdateManifest? {
        return try {
            val parsed = manifestAdapter.fromJson(json) ?: return null
            if (parsed.versionCode <= 0 || parsed.versionName.isBlank() || parsed.apkUrl.isBlank()) {
                null
            } else {
                parsed
            }
        } catch (_: Exception) {
            null
        }
    }

    fun isNewerVersion(
        remoteVersionCode: Int,
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ): Boolean = remoteVersionCode > currentVersionCode

    fun isValidHttpsUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith("https://", ignoreCase = true) && trimmed.length > 10
    }

    fun isOnWifi(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val activeNetwork = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        } catch (_: Exception) {
            false
        }
    }

    suspend fun checkForUpdate(manifestUrl: String): Result<UpdateManifest?> = withContext(Dispatchers.IO) {
        val cleanedUrl = manifestUrl.trim()
        if (!isValidHttpsUrl(cleanedUrl)) {
            return@withContext Result.failure(IllegalArgumentException("Update manifest URL must use HTTPS."))
        }
        if (cleanedUrl.contains("YOUR_GITHUB_USERNAME", ignoreCase = true)) {
            return@withContext Result.failure(
                IllegalStateException("Configure your GitHub repository URL in Settings -> About & Updates.")
            )
        }
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(cleanedUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                instanceFollowRedirects = true
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException("Update check failed (HTTP $code)."))
            }
            val json = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val manifest = parseUpdateManifest(json)
                ?: return@withContext Result.failure(IllegalStateException("Invalid version.json manifest format."))
            if (isNewerVersion(manifest.versionCode)) {
                Result.success(manifest)
            } else {
                Result.success(null)
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    suspend fun downloadApk(
        context: Context,
        apkUrl: String,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val cleanedUrl = apkUrl.trim()
        if (!isValidHttpsUrl(cleanedUrl)) {
            return@withContext Result.failure(IllegalArgumentException("APK download URL must use HTTPS."))
        }
        var connection: HttpURLConnection? = null
        try {
            val updatesDir = File(context.cacheDir, "updates").apply {
                if (!exists()) mkdirs()
            }
            val destFile = File(updatesDir, "meddesk-update.apk")
            if (destFile.exists()) {
                destFile.delete()
            }

            connection = (URL(cleanedUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                requestMethod = "GET"
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException("APK download failed (HTTP $code)."))
            }

            val totalBytes = connection.contentLengthLong
            var downloadedBytes = 0L
            var lastReportedPct = -1

            connection.inputStream.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        if (totalBytes > 0L) {
                            val pct = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastReportedPct) {
                                lastReportedPct = pct
                                withContext(Dispatchers.Main) { onProgress(pct) }
                            }
                        }
                    }
                    output.flush()
                }
            }
            if (!destFile.exists() || destFile.length() < 1024L) {
                destFile.delete()
                return@withContext Result.failure(IllegalStateException("Downloaded APK file is incomplete."))
            }
            withContext(Dispatchers.Main) { onProgress(100) }
            Result.success(destFile)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    fun canInstallUnknownApps(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun createUnknownSourcesSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Result<Unit> {
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                PhotoAttachmentUtils.fileProviderAuthority(context),
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

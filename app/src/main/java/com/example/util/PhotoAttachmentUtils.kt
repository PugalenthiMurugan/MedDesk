package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

@JsonClass(generateAdapter = true)
data class PhotoAttachment(
    val path: String,
    val caption: String = ""
)

object PhotoAttachmentUtils {
    private const val TAG = "PhotoAttachmentUtils"
    const val MAX_PHOTOS_PER_TASK = 3
    private const val PHOTOS_DIR = "task_photos"
    private const val MAX_DIMENSION_PX = 1280
    private const val JPEG_QUALITY = 80

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val attachmentListType by lazy {
        Types.newParameterizedType(List::class.java, PhotoAttachment::class.java)
    }

    private val attachmentListAdapter by lazy {
        moshi.adapter<List<PhotoAttachment>>(attachmentListType)
    }

    fun serializePhotoAttachments(attachments: List<PhotoAttachment>): String {
        val cleaned = attachments
            .mapNotNull { item ->
                val trimmedPath = item.path.trim()
                if (trimmedPath.isEmpty()) null
                else PhotoAttachment(path = trimmedPath, caption = item.caption.trim())
            }
            .take(MAX_PHOTOS_PER_TASK)
        if (cleaned.isEmpty()) return ""
        return attachmentListAdapter.toJson(cleaned)
    }

    fun parsePhotoAttachments(raw: String?): List<PhotoAttachment> {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return emptyList()

        if (trimmed.startsWith("[")) {
            val parsed = runCatching { attachmentListAdapter.fromJson(trimmed) }.getOrNull()
            if (parsed != null) {
                return parsed
                    .mapNotNull { item ->
                        val p = item.path.trim()
                        if (p.isEmpty()) null else PhotoAttachment(path = p, caption = item.caption.trim())
                    }
                    .take(MAX_PHOTOS_PER_TASK)
            }
        }

        // Backwards compatibility for legacy pipe/comma/newline separated path strings
        return trimmed.split('|', ',', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(MAX_PHOTOS_PER_TASK)
            .map { PhotoAttachment(path = it, caption = "") }
    }

    fun fileProviderAuthority(context: Context): String = "${context.packageName}.fileprovider"

    fun ensureTaskPhotosDir(context: Context): File = ensurePhotosDir(context)

    private fun ensurePhotosDir(context: Context): File {
        val dir = File(context.filesDir, PHOTOS_DIR)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun createTempCameraFileAndUri(context: Context): Pair<File, Uri> {
        val dir = ensurePhotosDir(context)
        val tempFile = File(dir, "cam_tmp_${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(context, fileProviderAuthority(context), tempFile)
        return tempFile to uri
    }

    suspend fun compressAndSavePhoto(
        context: Context,
        sourceUri: Uri
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val decodedBitmap = decodeUriToScaledBitmap(context, sourceUri)
            val destDir = ensurePhotosDir(context)
            val destFile = File(destDir, "photo_${UUID.randomUUID()}.jpg")
            try {
                FileOutputStream(destFile).use { out ->
                    if (!decodedBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
                        throw IllegalStateException("Failed to compress JPEG image.")
                    }
                    out.flush()
                }
            } finally {
                decodedBitmap.recycle()
            }
            Result.success(destFile.absolutePath)
        } catch (err: Throwable) {
            Log.e(TAG, "Failed to read or save photo from uri=$sourceUri", err)
            val detail = err.localizedMessage?.takeIf { it.isNotBlank() } ?: err.javaClass.simpleName
            Result.failure(IllegalStateException("Unable to read image ($detail)"))
        }
    }

    private fun decodeUriToScaledBitmap(context: Context, sourceUri: Uri): Bitmap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val source = ImageDecoder.createSource(context.contentResolver, sourceUri)
                return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val width = info.size.width
                    val height = info.size.height
                    val largest = max(width, height)
                    if (largest > MAX_DIMENSION_PX && largest > 0) {
                        val ratio = MAX_DIMENSION_PX.toFloat() / largest.toFloat()
                        val targetW = (width * ratio).toInt().coerceAtLeast(1)
                        val targetH = (height * ratio).toInt().coerceAtLeast(1)
                        decoder.setTargetSize(targetW, targetH)
                    }
                }
            } catch (decoderError: Throwable) {
                Log.w(TAG, "ImageDecoder failed for uri=$sourceUri; falling back to BitmapFactory", decoderError)
            }
        }

        val orientation = readExifOrientation(context, sourceUri)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(sourceUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: throw IllegalStateException("ContentResolver could not open image stream.")

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IllegalStateException("Unsupported, empty, or unreadable image file.")
        }

        val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION_PX)
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(sourceUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: throw IllegalStateException("BitmapFactory could not decode image stream.")

        val rotated = applyExifOrientation(decoded, orientation)
        if (rotated !== decoded) {
            decoded.recycle()
        }

        val scaled = scaleDownIfNeeded(rotated, MAX_DIMENSION_PX)
        if (scaled !== rotated) {
            rotated.recycle()
        }
        return scaled
    }

    suspend fun decodeBitmapForDisplay(
        path: String,
        maxDimensionPx: Int
    ): Bitmap? = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.exists() || !file.isFile) return@withContext null
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimensionPx)
            val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeFile(file.absolutePath, options)
        } catch (oom: OutOfMemoryError) {
            Log.e(TAG, "Out of memory decoding photo at $path", oom)
            null
        } catch (err: Exception) {
            Log.e(TAG, "Failed decoding photo at $path", err)
            null
        }
    }

    fun deleteInternalFileSafely(context: Context, file: File) {
        try {
            val allowedRoot = ensurePhotosDir(context).canonicalPath + File.separator
            if (file.canonicalPath.startsWith(allowedRoot) && file.exists()) {
                file.delete()
            }
        } catch (_: Exception) {
            // Best-effort cleanup
        }
    }

    fun deleteInternalPhotoPathSafely(context: Context, path: String) {
        if (path.isBlank()) return
        deleteInternalFileSafely(context, File(path))
    }

    fun deleteUnusedPhotoPaths(
        photosDir: File,
        candidatePaths: Collection<String>,
        stillReferencedPaths: Set<String>
    ): Int {
        if (candidatePaths.isEmpty()) return 0
        val allowedRoot = runCatching { photosDir.canonicalPath + File.separator }.getOrNull() ?: return 0
        var deletedCount = 0
        candidatePaths.distinct().forEach { rawPath ->
            val trimmed = rawPath.trim()
            if (trimmed.isNotEmpty() && trimmed !in stillReferencedPaths) {
                runCatching {
                    val file = File(trimmed)
                    if (file.canonicalPath.startsWith(allowedRoot) && file.exists() && file.isFile) {
                        if (file.delete()) deletedCount++
                    }
                }
            }
        }
        return deletedCount
    }

    private fun readExifOrientation(context: Context, uri: Uri): Int {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        val largest = max(width, height)
        if (largest > maxDim) {
            while ((largest / inSampleSize) > maxDim * 2) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / largest.toFloat()
        val targetW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}

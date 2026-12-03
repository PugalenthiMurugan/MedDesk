package com.example.data.backup

import android.content.Context
import android.net.Uri
import com.example.util.PhotoAttachmentUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ExtractedBackupBundle(
    val payloadJson: String,
    val photosRestored: Int
)

object BackupZipHelper {
    const val ZIP_MIME_TYPE = "application/zip"
    const val BACKUP_JSON_ENTRY = "backup.json"
    const val PHOTOS_FOLDER_PREFIX = "task_photos/"
    private const val MAX_JSON_BYTES = 25 * 1024 * 1024
    private const val MAX_PHOTO_BYTES = 20 * 1024 * 1024

    suspend fun exportZipToUri(
        context: Context,
        uri: Uri,
        backupJson: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val photosDir = PhotoAttachmentUtils.ensureTaskPhotosDir(context)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                val count = writeZipBackupToStream(
                    backupJson = backupJson,
                    photosDir = photosDir,
                    outputStream = out
                )
                Result.success(count)
            } ?: Result.failure(IllegalStateException("Unable to open output stream for ZIP backup."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun writeZipBackupToStream(
        backupJson: String,
        photosDir: File,
        outputStream: OutputStream
    ): Int {
        var photoCount = 0
        ZipOutputStream(outputStream).use { zos ->
            zos.putNextEntry(ZipEntry(BACKUP_JSON_ENTRY))
            zos.write(backupJson.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            val photoFiles = photosDir.listFiles()
                ?.filter { it.isFile && !it.name.startsWith("cam_tmp_") }
                ?.sortedBy { it.name }
                .orEmpty()

            photoFiles.forEach { photoFile ->
                zos.putNextEntry(ZipEntry("$PHOTOS_FOLDER_PREFIX${photoFile.name}"))
                FileInputStream(photoFile).use { fis ->
                    fis.copyTo(zos)
                }
                zos.closeEntry()
                photoCount++
            }
        }
        return photoCount
    }

    suspend fun readBackupFromUri(
        context: Context,
        uri: Uri,
        serializer: BackupSerializer
    ): Result<ExtractedBackupBundle> = withContext(Dispatchers.IO) {
        try {
            val photosDir = PhotoAttachmentUtils.ensureTaskPhotosDir(context)
            context.contentResolver.openInputStream(uri)?.use { rawStream ->
                val buffered = BufferedInputStream(rawStream)
                buffered.mark(4)
                val header = ByteArray(4)
                val read = buffered.read(header)
                buffered.reset()

                val isZip = read >= 2 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
                if (isZip) {
                    val bundle = extractZipBackupFromStream(buffered, photosDir, serializer)
                    Result.success(bundle)
                } else {
                    val json = buffered.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    if (serializer.fromJson(json) == null) {
                        return@withContext Result.failure(IllegalArgumentException("Invalid MedDesk backup file."))
                    }
                    Result.success(ExtractedBackupBundle(payloadJson = json, photosRestored = 0))
                }
            } ?: Result.failure(IllegalStateException("Unable to open selected backup file."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun extractZipBackupFromStream(
        inputStream: InputStream,
        targetPhotosDir: File,
        serializer: BackupSerializer
    ): ExtractedBackupBundle {
        if (!targetPhotosDir.exists()) {
            targetPhotosDir.mkdirs()
        }
        val canonicalRoot = targetPhotosDir.canonicalPath + File.separator
        var rawBackupJson: String? = null
        var photosRestored = 0

        ZipInputStream(inputStream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val entryName = entry.name.replace('\\', '/')
                if (!entry.isDirectory && !entryName.contains("..")) {
                    when {
                        entryName == BACKUP_JSON_ENTRY || entryName.endsWith("/$BACKUP_JSON_ENTRY") -> {
                            rawBackupJson = readBoundedBytes(zis, MAX_JSON_BYTES).toString(Charsets.UTF_8)
                        }
                        entryName.startsWith(PHOTOS_FOLDER_PREFIX) -> {
                            val fileName = entryName.removePrefix(PHOTOS_FOLDER_PREFIX).substringAfterLast('/')
                            if (fileName.isNotBlank() && !fileName.startsWith(".")) {
                                val destFile = File(targetPhotosDir, fileName)
                                if (destFile.canonicalPath.startsWith(canonicalRoot)) {
                                    val bytes = readBoundedBytes(zis, MAX_PHOTO_BYTES)
                                    FileOutputStream(destFile).use { fos ->
                                        fos.write(bytes)
                                    }
                                    photosRestored++
                                }
                            }
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val jsonText = rawBackupJson
            ?: throw IllegalArgumentException("ZIP backup is missing $BACKUP_JSON_ENTRY.")
        val parsed = serializer.fromJson(jsonText)
            ?: throw IllegalArgumentException("Invalid backup.json inside ZIP archive.")

        val remappedTasks = parsed.tasks.map { task ->
            val attachments = PhotoAttachmentUtils.parsePhotoAttachments(task.photoPaths)
            if (attachments.isEmpty()) {
                task
            } else {
                val remapped = attachments.map { item ->
                    val fileName = item.path.replace('\\', '/').substringAfterLast('/')
                    val localFile = File(targetPhotosDir, fileName)
                    if (fileName.isNotBlank() && localFile.exists()) {
                        item.copy(path = localFile.absolutePath)
                    } else {
                        item
                    }
                }
                task.copy(photoPaths = PhotoAttachmentUtils.serializePhotoAttachments(remapped))
            }
        }

        val remappedPayload = parsed.copy(tasks = remappedTasks)
        return ExtractedBackupBundle(
            payloadJson = serializer.toJson(remappedPayload),
            photosRestored = photosRestored
        )
    }

    private fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray {
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count <= 0) break
            total += count
            if (total > maxBytes) {
                throw IllegalArgumentException("Backup entry exceeds maximum supported size.")
            }
            out.write(buffer, 0, count)
        }
        return out.toByteArray()
    }
}

package com.chartis.core.storage

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.chartis.core.common.AppError
import com.chartis.core.common.DocumentFormat
import com.chartis.core.common.FormatUtils
import java.io.File

data class ImportedSourceMeta(
    val displayName: String,
    val mimeType: String?,
    val detectedFormat: DocumentFormat,
    val tempFile: File,
    val sizeBytes: Long,
    val sha256: String,
)

class SafExportImportManager(
    private val context: Context,
    private val fileRepository: FileRepository,
) {
    private val authority: String
        get() = "${context.packageName}.fileprovider"

    /**
     * Copies a content:// URI from SAF, Photo Picker, or ACTION_SEND into a temporary file,
     * inspects header magic bytes, checks non-empty content, and computes SHA-256.
     */
    fun stageImportFromUri(uri: Uri, tempDir: File): Result<ImportedSourceMeta> = runCatching {
        val resolver = context.contentResolver
        val reportedMime = runCatching { resolver.getType(uri) }.getOrNull()
        var displayName = "Imported_Document"
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    }
                }
            }
        }

        tempDir.mkdirs()
        val tempFile = File.createTempFile("import_", ".tmp", tempDir)
        try {
            val stream = try {
                resolver.openInputStream(uri)
            } catch (se: SecurityException) {
                throw AppError.PermissionDenied("URI_READ", "No permission to read the selected file.")
            } catch (e: Exception) {
                throw AppError.StorageUnavailable("Unable to open the selected file provider.", e)
            } ?: throw AppError.StorageUnavailable("File provider returned an empty stream.")

            stream.use { input ->
                fileRepository.copyInputToFile(input, tempFile)
            }
            if (tempFile.length() == 0L) {
                throw AppError.CorruptFile("The selected file is empty (0 bytes).")
            }
            val header = ByteArray(16)
            val headerRead = tempFile.inputStream().use { it.read(header) }
            val detected = FormatUtils.detectFormat(
                fileName = displayName,
                mimeType = reportedMime,
                header = if (headerRead > 0) header.copyOf(headerRead) else null,
            )
            val sha = FormatUtils.sha256Hex(tempFile)
            ImportedSourceMeta(
                displayName = displayName,
                mimeType = reportedMime ?: detected.mimeType,
                detectedFormat = detected,
                tempFile = tempFile,
                sizeBytes = tempFile.length(),
                sha256 = sha,
            )
        } catch (t: Throwable) {
            tempFile.delete()
            throw t
        }
    }

    fun exportToSafUri(sourceFile: File, destUri: Uri): Result<Long> = runCatching {
        if (!sourceFile.exists()) throw AppError.StorageUnavailable("Source file no longer exists.")
        val output = context.contentResolver.openOutputStream(destUri)
            ?: throw AppError.StorageUnavailable("Destination file could not be opened for writing.")
        output.use { out ->
            sourceFile.inputStream().use { input ->
                input.copyTo(out, bufferSize = 16 * 1024)
            }
        }
        sourceFile.length()
    }

    /**
     * Exports a PDF/document into user-visible MediaStore Downloads/Chartis (or Pictures/Chartis)
     * without requiring legacy WRITE_EXTERNAL_STORAGE on Android 10+.
     */
    fun exportToPublicStorage(
        sourceFile: File,
        displayNameWithExt: String,
        mimeType: String,
        isImage: Boolean = false,
    ): Result<Uri> = runCatching {
        if (!sourceFile.exists()) throw AppError.StorageUnavailable("Source file missing.")
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayNameWithExt)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rootDir = if (isImage) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_DOWNLOADS
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$rootDir/Chartis")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val collection = if (isImage) {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Downloads.EXTERNAL_CONTENT_URI
        }
        val uri = resolver.insert(collection, values)
            ?: throw AppError.StorageUnavailable("Failed to allocate destination file in device storage.")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out, bufferSize = 16 * 1024) }
            } ?: throw AppError.StorageUnavailable("Failed to open destination stream.")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

    fun createShareUri(file: File): Uri = FileProvider.getUriForFile(context, authority, file)

    fun createShareIntent(file: File, mimeType: String, title: String): Intent {
        val uri = createShareUri(file)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, "Share $title")
    }

    fun createOpenWithIntent(file: File, mimeType: String): Intent {
        val uri = createShareUri(file)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(viewIntent, "Open with installed app")
    }
}

package com.chartis.core.storage

import android.content.Context
import android.os.StatFs
import com.chartis.core.common.AppError
import java.io.File
import java.io.InputStream

data class StorageStats(
    val documentsBytes: Long,
    val originalsBytes: Long,
    val thumbnailsBytes: Long,
    val vaultBytes: Long,
    val draftsBytes: Long,
    val cacheBytes: Long,
    val deviceAvailableBytes: Long,
) {
    val totalManagedBytes: Long
        get() = documentsBytes + originalsBytes + thumbnailsBytes + vaultBytes + draftsBytes + cacheBytes
}

/**
 * Owns all app-private document, original, page, thumbnail, signature, draft, and vault directories.
 */
class FileRepository(private val context: Context) {

    val documentsDir: File get() = File(context.filesDir, "documents").apply { mkdirs() }
    val originalsDir: File get() = File(context.filesDir, "originals").apply { mkdirs() }
    val thumbnailsDir: File get() = File(context.filesDir, "thumbnails").apply { mkdirs() }
    val pagesDir: File get() = File(context.filesDir, "pages").apply { mkdirs() }
    val originalPagesDir: File get() = File(context.filesDir, "original_pages").apply { mkdirs() }
    val vaultDir: File get() = File(context.filesDir, "vault").apply { mkdirs() }
    val signaturesDir: File get() = File(context.filesDir, "signatures").apply { mkdirs() }
    val draftsDir: File get() = File(context.filesDir, "drafts").apply { mkdirs() }

    fun resolveDocumentFile(relativeOrAbsolute: String): File {
        val f = File(relativeOrAbsolute)
        return if (f.isAbsolute) f else File(context.filesDir, relativeOrAbsolute)
    }

    fun toRelativePath(file: File): String {
        val base = context.filesDir.absolutePath
        val abs = file.absolutePath
        return if (abs.startsWith(base)) abs.removePrefix(base).trimStart(File.separatorChar) else abs
    }

    fun newDocumentFile(documentId: String, extension: String): File =
        File(documentsDir, "${documentId}.${extension.trimStart('.')}")

    fun newOriginalFile(documentId: String, extension: String): File =
        File(originalsDir, "${documentId}_orig.${extension.trimStart('.')}")

    fun newThumbnailFile(documentId: String): File =
        File(thumbnailsDir, "${documentId}.jpg")

    fun newPageFile(pageId: String, extension: String = "jpg"): File =
        File(pagesDir, "${pageId}.$extension")

    fun newOriginalPageFile(pageId: String, extension: String = "jpg"): File =
        File(originalPagesDir, "${pageId}_orig.$extension")

    fun newVaultFile(documentId: String): File =
        File(vaultDir, "${documentId}.chv")

    fun newSignatureFile(signatureId: String): File =
        File(signaturesDir, "${signatureId}.png")

    fun newDraftPageFile(draftId: String, pageId: String): File {
        val dir = File(draftsDir, draftId).apply { mkdirs() }
        return File(dir, "$pageId.jpg")
    }

    fun deleteDraftDir(draftId: String) {
        File(draftsDir, draftId).deleteRecursively()
    }

    fun writeAtomic(target: File, writeBlock: (File) -> Unit) {
        ensureEnoughSpace(minBytes = 2L * 1024L * 1024L)
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, "${target.name}.tmp")
        try {
            writeBlock(temp)
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
        } catch (t: Throwable) {
            temp.delete()
            throw t
        }
    }

    fun copyInputToFile(input: InputStream, target: File) {
        writeAtomic(target) { tmp ->
            tmp.outputStream().use { out ->
                input.copyTo(out, bufferSize = 16 * 1024)
            }
        }
    }

    fun ensureEnoughSpace(minBytes: Long) {
        val stat = StatFs(context.filesDir.absolutePath)
        if (stat.availableBytes < minBytes) {
            throw AppError.StorageUnavailable(
                "Available storage is critically low (${stat.availableBytes / (1024 * 1024)} MB free). Free up space and retry.",
            )
        }
    }

    fun computeStorageStats(): StorageStats {
        val stat = StatFs(context.filesDir.absolutePath)
        return StorageStats(
            documentsBytes = dirSize(documentsDir),
            originalsBytes = dirSize(originalsDir),
            thumbnailsBytes = dirSize(thumbnailsDir),
            vaultBytes = dirSize(vaultDir),
            draftsBytes = dirSize(draftsDir) + dirSize(pagesDir) + dirSize(originalPagesDir),
            cacheBytes = dirSize(context.cacheDir),
            deviceAvailableBytes = stat.availableBytes,
        )
    }

    fun deleteAllAppManagedData() {
        listOf(
            documentsDir,
            originalsDir,
            thumbnailsDir,
            pagesDir,
            originalPagesDir,
            vaultDir,
            signaturesDir,
            draftsDir,
        ).forEach { it.deleteRecursively() }
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { if (it.isFile) total += it.length() }
        return total
    }
}

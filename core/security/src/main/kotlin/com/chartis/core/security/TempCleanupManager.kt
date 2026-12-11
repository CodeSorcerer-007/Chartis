package com.chartis.core.security

import android.content.Context
import java.io.File

/**
 * Removes stale temporary processing files left behind by completed, failed, or crashed jobs.
 */
class TempCleanupManager(private val context: Context) {

    val processingTempDir: File
        get() = File(context.cacheDir, "chartis_tmp").apply { mkdirs() }

    val vaultPreviewDir: File
        get() = File(context.cacheDir, "chartis_vault_preview").apply { mkdirs() }

    fun createTempFile(prefix: String, suffix: String): File {
        processingTempDir.mkdirs()
        return File.createTempFile(prefix, suffix, processingTempDir)
    }

    fun cleanupStaleFiles(olderThanMillis: Long = 6L * 3600L * 1000L) {
        val now = System.currentTimeMillis()
        processingTempDir.listFiles()?.forEach { file ->
            if (now - file.lastModified() > olderThanMillis) {
                file.deleteRecursively()
            }
        }
        // Always clear decrypted vault previews on cold startup
        vaultPreviewDir.deleteRecursively()
    }

    fun cleanupAllTemp() {
        processingTempDir.deleteRecursively()
        vaultPreviewDir.deleteRecursively()
    }
}

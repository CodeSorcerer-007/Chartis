package com.chartis.core.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import com.chartis.core.common.AppError
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Thread-safe, bounded-memory PDF page & thumbnail renderer backed by Android's native [PdfRenderer].
 * Only one page is held open at a time behind a [Mutex], preventing native crashes on multi-core scrolls.
 */
class PdfPageRenderer(private val context: Context) {

    private val renderMutex = Mutex()
    private val cacheLock = Any()

    // Bounded 20 MB bitmap cache to keep memory smooth on mid-range phones.
    private val pageCache = object : LruCache<String, Bitmap>(20 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun clearCacheForFile(filePath: String) {
        synchronized(cacheLock) {
            val keys = pageCache.snapshot().keys.filter { it.startsWith("$filePath|") }
            keys.forEach { pageCache.remove(it) }
        }
    }

    fun clearAll() {
        synchronized(cacheLock) { pageCache.evictAll() }
    }

    suspend fun getPageCount(file: File): Result<Int> = renderMutex.withLock {
        runCatching {
            if (!file.exists() || file.length() == 0L) {
                throw AppError.CorruptFile("PDF file is missing or empty.")
            }
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer -> renderer.pageCount }
            }
        }
    }

    suspend fun renderPage(
        file: File,
        pageIndex: Int,
        targetWidthPx: Int,
        cacheable: Boolean = true,
    ): Result<Bitmap> = renderMutex.withLock {
        runCatching {
            val key = "${file.absolutePath}|${file.lastModified()}|$pageIndex|$targetWidthPx"
            if (cacheable) {
                synchronized(cacheLock) {
                    pageCache.get(key)?.takeIf { !it.isRecycled }?.let { return@runCatching it }
                }
            }

            if (!file.exists() || file.length() == 0L) {
                throw AppError.CorruptFile("PDF file is missing or empty.")
            }

            val bitmap = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (pageIndex !in 0 until renderer.pageCount) {
                        throw AppError.OperationFailed("ERR_PAGE_RANGE", "Page ${pageIndex + 1} is out of bounds.")
                    }
                    renderer.openPage(pageIndex).use { page ->
                        val safeWidth = targetWidthPx.coerceIn(120, 2200)
                        val ratio = safeWidth.toFloat() / max(page.width, 1)
                        val outH = (page.height * ratio).roundToInt().coerceIn(120, 3200)
                        val bmp = Bitmap.createBitmap(safeWidth, outH, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(android.graphics.Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }
            }

            if (cacheable) {
                synchronized(cacheLock) {
                    pageCache.put(key, bitmap)
                }
            }
            bitmap
        }
    }
}

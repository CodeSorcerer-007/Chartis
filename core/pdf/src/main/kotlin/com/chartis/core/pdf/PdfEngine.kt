package com.chartis.core.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.chartis.core.common.AppError
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentInformation
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDChoice
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Full-featured offline PDF engine built on PDFBox-Android + native PdfRenderer.
 * Never overwrites source files unless caller explicitly targets a new output file.
 */
class PdfEngine(private val context: Context) {

    @Volatile
    private var initialized = false

    fun ensureInitialized() {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    initialized = true
                }
            }
        }
    }

    fun createPdfFromImages(
        pages: List<PdfCreatePageInput>,
        destFile: File,
        pageSize: PdfPageSize = PdfPageSize.A4,
        orientation: PdfPageOrientation = PdfPageOrientation.AUTO,
        jpegQuality: Int = 85,
        embedOcrTextLayer: Boolean = true,
        title: String? = null,
    ): Result<File> = runCatching {
        ensureInitialized()
        require(pages.isNotEmpty()) { "At least one page is required to create a PDF." }
        destFile.parentFile?.mkdirs()

        PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { doc ->
            if (!title.isNullOrBlank()) {
                doc.documentInformation = PDDocumentInformation().apply { this.title = title }
            }
            val font = PDType1Font.HELVETICA

            for (item in pages) {
                val bmp = decodeBoundedBitmap(item.imageFile, 2400)
                try {
                    val imgW = bmp.width.toFloat()
                    val imgH = bmp.height.toFloat()
                    val targetRect = resolvePageRect(pageSize, orientation, imgW, imgH)
                    val page = PDPage(targetRect)
                    doc.addPage(page)

                    val pdImg = JPEGFactory.createFromImage(doc, bmp, (jpegQuality / 100f).coerceIn(0.35f, 0.98f))
                    val scale = min(targetRect.width / imgW, targetRect.height / imgH)
                    val drawW = imgW * scale
                    val drawH = imgH * scale
                    val drawX = (targetRect.width - drawW) / 2f
                    val drawY = (targetRect.height - drawH) / 2f

                    PDPageContentStream(doc, page).use { cs ->
                        // Draw invisible OCR text layer FIRST or with RenderingMode.NEITHER so text is selectable & searchable
                        val ocr = item.ocrResult
                        if (embedOcrTextLayer && ocr != null && ocr.lines.isNotEmpty()) {
                            cs.beginText()
                            cs.setRenderingMode(RenderingMode.NEITHER)
                            for (line in ocr.lines) {
                                for (word in line.words) {
                                    val clean = toWinAnsiSafe(word.text)
                                    if (clean.isBlank()) continue
                                    val wordBoxH = ((word.bottom - word.top) * drawH).coerceIn(4f, 64f)
                                    val wordX = drawX + word.left * drawW
                                    val wordY = drawY + (1f - word.bottom) * drawH
                                    cs.setFont(font, wordBoxH * 0.85f)
                                    cs.setTextMatrix(Matrix.getTranslateInstance(wordX, wordY))
                                    cs.showText(clean)
                                }
                            }
                            cs.endText()
                        }
                        cs.setRenderingMode(RenderingMode.FILL)
                        cs.drawImage(pdImg, drawX, drawY, drawW, drawH)
                    }
                } finally {
                    bmp.recycle()
                }
            }
            saveAtomic(doc, destFile)
        }
        destFile
    }

    fun mergePdfs(sourceFiles: List<File>, destFile: File): Result<File> = runCatching {
        ensureInitialized()
        require(sourceFiles.size >= 2) { "Select at least two PDF files to merge." }
        destFile.parentFile?.mkdirs()
        val tempOut = File(destFile.parentFile, "${destFile.name}.tmp")
        val merger = PDFMergerUtility().apply {
            destinationFileName = tempOut.absolutePath
            sourceFiles.forEach { addSource(it) }
        }
        merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())
        replaceFile(tempOut, destFile)
        destFile
    }

    fun splitPdf(
        sourceFile: File,
        pageRangesZeroBased: List<IntRange>,
        destDir: File,
        baseName: String,
    ): Result<List<File>> = runCatching {
        ensureInitialized()
        destDir.mkdirs()
        val outputs = mutableListOf<File>()
        loadPdf(sourceFile, null).use { src ->
            pageRangesZeroBased.forEachIndexed { idx, range ->
                val outFile = File(destDir, "${baseName}_part${idx + 1}.pdf")
                PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { part ->
                    for (pIdx in range) {
                        if (pIdx in 0 until src.numberOfPages) {
                            part.importPage(src.getPage(pIdx))
                        }
                    }
                    if (part.numberOfPages > 0) {
                        saveAtomic(part, outFile)
                        outputs += outFile
                    }
                }
            }
        }
        if (outputs.isEmpty()) throw AppError.OperationFailed("ERR_SPLIT", "No valid pages matched the selected split ranges.")
        outputs
    }

    fun managePages(
        sourceFile: File,
        destFile: File,
        orderedZeroBasedIndices: List<Int>,
        rotationsByOutputIndex: Map<Int, Int> = emptyMap(),
        insertBlankAfterIndex: Set<Int> = emptySet(),
        cropMarginsNormalized: RectF? = null,
    ): Result<File> = runCatching {
        ensureInitialized()
        loadPdf(sourceFile, null).use { src ->
            PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { out ->
                orderedZeroBasedIndices.forEachIndexed { outIdx, srcIdx ->
                    if (srcIdx in 0 until src.numberOfPages) {
                        val imported = out.importPage(src.getPage(srcIdx))
                        val extraRot = rotationsByOutputIndex[outIdx] ?: 0
                        if (extraRot != 0) {
                            imported.rotation = (imported.rotation + extraRot) % 360
                        }
                        if (cropMarginsNormalized != null) {
                            val box = imported.cropBox ?: imported.mediaBox
                            val newBox = PDRectangle(
                                box.lowerLeftX + cropMarginsNormalized.left * box.width,
                                box.lowerLeftY + (1f - cropMarginsNormalized.bottom) * box.height,
                                (cropMarginsNormalized.width() * box.width).coerceAtLeast(36f),
                                (cropMarginsNormalized.height() * box.height).coerceAtLeast(36f),
                            )
                            imported.cropBox = newBox
                        }
                        if (outIdx in insertBlankAfterIndex) {
                            out.addPage(PDPage(imported.mediaBox))
                        }
                    }
                }
                if (out.numberOfPages == 0) throw AppError.OperationFailed("ERR_EMPTY", "Result PDF would have 0 pages.")
                saveAtomic(out, destFile)
            }
        }
        destFile
    }

    fun insertImagesOrPdfPages(
        basePdf: File,
        destFile: File,
        insertAfterPageIndex: Int,
        imageFilesToInsert: List<File> = emptyList(),
        pdfFileToInsert: File? = null,
    ): Result<File> = runCatching {
        ensureInitialized()
        loadPdf(basePdf, null).use { src ->
            PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { out ->
                val insertPoint = insertAfterPageIndex.coerceIn(-1, src.numberOfPages - 1)
                if (insertPoint == -1) {
                    appendInsertedContent(out, imageFilesToInsert, pdfFileToInsert)
                }
                for (i in 0 until src.numberOfPages) {
                    out.importPage(src.getPage(i))
                    if (i == insertPoint) {
                        appendInsertedContent(out, imageFilesToInsert, pdfFileToInsert)
                    }
                }
                saveAtomic(out, destFile)
            }
        }
        destFile
    }

    private fun appendInsertedContent(out: PDDocument, imageFiles: List<File>, extraPdf: File?) {
        for (imgFile in imageFiles) {
            val bmp = decodeBoundedBitmap(imgFile, 2400)
            try {
                val rect = resolvePageRect(PdfPageSize.A4, PdfPageOrientation.AUTO, bmp.width.toFloat(), bmp.height.toFloat())
                val page = PDPage(rect)
                out.addPage(page)
                val pdImg = JPEGFactory.createFromImage(out, bmp, 0.88f)
                val scale = min(rect.width / bmp.width, rect.height / bmp.height)
                val w = bmp.width * scale
                val h = bmp.height * scale
                PDPageContentStream(out, page).use { cs ->
                    cs.drawImage(pdImg, (rect.width - w) / 2f, (rect.height - h) / 2f, w, h)
                }
            } finally {
                bmp.recycle()
            }
        }
        if (extraPdf != null && extraPdf.exists()) {
            loadPdf(extraPdf, null).use { extra ->
                for (i in 0 until extra.numberOfPages) {
                    out.importPage(extra.getPage(i))
                }
            }
        }
    }

    fun exportPagesAsImages(
        sourceFile: File,
        destDir: File,
        baseName: String,
        pageIndicesZeroBased: List<Int>?,
        dpi: Int = 180,
        asPng: Boolean = false,
    ): Result<List<File>> = runCatching {
        destDir.mkdirs()
        val exported = mutableListOf<File>()
        ParcelFileDescriptor.open(sourceFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                val targets = pageIndicesZeroBased ?: (0 until renderer.pageCount).toList()
                val scale = (dpi / 72f).coerceIn(1f, 3.5f)
                for (idx in targets) {
                    if (idx !in 0 until renderer.pageCount) continue
                    renderer.openPage(idx).use { page ->
                        val w = (page.width * scale).roundToInt().coerceIn(200, 2600)
                        val h = (page.height * scale).roundToInt().coerceIn(200, 3400)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val ext = if (asPng) "png" else "jpg"
                        val outFile = File(destDir, "${baseName}_p${idx + 1}.$ext")
                        outFile.outputStream().use { out ->
                            bmp.compress(
                                if (asPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG,
                                92,
                                out,
                            )
                        }
                        bmp.recycle()
                        exported += outFile
                    }
                }
            }
        }
        exported
    }

    fun addWatermarkOrStamp(
        sourceFile: File,
        destFile: File,
        watermark: WatermarkConfig? = null,
        stamp: StampPreset? = null,
        customStampText: String? = null,
        stampPageIndex: Int? = null,
    ): Result<File> = runCatching {
        ensureInitialized()
        loadPdf(sourceFile, null).use { doc ->
            val font = PDType1Font.HELVETICA_BOLD
            for (i in 0 until doc.numberOfPages) {
                val page = doc.getPage(i)
                val box = page.cropBox ?: page.mediaBox
                if (watermark != null && (watermark.pageRange == null || i in watermark.pageRange)) {
                    val safeText = toWinAnsiSafe(watermark.text)
                    if (safeText.isNotBlank()) {
                        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                            val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = watermark.opacity.coerceIn(0.05f, 0.95f) }
                            cs.setGraphicsStateParameters(gs)
                            setColor(cs, watermark.colorArgb)
                            val fontSize = (38f * watermark.scale).coerceIn(12f, 110f)
                            cs.setFont(font, fontSize)
                            cs.beginText()
                            when (watermark.position) {
                                WatermarkPosition.CENTER_DIAGONAL -> {
                                    val tx = box.lowerLeftX + box.width * 0.22f
                                    val ty = box.lowerLeftY + box.height * 0.42f
                                    cs.setTextMatrix(Matrix.getRotateInstance(Math.toRadians(38.0), tx, ty))
                                }
                                WatermarkPosition.TOP_CENTER -> {
                                    cs.setTextMatrix(Matrix.getTranslateInstance(box.lowerLeftX + box.width * 0.25f, box.upperRightY - 56f))
                                }
                                WatermarkPosition.BOTTOM_CENTER -> {
                                    cs.setTextMatrix(Matrix.getTranslateInstance(box.lowerLeftX + box.width * 0.25f, box.lowerLeftY + 36f))
                                }
                            }
                            cs.showText(safeText)
                            cs.endText()
                        }
                    }
                }

                val stampText = customStampText?.takeIf { it.isNotBlank() } ?: stamp?.text
                val stampColor = stamp?.colorArgb ?: 0xFF1D4ED8.toInt()
                if (stampText != null && (stampPageIndex == null || stampPageIndex == i)) {
                    val safeStamp = toWinAnsiSafe(stampText.uppercase())
                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                        val gs = PDExtendedGraphicsState().apply {
                            nonStrokingAlphaConstant = 0.85f
                            strokingAlphaConstant = 0.85f
                        }
                        cs.setGraphicsStateParameters(gs)
                        setColor(cs, stampColor, stroke = true)
                        cs.setLineWidth(2.5f)
                        val rx = box.upperRightX - 170f
                        val ry = box.upperRightY - 76f
                        cs.addRect(rx, ry, 140f, 38f)
                        cs.stroke()
                        cs.beginText()
                        cs.setFont(font, 15f)
                        cs.newLineAtOffset(rx + 12f, ry + 13f)
                        cs.showText(safeStamp)
                        cs.endText()
                    }
                }
            }
            saveAtomic(doc, destFile)
        }
        destFile
    }

    fun addHeadersFootersAndBates(
        sourceFile: File,
        destFile: File,
        config: HeaderFooterConfig,
    ): Result<File> = runCatching {
        ensureInitialized()
        loadPdf(sourceFile, null).use { doc ->
            val font = PDType1Font.HELVETICA
            val total = doc.numberOfPages
            for (i in 0 until total) {
                val page = doc.getPage(i)
                val box = page.cropBox ?: page.mediaBox
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    cs.setFont(font, 9.5f)
                    cs.setNonStrokingColor(60f / 255f, 60f / 255f, 60f / 255f)

                    if (config.headerText.isNotBlank()) {
                        cs.beginText()
                        cs.newLineAtOffset(box.lowerLeftX + 36f, box.upperRightY - 22f)
                        cs.showText(toWinAnsiSafe(config.headerText))
                        cs.endText()
                    }

                    val footerParts = mutableListOf<String>()
                    if (config.footerText.isNotBlank()) footerParts += config.footerText
                    if (config.includePageNumbers) footerParts += "Page ${i + 1} of $total"
                    if (config.batesPrefix.isNotBlank() || config.batesStartNumber > 0 && config.batesPrefix.isNotEmpty()) {
                        val batesNum = (config.batesStartNumber + i).toString().padStart(config.batesDigits.coerceIn(3, 10), '0')
                        footerParts += "${config.batesPrefix}$batesNum"
                    }
                    if (footerParts.isNotEmpty()) {
                        cs.beginText()
                        cs.newLineAtOffset(box.lowerLeftX + 36f, box.lowerLeftY + 18f)
                        cs.showText(toWinAnsiSafe(footerParts.joinToString("  •  ")))
                        cs.endText()
                    }
                }
            }
            saveAtomic(doc, destFile)
        }
        destFile
    }

    fun addBookmarks(sourceFile: File, destFile: File, bookmarks: List<Pair<String, Int>>): Result<File> = runCatching {
        ensureInitialized()
        loadPdf(sourceFile, null).use { doc ->
            val outline = PDDocumentOutline()
            doc.documentCatalog.documentOutline = outline
            for ((title, pageIndex) in bookmarks) {
                if (pageIndex in 0 until doc.numberOfPages) {
                    val item = PDOutlineItem().apply {
                        this.title = title
                        setDestination(doc.getPage(pageIndex))
                    }
                    outline.addLast(item)
                }
            }
            saveAtomic(doc, destFile)
        }
        destFile
    }

    fun compressPdf(
        sourceFile: File,
        destFile: File,
        preset: PdfCompressionPreset,
        customMaxImageDim: Int = preset.maxImageDim,
        customJpegQuality: Int = preset.jpegQuality,
        customGrayscale: Boolean = preset.grayscale,
        stripMetadata: Boolean = true,
    ): Result<PdfCompressionReport> = runCatching {
        ensureInitialized()
        val origBytes = sourceFile.length()
        val maxDim = if (preset == PdfCompressionPreset.CUSTOM) customMaxImageDim else preset.maxImageDim
        val quality = if (preset == PdfCompressionPreset.CUSTOM) customJpegQuality else preset.jpegQuality
        val grayscale = if (preset == PdfCompressionPreset.CUSTOM) customGrayscale else preset.grayscale
        var imagesProcessed = 0

        loadPdf(sourceFile, null).use { doc ->
            if (stripMetadata) {
                doc.documentInformation = PDDocumentInformation()
                doc.documentCatalog.metadata = null
            }
            for (page in doc.pages) {
                val res = page.resources ?: continue
                for (name in res.xObjectNames.toList()) {
                    val xObj = runCatching { res.getXObject(name) }.getOrNull()
                    if (xObj is PDImageXObject) {
                        val raw = runCatching { xObj.image }.getOrNull() ?: continue
                        val processed = downsampleAndConvertBitmap(raw, maxDim, grayscale)
                        val reencoded = JPEGFactory.createFromImage(doc, processed, (quality / 100f).coerceIn(0.25f, 0.95f))
                        if (processed !== raw) processed.recycle()
                        raw.recycle()
                        res.put(name, reencoded)
                        imagesProcessed++
                    }
                }
            }
            saveAtomic(doc, destFile)
        }

        val compressedBytes = destFile.length()
        val meaningful = compressedBytes < origBytes * 0.96
        val note = when {
            imagesProcessed == 0 && !meaningful ->
                "This PDF contains mostly vector text/paths with no embedded images to downsample; file size could not be reduced meaningfully."
            !meaningful ->
                "Images in this PDF are already tightly compressed; re-encoding did not yield significant savings."
            else ->
                "Compressed $imagesProcessed image(s) from ${origBytes / 1024} KB to ${compressedBytes / 1024} KB."
        }
        PdfCompressionReport(
            originalBytes = origBytes,
            compressedBytes = compressedBytes,
            imagesProcessed = imagesProcessed,
            meaningfulReduction = meaningful,
            note = note,
        )
    }

    fun protectWithPassword(
        sourceFile: File,
        destFile: File,
        userPassword: String,
        ownerPassword: String = userPassword,
        allowPrint: Boolean = true,
        allowCopyText: Boolean = true,
    ): Result<File> = runCatching {
        ensureInitialized()
        require(userPassword.isNotEmpty()) { "Password cannot be empty." }
        loadPdf(sourceFile, null).use { doc ->
            val perms = AccessPermission().apply {
                setCanPrint(allowPrint)
                setCanExtractContent(allowCopyText)
                setCanModify(false)
            }
            val policy = StandardProtectionPolicy(ownerPassword, userPassword, perms).apply {
                encryptionKeyLength = 256
                permissions = perms
            }
            doc.protect(policy)
            saveAtomic(doc, destFile)
        }
        destFile
    }

    fun removePassword(sourceFile: File, destFile: File, password: String): Result<File> = runCatching {
        ensureInitialized()
        loadPdf(sourceFile, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            saveAtomic(doc, destFile)
        }
        destFile
    }

    fun decryptToTempFile(sourceFile: File, password: String, tempDest: File): Result<File> =
        removePassword(sourceFile, tempDest, password)

    /**
     * Permanent redaction:
     * Renders every redacted page to a high-DPI raster image, burns solid opaque black over the
     * selected zones (destroying all underlying pixel/vector/text data), replaces the page in a
     * new PDF, strips document metadata/attachments/annotations, and verifies via PDFTextStripper
     * that redacted pages contain zero recoverable text.
     */
    fun redactPermanently(
        sourceFile: File,
        destFile: File,
        zones: List<PdfRedactionZone>,
    ): Result<PdfRedactionReport> = runCatching {
        ensureInitialized()
        require(zones.isNotEmpty()) { "Select at least one redaction region." }
        val byPage = zones.groupBy { it.pageIndex }

        ParcelFileDescriptor.open(sourceFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                loadPdf(sourceFile, null).use { srcDoc ->
                    PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { outDoc ->
                        // Strip metadata & embedded files for strict sanitization
                        outDoc.documentInformation = PDDocumentInformation()
                        outDoc.documentCatalog.names = null

                        for (pageIdx in 0 until srcDoc.numberOfPages) {
                            val pageZones = byPage[pageIdx]
                            if (pageZones.isNullOrEmpty()) {
                                val imported = outDoc.importPage(srcDoc.getPage(pageIdx))
                                imported.annotations = emptyList()
                            } else {
                                renderer.openPage(pageIdx).use { rPage ->
                                    val targetW = (rPage.width * 2.5f).roundToInt().coerceIn(800, 2200)
                                    val targetH = (rPage.height * 2.5f).roundToInt().coerceIn(800, 3000)
                                    val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                                    bmp.eraseColor(Color.WHITE)
                                    rPage.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                                    val canvas = Canvas(bmp)
                                    val blackPaint = Paint().apply {
                                        color = Color.BLACK
                                        style = Paint.Style.FILL
                                    }
                                    for (zone in pageZones) {
                                        val r = zone.normalizedRect
                                        canvas.drawRect(
                                            r.left.coerceIn(0f, 1f) * targetW,
                                            r.top.coerceIn(0f, 1f) * targetH,
                                            r.right.coerceIn(0f, 1f) * targetW,
                                            r.bottom.coerceIn(0f, 1f) * targetH,
                                            blackPaint,
                                        )
                                    }

                                    val origBox = srcDoc.getPage(pageIdx).mediaBox
                                    val newPage = PDPage(origBox)
                                    outDoc.addPage(newPage)
                                    val pdImg = LosslessFactory.createFromImage(outDoc, bmp)
                                    bmp.recycle()
                                    PDPageContentStream(outDoc, newPage).use { cs ->
                                        cs.drawImage(pdImg, origBox.lowerLeftX, origBox.lowerLeftY, origBox.width, origBox.height)
                                    }
                                }
                            }
                        }
                        saveAtomic(outDoc, destFile)
                    }
                }
            }
        }

        // Verify output: ensure zero extractable text or annotations remain on redacted pages
        var verifiedClean = true
        loadPdf(destFile, null).use { verifyDoc ->
            val stripper = PDFTextStripper()
            for (pageIdx in byPage.keys) {
                if (pageIdx in 0 until verifyDoc.numberOfPages) {
                    stripper.startPage = pageIdx + 1
                    stripper.endPage = pageIdx + 1
                    val extracted = stripper.getText(verifyDoc).trim()
                    if (extracted.isNotEmpty() || verifyDoc.getPage(pageIdx).annotations.isNotEmpty()) {
                        verifiedClean = false
                    }
                }
            }
        }
        if (!verifiedClean) {
            throw AppError.OperationFailed(
                "ERR_REDACT_VERIFY",
                "Redaction verification failed: underlying text or annotations remained on redacted pages.",
            )
        }

        PdfRedactionReport(
            redactedPageCount = byPage.size,
            zoneCount = zones.size,
            verifiedNoRecoverableText = true,
            verificationNote = "Verified ${byPage.size} redacted page(s): underlying text streams, annotations, and metadata removed.",
        )
    }

    fun inspectMetadata(file: File, password: String? = null): Result<PdfMetadataInfo> = runCatching {
        ensureInitialized()
        loadPdf(file, password).use { doc ->
            val info = doc.documentInformation
            val firstBox = doc.pages.firstOrNull()?.let { it.cropBox ?: it.mediaBox }
            val sizeLabel = firstBox?.let {
                "${(it.width / 72f * 25.4f).roundToInt()} × ${(it.height / 72f * 25.4f).roundToInt()} mm"
            }.orEmpty()
            val attachments = doc.documentCatalog.names?.embeddedFiles?.names?.keys?.toList().orEmpty()
            val hasForms = doc.documentCatalog.acroForm?.fields?.isNotEmpty() == true
            PdfMetadataInfo(
                title = info.title.orEmpty(),
                author = info.author.orEmpty(),
                subject = info.subject.orEmpty(),
                keywords = info.keywords.orEmpty(),
                creator = info.creator.orEmpty(),
                producer = info.producer.orEmpty(),
                pageCount = doc.numberOfPages,
                firstPageSizeLabel = sizeLabel,
                isEncrypted = doc.isEncrypted,
                hasFormFields = hasForms,
                attachmentCount = attachments.size,
                attachmentNames = attachments,
            )
        }
    }

    fun updateOrSanitizeMetadata(
        sourceFile: File,
        destFile: File,
        sanitizeAll: Boolean,
        title: String = "",
        author: String = "",
        subject: String = "",
        keywords: String = "",
    ): Result<PdfMetadataInfo> = runCatching {
        ensureInitialized()
        loadPdf(sourceFile, null).use { doc ->
            if (sanitizeAll) {
                doc.documentInformation = PDDocumentInformation()
                doc.documentCatalog.metadata = null
                doc.documentCatalog.names?.embeddedFiles = null
                for (p in doc.pages) {
                    p.annotations = emptyList()
                }
            } else {
                val info = doc.documentInformation ?: PDDocumentInformation()
                info.title = title.ifBlank { null }
                info.author = author.ifBlank { null }
                info.subject = subject.ifBlank { null }
                info.keywords = keywords.ifBlank { null }
                doc.documentInformation = info
            }
            saveAtomic(doc, destFile)
        }
        val verified = inspectMetadata(destFile).getOrThrow()
        if (sanitizeAll && (verified.title.isNotEmpty() || verified.author.isNotEmpty() || verified.attachmentCount > 0)) {
            throw AppError.OperationFailed("ERR_SANITIZE", "Metadata sanitization verification failed.")
        }
        verified
    }

    fun readFormFields(file: File): Result<List<PdfFormFieldInfo>> = runCatching {
        ensureInitialized()
        loadPdf(file, null).use { doc ->
            val form = doc.documentCatalog.acroForm ?: return@runCatching emptyList()
            form.fieldTree.mapNotNull { field ->
                val name = field.fullyQualifiedName ?: return@mapNotNull null
                val label = field.alternateFieldName ?: field.partialName ?: name
                when (field) {
                    is PDTextField -> PdfFormFieldInfo(name, label, FormFieldType.TEXT, field.value.orEmpty())
                    is PDCheckBox -> PdfFormFieldInfo(name, label, FormFieldType.CHECKBOX, field.value.orEmpty(), field.isChecked)
                    is PDRadioButton -> PdfFormFieldInfo(name, label, FormFieldType.RADIO, field.value.orEmpty(), options = field.onValues.toList())
                    is PDChoice -> PdfFormFieldInfo(name, label, FormFieldType.DROPDOWN, field.value.firstOrNull().orEmpty(), options = field.options)
                    else -> null
                }
            }
        }
    }

    fun fillFormAndBakeAnnotations(
        sourceFile: File,
        destFile: File,
        formValues: Map<String, String>,
        checkboxValues: Map<String, Boolean>,
        flattenForms: Boolean,
        bakedAnnotations: List<BakedAnnotation>,
    ): Result<File> = runCatching {
        ensureInitialized()
        loadPdf(sourceFile, null).use { doc ->
            val form = doc.documentCatalog.acroForm
            if (form != null) {
                for (field in form.fieldTree) {
                    val name = field.fullyQualifiedName ?: continue
                    when (field) {
                        is PDTextField -> formValues[name]?.let { runCatching { field.value = it } }
                        is PDCheckBox -> checkboxValues[name]?.let { checked ->
                            runCatching { if (checked) field.check() else field.unCheck() }
                        }
                        is PDRadioButton -> formValues[name]?.let { runCatching { field.value = it } }
                        is PDChoice -> formValues[name]?.let { runCatching { field.setValue(it) } }
                    }
                }
                if (flattenForms) {
                    runCatching { form.flatten() }
                }
            }

            // Bake visual annotations and signatures into page content streams cleanly
            val byPage = bakedAnnotations.groupBy { it.pageIndex }
            val font = PDType1Font.HELVETICA
            for ((pageIdx, annList) in byPage) {
                if (pageIdx !in 0 until doc.numberOfPages) continue
                val page = doc.getPage(pageIdx)
                val box = page.cropBox ?: page.mediaBox
                PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                    for (ann in annList) {
                        val gs = PDExtendedGraphicsState().apply {
                            nonStrokingAlphaConstant = ann.opacity.coerceIn(0.1f, 1f)
                            strokingAlphaConstant = ann.opacity.coerceIn(0.1f, 1f)
                        }
                        cs.setGraphicsStateParameters(gs)
                        when (ann.type) {
                            "SIGNATURE" -> {
                                val sigPath = ann.signatureImagePath
                                val sigFile = sigPath?.let(::File)
                                if (sigFile != null && sigFile.exists()) {
                                    val sigBmp = BitmapFactory.decodeFile(sigFile.absolutePath)
                                    if (sigBmp != null) {
                                        val pdImg = LosslessFactory.createFromImage(doc, sigBmp)
                                        sigBmp.recycle()
                                        val x = box.lowerLeftX + ann.rectLeft * box.width
                                        val w = ((ann.rectRight - ann.rectLeft) * box.width).coerceAtLeast(24f)
                                        val h = ((ann.rectBottom - ann.rectTop) * box.height).coerceAtLeast(16f)
                                        val y = box.lowerLeftY + (1f - ann.rectBottom) * box.height
                                        cs.drawImage(pdImg, x, y, w, h)
                                    }
                                }
                            }
                            "TEXT_BOX", "STICKY_NOTE" -> {
                                setColor(cs, ann.colorArgb)
                                cs.setFont(font, 11f)
                                val x = box.lowerLeftX + ann.rectLeft * box.width
                                val y = box.lowerLeftY + (1f - ann.rectTop) * box.height - 12f
                                if (ann.type == "STICKY_NOTE") {
                                    val note = PDAnnotationText().apply {
                                        contents = ann.text
                                        rectangle = PDRectangle(x, y, 20f, 20f)
                                    }
                                    page.annotations.add(note)
                                }
                                cs.beginText()
                                cs.newLineAtOffset(x, y)
                                cs.showText(toWinAnsiSafe(ann.text))
                                cs.endText()
                            }
                            "HIGHLIGHT", "RECT" -> {
                                val x = box.lowerLeftX + ann.rectLeft * box.width
                                val w = ((ann.rectRight - ann.rectLeft) * box.width).coerceAtLeast(4f)
                                val h = ((ann.rectBottom - ann.rectTop) * box.height).coerceAtLeast(4f)
                                val y = box.lowerLeftY + (1f - ann.rectBottom) * box.height
                                if (ann.type == "HIGHLIGHT") {
                                    setColor(cs, ann.colorArgb)
                                    cs.addRect(x, y, w, h)
                                    cs.fill()
                                } else {
                                    setColor(cs, ann.colorArgb, stroke = true)
                                    cs.setLineWidth(ann.strokeWidth.coerceIn(1f, 12f))
                                    cs.addRect(x, y, w, h)
                                    cs.stroke()
                                }
                            }
                            else -> {
                                // PEN, MARKER, UNDERLINE, STRIKEOUT, LINE, ARROW
                                if (ann.points.size >= 4) {
                                    setColor(cs, ann.colorArgb, stroke = true)
                                    cs.setLineWidth(ann.strokeWidth.coerceIn(1f, 20f))
                                    val x0 = box.lowerLeftX + ann.points[0] * box.width
                                    val y0 = box.lowerLeftY + (1f - ann.points[1]) * box.height
                                    cs.moveTo(x0, y0)
                                    var i = 2
                                    while (i + 1 < ann.points.size) {
                                        val xi = box.lowerLeftX + ann.points[i] * box.width
                                        val yi = box.lowerLeftY + (1f - ann.points[i + 1]) * box.height
                                        cs.lineTo(xi, yi)
                                        i += 2
                                    }
                                    cs.stroke()
                                }
                            }
                        }
                    }
                }
            }
            saveAtomic(doc, destFile)
        }
        destFile
    }

    fun extractAllTextByPage(file: File, password: String? = null): Result<List<String>> = runCatching {
        ensureInitialized()
        loadPdf(file, password).use { doc ->
            val stripper = PDFTextStripper()
            (1..doc.numberOfPages).map { pageNum ->
                stripper.startPage = pageNum
                stripper.endPage = pageNum
                stripper.getText(doc).trim()
            }
        }
    }

    fun searchInPdf(file: File, query: String): Result<List<PdfSearchMatch>> = runCatching {
        if (query.isBlank()) return@runCatching emptyList()
        val pages = extractAllTextByPage(file).getOrThrow()
        val qLower = query.trim().lowercase()
        pages.mapIndexedNotNull { idx, text ->
            val pos = text.lowercase().indexOf(qLower)
            if (pos >= 0) {
                val start = (pos - 30).coerceAtLeast(0)
                val end = (pos + query.length + 50).coerceAtMost(text.length)
                PdfSearchMatch(pageIndex = idx, snippet = text.substring(start, end).replace('\n', ' '))
            } else {
                null
            }
        }
    }

    fun comparePdfs(leftFile: File, rightFile: File): Result<PdfComparisonReport> = runCatching {
        val leftPages = extractAllTextByPage(leftFile).getOrThrow()
        val rightPages = extractAllTextByPage(rightFile).getOrThrow()
        val maxPages = max(leftPages.size, rightPages.size)
        val diffs = (0 until maxPages).map { i ->
            val l = leftPages.getOrElse(i) { "" }
            val r = rightPages.getOrElse(i) { "" }
            PageDiffSummary(
                pageIndex = i,
                leftSnippet = l.take(160),
                rightSnippet = r.take(160),
                hasTextChanges = l.trim() != r.trim(),
            )
        }
        PdfComparisonReport(leftPages.size, rightPages.size, diffs)
    }

    fun extractEmbeddedImages(sourceFile: File, destDir: File, baseName: String): Result<List<File>> = runCatching {
        ensureInitialized()
        destDir.mkdirs()
        val extracted = mutableListOf<File>()
        loadPdf(sourceFile, null).use { doc ->
            var idx = 1
            for (page in doc.pages) {
                val res = page.resources ?: continue
                for (name in res.xObjectNames) {
                    val xObj = runCatching { res.getXObject(name) }.getOrNull()
                    if (xObj is PDImageXObject) {
                        val bmp = runCatching { xObj.image }.getOrNull() ?: continue
                        val out = File(destDir, "${baseName}_img_${idx++}.png")
                        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        bmp.recycle()
                        extracted += out
                    }
                }
            }
        }
        extracted
    }

    fun extractEmbeddedAttachments(sourceFile: File, destDir: File): Result<List<File>> = runCatching {
        ensureInitialized()
        destDir.mkdirs()
        val outFiles = mutableListOf<File>()
        loadPdf(sourceFile, null).use { doc ->
            val map = doc.documentCatalog.names?.embeddedFiles?.names ?: return@runCatching emptyList()
            for ((key, spec) in map) {
                val embedded = spec.embeddedFile ?: continue
                val safeName = key.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "attachment" }
                val dest = File(destDir, safeName)
                embedded.createInputStream().use { input ->
                    dest.outputStream().use { out -> input.copyTo(out) }
                }
                outFiles += dest
            }
        }
        outFiles
    }

    /**
     * Best-effort PDF repair/salvage: attempts to open a damaged PDF and import each salvageable
     * page into a clean new PDF, reporting recovered vs unrecoverable pages honestly.
     */
    fun repairPdfBestEffort(sourceFile: File, destFile: File): Result<PdfRecoveryReport> = runCatching {
        ensureInitialized()
        var recovered = 0
        val failed = mutableListOf<Int>()
        var total = 0

        try {
            loadPdf(sourceFile, null).use { src ->
                total = src.numberOfPages
                PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { out ->
                    for (i in 0 until total) {
                        try {
                            out.importPage(src.getPage(i))
                            recovered++
                        } catch (_: Exception) {
                            failed += (i + 1)
                        }
                    }
                    if (recovered == 0) {
                        throw AppError.CorruptFile("No salvageable pages could be recovered from this damaged PDF.")
                    }
                    saveAtomic(out, destFile)
                }
            }
        } catch (e: AppError) {
            throw e
        } catch (e: Exception) {
            // Fallback: try native PdfRenderer salvage if PDFBox parser rejected structure
            val rendererSuccess = runCatching {
                ParcelFileDescriptor.open(sourceFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        total = renderer.pageCount
                        val salvagedFiles = mutableListOf<PdfCreatePageInput>()
                        val tmpDir = File(context.cacheDir, "pdf_salvage_${System.nanoTime()}").apply { mkdirs() }
                        try {
                            for (i in 0 until total) {
                                try {
                                    renderer.openPage(i).use { p ->
                                        val bmp = Bitmap.createBitmap(
                                            (p.width * 2).coerceIn(400, 2000),
                                            (p.height * 2).coerceIn(400, 2600),
                                            Bitmap.Config.ARGB_8888,
                                        )
                                        bmp.eraseColor(Color.WHITE)
                                        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                        val f = File(tmpDir, "p_$i.jpg")
                                        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                                        bmp.recycle()
                                        salvagedFiles += PdfCreatePageInput(f)
                                        recovered++
                                    }
                                } catch (_: Exception) {
                                    failed += (i + 1)
                                }
                            }
                            if (salvagedFiles.isNotEmpty()) {
                                createPdfFromImages(salvagedFiles, destFile, PdfPageSize.AUTO).getOrThrow()
                            }
                        } finally {
                            tmpDir.deleteRecursively()
                        }
                    }
                }
            }
            if (rendererSuccess.isFailure || recovered == 0) {
                throw AppError.CorruptFile("Unable to repair damaged PDF: ${e.message ?: "unrecoverable structure"}.", e)
            }
        }

        val summary = if (failed.isEmpty()) {
            "Rebuilt clean PDF structure: recovered all $recovered of $total page(s)."
        } else {
            "Recovered $recovered of $total page(s). Failed page(s): ${failed.joinToString()}."
        }
        PdfRecoveryReport(total, recovered, failed, summary)
    }

    fun printPdf(activityContext: Context, pdfFile: File, jobName: String) {
        val printManager = activityContext.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?,
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(jobName)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?,
            ) {
                try {
                    pdfFile.inputStream().use { input ->
                        FileOutputStream(destination!!.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(jobName, adapter, null)
    }

    private fun loadPdf(file: File, password: String?): PDDocument {
        if (!file.exists() || file.length() == 0L) {
            throw AppError.CorruptFile("PDF file is missing or empty.")
        }
        return try {
            if (password.isNullOrEmpty()) {
                PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly())
            } else {
                PDDocument.load(file, password, MemoryUsageSetting.setupTempFileOnly())
            }
        } catch (e: InvalidPasswordException) {
            if (password.isNullOrEmpty()) throw AppError.PasswordRequired()
            else throw AppError.InvalidPassword()
        } catch (e: Exception) {
            throw AppError.CorruptFile("Could not open PDF: ${e.message ?: "malformed file"}", e)
        }
    }

    private fun saveAtomic(doc: PDDocument, destFile: File) {
        destFile.parentFile?.mkdirs()
        val tmp = File(destFile.parentFile, "${destFile.name}.tmp")
        try {
            doc.save(tmp)
            replaceFile(tmp, destFile)
        } catch (t: Throwable) {
            tmp.delete()
            throw t
        }
    }

    private fun replaceFile(srcTmp: File, dest: File) {
        if (dest.exists()) dest.delete()
        if (!srcTmp.renameTo(dest)) {
            srcTmp.copyTo(dest, overwrite = true)
            srcTmp.delete()
        }
    }

    private fun resolvePageRect(
        size: PdfPageSize,
        orientation: PdfPageOrientation,
        imgW: Float,
        imgH: Float,
    ): PDRectangle {
        if (size == PdfPageSize.AUTO) {
            val wPts = (imgW * 72f / 150f).coerceIn(144f, 1600f)
            val hPts = (imgH * 72f / 150f).coerceIn(144f, 2200f)
            return PDRectangle(wPts, hPts)
        }
        val wantLandscape = when (orientation) {
            PdfPageOrientation.LANDSCAPE -> true
            PdfPageOrientation.PORTRAIT -> false
            PdfPageOrientation.AUTO -> imgW > imgH
        }
        val minSide = min(size.widthPts, size.heightPts)
        val maxSide = max(size.widthPts, size.heightPts)
        return if (wantLandscape) PDRectangle(maxSide, minSide) else PDRectangle(minSide, maxSide)
    }

    private fun decodeBoundedBitmap(file: File, maxDim: Int): Bitmap {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        var sample = 1
        while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) sample *= 2
        return BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: throw AppError.CorruptFile("Unable to decode page image.")
    }

    private fun downsampleAndConvertBitmap(src: Bitmap, maxDim: Int, grayscale: Boolean): Bitmap {
        val maxSide = max(src.width, src.height)
        val scaled = if (maxSide > maxDim) {
            val ratio = maxDim.toFloat() / maxSide
            Bitmap.createScaledBitmap(
                src,
                (src.width * ratio).roundToInt().coerceAtLeast(1),
                (src.height * ratio).roundToInt().coerceAtLeast(1),
                true,
            )
        } else {
            src
        }
        if (!grayscale) return scaled
        val out = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cm = ColorMatrix().apply { setSaturation(0f) }
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
        canvas.drawBitmap(scaled, 0f, 0f, paint)
        if (scaled !== src) scaled.recycle()
        return out
    }

    private fun setColor(cs: PDPageContentStream, argb: Int, stroke: Boolean = false) {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        if (stroke) cs.setStrokingColor(r, g, b) else cs.setNonStrokingColor(r, g, b)
    }

    private fun toWinAnsiSafe(text: String): String = buildString(text.length) {
        for (ch in text) {
            val mapped = when (ch) {
                '\u2018', '\u2019' -> '\''
                '\u201C', '\u201D' -> '"'
                '\u2013', '\u2014' -> '-'
                '\u2022' -> '*'
                '\u00A0' -> ' '
                else -> ch
            }
            if (mapped.code in 0x20..0xFF) append(mapped) else if (mapped == '\t') append(' ')
        }
    }
}

package com.chartis.core.pdf

import android.graphics.Bitmap
import android.graphics.RectF
import com.chartis.core.ocr.PageOcrResult
import kotlinx.serialization.Serializable

@Serializable
enum class PdfPageSize(val label: String, val widthPts: Float, val heightPts: Float) {
    AUTO("Auto (Match Image)", 0f, 0f),
    A4("A4 (210 × 297 mm)", 595.28f, 841.89f),
    LETTER("US Letter (8.5 × 11 in)", 612f, 792f),
    LEGAL("US Legal (8.5 × 14 in)", 612f, 1008f),
    ID_CARD("ID Card (85.6 × 54 mm)", 242.65f, 153.07f),
}

enum class PdfPageOrientation {
    AUTO,
    PORTRAIT,
    LANDSCAPE,
}

enum class PdfCompressionPreset(val label: String, val maxImageDim: Int, val jpegQuality: Int, val grayscale: Boolean) {
    MAX_QUALITY("Maximum quality", 2400, 92, false),
    BALANCED("Balanced", 1600, 75, false),
    SMALL_FILE("Small file", 1100, 52, false),
    TINY_GRAYSCALE("Smallest (Grayscale)", 1000, 45, true),
    CUSTOM("Custom", 1500, 70, false),
}

enum class StampPreset(val text: String, val colorArgb: Int) {
    DRAFT("DRAFT", 0xFF64748B.toInt()),
    APPROVED("APPROVED", 0xFF15803D.toInt()),
    CONFIDENTIAL("CONFIDENTIAL", 0xFFB91C1C.toInt()),
    COPY("COPY", 0xFF1D4ED8.toInt()),
}

enum class WatermarkPosition { CENTER_DIAGONAL, TOP_CENTER, BOTTOM_CENTER }

data class WatermarkConfig(
    val text: String,
    val opacity: Float = 0.28f,
    val scale: Float = 1f,
    val position: WatermarkPosition = WatermarkPosition.CENTER_DIAGONAL,
    val pageRange: Set<Int>? = null, // 0-based indices, null = all pages
    val colorArgb: Int = 0xFF334155.toInt(),
)

data class HeaderFooterConfig(
    val headerText: String = "",
    val footerText: String = "",
    val includePageNumbers: Boolean = true,
    val batesPrefix: String = "",
    val batesStartNumber: Int = 1,
    val batesDigits: Int = 6,
)

data class PdfMetadataInfo(
    val title: String = "",
    val author: String = "",
    val subject: String = "",
    val keywords: String = "",
    val creator: String = "",
    val producer: String = "",
    val pageCount: Int = 0,
    val firstPageSizeLabel: String = "",
    val isEncrypted: Boolean = false,
    val hasFormFields: Boolean = false,
    val attachmentCount: Int = 0,
    val attachmentNames: List<String> = emptyList(),
)

data class PdfFormFieldInfo(
    val qualifiedName: String,
    val label: String,
    val fieldType: FormFieldType,
    val value: String,
    val isChecked: Boolean = false,
    val options: List<String> = emptyList(),
)

enum class FormFieldType { TEXT, CHECKBOX, RADIO, DROPDOWN }

data class PdfCompressionReport(
    val originalBytes: Long,
    val compressedBytes: Long,
    val imagesProcessed: Int,
    val meaningfulReduction: Boolean,
    val note: String,
)

data class PdfRedactionZone(
    val pageIndex: Int,
    val normalizedRect: RectF, // 0f..1f in page space
)

data class PdfRedactionReport(
    val redactedPageCount: Int,
    val zoneCount: Int,
    val verifiedNoRecoverableText: Boolean,
    val verificationNote: String,
)

data class PdfRecoveryReport(
    val totalPagesAttempted: Int,
    val recoveredPages: Int,
    val failedPageNumbers: List<Int>,
    val summary: String,
)

data class PdfSearchMatch(
    val pageIndex: Int,
    val snippet: String,
)

data class PdfComparisonReport(
    val leftPageCount: Int,
    val rightPageCount: Int,
    val pageDiffs: List<PageDiffSummary>,
)

data class PageDiffSummary(
    val pageIndex: Int,
    val leftSnippet: String,
    val rightSnippet: String,
    val hasTextChanges: Boolean,
)

data class PdfCreatePageInput(
    val imageFile: java.io.File,
    val ocrResult: PageOcrResult? = null,
)

@Serializable
data class BakedAnnotation(
    val pageIndex: Int,
    val type: String, // HIGHLIGHT, UNDERLINE, STRIKEOUT, PEN, MARKER, TEXT_BOX, STICKY_NOTE, RECT, ARROW, LINE, SIGNATURE
    val points: List<Float> = emptyList(), // normalized x0,y0,x1,y1...
    val text: String = "",
    val colorArgb: Int = 0xFFFFFF00.toInt(),
    val strokeWidth: Float = 4f,
    val opacity: Float = 1f,
    val signatureImagePath: String? = null,
    val rectLeft: Float = 0f,
    val rectTop: Float = 0f,
    val rectRight: Float = 0f,
    val rectBottom: Float = 0f,
)

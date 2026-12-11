package com.chartis.core.domain

import com.chartis.core.common.DocumentFormat
import com.chartis.core.ocr.DocumentCategory
import com.chartis.core.ocr.ExtractedDocFields
import com.chartis.core.pdf.PdfPageSize
import com.chartis.core.vision.EnhanceParams
import com.chartis.core.vision.FilterMode
import kotlinx.serialization.Serializable

enum class CapturePreset(
    val id: String,
    val label: String,
    val subtitle: String,
    val defaultFilter: FilterMode,
    val defaultPageSize: PdfPageSize,
    val defaultCategory: DocumentCategory,
    val autoCaptureDefault: Boolean,
    val promptTwoSides: Boolean = false,
    val splitSpreadDefault: Boolean = false,
) {
    DOCUMENT("DOCUMENT", "Document", "Crisp text & paper whitening", FilterMode.MAGIC_DOCUMENT, PdfPageSize.A4, DocumentCategory.GENERAL, true),
    RECEIPT("RECEIPT", "Receipt", "High-contrast thermal receipt", FilterMode.BLACK_AND_WHITE, PdfPageSize.AUTO, DocumentCategory.RECEIPT, true),
    BOOK("BOOK", "Book / Notes", "Two-page spread split helper", FilterMode.MAGIC_DOCUMENT, PdfPageSize.A4, DocumentCategory.NOTE, false, splitSpreadDefault = true),
    ID_CARD("ID_CARD", "ID Card", "Front & back capture flow", FilterMode.AUTO_COLOR, PdfPageSize.ID_CARD, DocumentCategory.ID_CARD, false, promptTwoSides = true),
    PASSPORT("PASSPORT", "Passport", "Travel doc & full-color detail", FilterMode.AUTO_COLOR, PdfPageSize.A4, DocumentCategory.PASSPORT, false),
    BUSINESS_CARD("BUSINESS_CARD", "Biz Card", "Contact extraction & vCard", FilterMode.AUTO_COLOR, PdfPageSize.ID_CARD, DocumentCategory.BUSINESS_CARD, true),
    WHITEBOARD("WHITEBOARD", "Whiteboard", "Glare & background cleanup", FilterMode.WHITEBOARD, PdfPageSize.AUTO, DocumentCategory.NOTE, false),
    PHOTO("PHOTO", "Photo", "Unprocessed natural color", FilterMode.ORIGINAL, PdfPageSize.AUTO, DocumentCategory.GENERAL, false),
    CUSTOM("CUSTOM", "Custom", "Manual capture & custom size", FilterMode.AUTO_COLOR, PdfPageSize.A4, DocumentCategory.GENERAL, false),
}

enum class ThemeMode(val label: String) {
    SYSTEM("System default"),
    LIGHT("Light"),
    DARK("Dark"),
}

enum class OcrStatus(val label: String) {
    NONE("Not run"),
    PENDING("Queued"),
    RUNNING("Recognizing"),
    DONE("Recognized"),
    FAILED("Failed"),
    UNSUPPORTED("Unsupported"),
}

enum class SortOrder(val label: String) {
    MODIFIED_DESC("Recently modified"),
    CREATED_DESC("Newest created"),
    NAME_ASC("Name (A–Z)"),
    SIZE_DESC("Largest first"),
    TYPE_ASC("Format"),
}

@Serializable
data class SmartFolderRule(
    val docTypes: List<String> = emptyList(),
    val formats: List<String> = emptyList(),
    val requiredTagNames: List<String> = emptyList(),
    val favoritesOnly: Boolean = false,
    val hasOcrOnly: Boolean = false,
    val minSizeBytes: Long? = null,
    val maxAgeDays: Int? = null,
)

@Serializable
data class SearchFilters(
    val formatFilter: String? = null,
    val docTypeFilter: String? = null,
    val folderIdFilter: String? = null,
    val tagIdFilter: String? = null,
    val favoritesOnly: Boolean = false,
    val ocrDoneOnly: Boolean = false,
    val minSizeBytes: Long? = null,
    val fromEpochMillis: Long? = null,
    val toEpochMillis: Long? = null,
    val sortOrder: SortOrder = SortOrder.MODIFIED_DESC,
)

@Serializable
data class ScanDraftPage(
    val pageId: String,
    val originalImagePath: String,
    val processedImagePath: String,
    val enhanceParams: EnhanceParams = EnhanceParams(),
)

data class ScanDraft(
    val id: String,
    val preset: CapturePreset,
    val pages: List<ScanDraftPage>,
    val pageSize: PdfPageSize,
    val updatedAt: Long,
)

data class DocumentItem(
    val id: String,
    val title: String,
    val originalFilename: String,
    val format: DocumentFormat,
    val mimeType: String,
    val filePath: String,
    val originalFilePath: String?,
    val thumbnailPath: String?,
    val folderId: String?,
    val pageCount: Int,
    val sizeBytes: Long,
    val sha256: String,
    val perceptualHash: Long?,
    val category: DocumentCategory,
    val ocrText: String,
    val ocrStatus: OcrStatus,
    val ocrLanguage: String,
    val ocrConfidence: Float?,
    val extractedFields: ExtractedDocFields,
    val notes: String,
    val isFavorite: Boolean,
    val isPinned: Boolean,
    val isArchived: Boolean,
    val isTrashed: Boolean,
    val trashedAt: Long?,
    val isInVault: Boolean,
    val isPasswordProtected: Boolean,
    val readingPageIndex: Int,
    val createdAt: Long,
    val modifiedAt: Long,
)

data class DuplicateGroup(
    val reason: String, // "Exact SHA-256 match" or "Visual similarity"
    val documents: List<DocumentItem>,
)

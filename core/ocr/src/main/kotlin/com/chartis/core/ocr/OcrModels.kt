package com.chartis.core.ocr

import kotlinx.serialization.Serializable

@Serializable
data class OcrLanguagePack(
    val code: String,
    val displayName: String,
    val scriptsCovered: String,
    val isBundledOffline: Boolean,
    val isInstalled: Boolean,
    val statusNote: String,
)

@Serializable
data class OcrWordBox(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val confidence: Float? = null,
)

@Serializable
data class OcrLineBox(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val confidence: Float? = null,
    val words: List<OcrWordBox> = emptyList(),
)

@Serializable
data class DetectedBarcode(
    val rawValue: String,
    val displayValue: String,
    val formatLabel: String,
)

@Serializable
data class PageOcrResult(
    val fullText: String,
    val lines: List<OcrLineBox> = emptyList(),
    val meanConfidence: Float? = null,
    val detectedLanguages: List<String> = emptyList(),
    val barcodes: List<DetectedBarcode> = emptyList(),
)

@Serializable
enum class DocumentCategory(val label: String) {
    RECEIPT("Receipt"),
    INVOICE("Invoice"),
    BUSINESS_CARD("Business Card"),
    ID_CARD("ID Card"),
    PASSPORT("Passport / Travel"),
    CONTRACT("Contract / Letter"),
    BANK_STATEMENT("Bank Statement"),
    CERTIFICATE("Certificate"),
    FORM("Form"),
    NOTE("Notes"),
    GENERAL("General Document"),
}

@Serializable
data class ExtractedDocFields(
    val category: DocumentCategory = DocumentCategory.GENERAL,
    val categoryConfidence: Float = 0f,
    val merchantOrVendor: String? = null,
    val detectedDate: String? = null,
    val invoiceNumber: String? = null,
    val totalAmount: String? = null,
    val taxAmount: String? = null,
    val expiryDate: String? = null,
    val phones: List<String> = emptyList(),
    val emails: List<String> = emptyList(),
    val urls: List<String> = emptyList(),
    val addresses: List<String> = emptyList(),
    val barcodes: List<DetectedBarcode> = emptyList(),
)

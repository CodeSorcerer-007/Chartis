package com.chartis.core.ocr

import com.chartis.core.common.OfficeDocumentHelper
import java.io.File
import java.util.Locale
import kotlin.math.abs

/**
 * On-device heuristic classifier and field extractor.
 * Every extracted field is surfaced as a user-reviewable suggestion rather than silently treated as fact.
 */
object DocumentClassifier {

    private val EMAIL_REGEX = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val URL_REGEX = Regex("(https?://|www\\.)[A-Za-z0-9\\-._~:/?#\\[\\]@!$&'()*+,;=%]+", RegexOption.IGNORE_CASE)
    private val PHONE_REGEX = Regex("(?:\\+?\\d{1,3}[\\s.-]?)?(?:\\(\\d{2,4}\\)|\\d{2,4})[\\s.-]?\\d{3,4}[\\s.-]?\\d{3,4}")
    private val DATE_REGEX = Regex(
        "\\b(\\d{4}[-/]\\d{1,2}[-/]\\d{1,2}|\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4}|(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\\s+\\d{1,2},?\\s+\\d{2,4})\\b",
        RegexOption.IGNORE_CASE,
    )
    private val INVOICE_NO_REGEX = Regex("(?:invoice|inv|bill|receipt|order)\\s*(?:#|no\\.?|number|:)?\\s*([A-Z0-9\\-]{3,20})", RegexOption.IGNORE_CASE)
    private val TOTAL_REGEX = Regex("(?:grand\\s*total|total\\s*due|amount\\s*due|total|balance\\s*due)\\s*[:\\s]*([\\$€£₹]?\\s*\\d{1,3}(?:[,\\s]?\\d{3})*(?:\\.\\d{2})?)", RegexOption.IGNORE_CASE)
    private val TAX_REGEX = Regex("(?:tax|vat|gst|hst)\\s*(?:@\\s*\\d+%?)?\\s*[:\\s]*([\\$€£₹]?\\s*\\d+(?:[.,]\\d{2})?)", RegexOption.IGNORE_CASE)
    private val EXPIRY_REGEX = Regex("(?:exp(?:iry|ires|iration)?|valid\\s*(?:thru|until)|doe)\\s*[:\\s]*(\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4}|\\d{4}[-/]\\d{1,2}[-/]\\d{1,2}|\\d{2}/\\d{2,4})", RegexOption.IGNORE_CASE)

    fun classifyAndExtract(
        text: String,
        barcodes: List<DetectedBarcode> = emptyList(),
    ): ExtractedDocFields {
        val lower = text.lowercase(Locale.ROOT)
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }

        val emails = EMAIL_REGEX.findAll(text).map { it.value }.distinct().take(5).toList()
        val urls = URL_REGEX.findAll(text).map { it.value }.distinct().take(5).toList()
        val phones = PHONE_REGEX.findAll(text)
            .map { it.value.trim() }
            .filter { it.count(Char::isDigit) in 7..15 }
            .distinct()
            .take(5)
            .toList()
        val dates = DATE_REGEX.findAll(text).map { it.value }.distinct().toList()

        val invoiceNo = INVOICE_NO_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim()
        val total = TOTAL_REGEX.findAll(text).lastOrNull()?.groupValues?.getOrNull(1)?.trim()
        val tax = TAX_REGEX.findAll(text).lastOrNull()?.groupValues?.getOrNull(1)?.trim()
        val expiry = EXPIRY_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim()

        val addresses = lines.filter { line ->
            line.length in 10..90 &&
                (line.contains(Regex("\\b(st|street|ave|avenue|rd|road|blvd|lane|ln|suite|ste|floor|zip|\\d{5,6})\\b", RegexOption.IGNORE_CASE)))
        }.take(3)

        val (category, conf) = detectCategory(lower, lines.size, emails, phones, total, invoiceNo, expiry)
        val merchant = inferMerchant(lines, category)

        return ExtractedDocFields(
            category = category,
            categoryConfidence = conf,
            merchantOrVendor = merchant,
            detectedDate = dates.firstOrNull(),
            invoiceNumber = invoiceNo,
            totalAmount = total,
            taxAmount = tax,
            expiryDate = expiry,
            phones = phones,
            emails = emails,
            urls = urls,
            addresses = addresses,
            barcodes = barcodes,
        )
    }

    /**
     * Groups OCR word/line bounding boxes into tabular rows & columns for CSV/XLSX export.
     */
    fun extractTableRows(lines: List<OcrLineBox>): List<List<String>> {
        if (lines.isEmpty()) return emptyList()
        val sorted = lines.sortedBy { it.top }
        val rowGroups = mutableListOf<MutableList<OcrLineBox>>()
        val yTol = 0.018f
        for (line in sorted) {
            val midY = (line.top + line.bottom) * 0.5f
            val match = rowGroups.lastOrNull()?.let { group ->
                val refY = group.map { (it.top + it.bottom) * 0.5f }.average().toFloat()
                abs(midY - refY) <= yTol
            } ?: false
            if (match) {
                rowGroups.last().add(line)
            } else {
                rowGroups += mutableListOf(line)
            }
        }
        return rowGroups.map { row ->
            row.sortedBy { it.left }.flatMap { line ->
                // Split multi-space columns inside a single wide OCR line
                line.text.split(Regex("\\s{2,}")).map { it.trim() }.filter { it.isNotEmpty() }
            }
        }.filter { it.isNotEmpty() }
    }

    private fun detectCategory(
        lower: String,
        lineCount: Int,
        emails: List<String>,
        phones: List<String>,
        total: String?,
        invoiceNo: String?,
        expiry: String?,
    ): Pair<DocumentCategory, Float> {
        val scores = mutableMapOf<DocumentCategory, Int>()
        fun add(cat: DocumentCategory, pts: Int) {
            scores[cat] = (scores[cat] ?: 0) + pts
        }

        if (listOf("receipt", "subtotal", "cashier", "change due", "thank you for shopping", "pos ").any { it in lower }) {
            add(DocumentCategory.RECEIPT, 3)
        }
        if (total != null) add(DocumentCategory.RECEIPT, 2)
        if (listOf("invoice", "bill to", "ship to", "payment terms", "due date", "po number").any { it in lower }) {
            add(DocumentCategory.INVOICE, 3)
        }
        if (invoiceNo != null) add(DocumentCategory.INVOICE, 2)
        if (lineCount in 2..14 && (emails.isNotEmpty() || phones.isNotEmpty()) && total == null) {
            add(DocumentCategory.BUSINESS_CARD, 4)
        }
        if (listOf("passport", "nationality", "mrz", "p<", "travel document").any { it in lower }) {
            add(DocumentCategory.PASSPORT, 5)
        }
        if (listOf("driver license", "identity card", "national id", "date of birth", "dob").any { it in lower }) {
            add(DocumentCategory.ID_CARD, 4)
        }
        if (expiry != null && total == null) add(DocumentCategory.ID_CARD, 2)
        if (listOf("agreement", "hereby", "party", "terms and conditions", "signature", "whereas", "witnesseth").any { it in lower }) {
            add(DocumentCategory.CONTRACT, 4)
        }
        if (listOf("statement", "account number", "opening balance", "closing balance", "debit", "credit").any { it in lower }) {
            add(DocumentCategory.BANK_STATEMENT, 4)
        }
        if (listOf("certificate", "hereby certifies", "awarded to", "diploma", "transcript", "university").any { it in lower }) {
            add(DocumentCategory.CERTIFICATE, 4)
        }
        if (listOf("applicant", "signature of", "please fill", "check one", "form ").any { it in lower }) {
            add(DocumentCategory.FORM, 3)
        }

        val best = scores.maxByOrNull { it.value } ?: return DocumentCategory.GENERAL to 0.25f
        val conf = (best.value / 7f).coerceIn(0.3f, 0.95f)
        return best.key to conf
    }

    private fun inferMerchant(lines: List<String>, category: DocumentCategory): String? {
        if (lines.isEmpty()) return null
        return when (category) {
            DocumentCategory.RECEIPT, DocumentCategory.INVOICE, DocumentCategory.BUSINESS_CARD ->
                lines.firstOrNull { line ->
                    line.length in 3..45 &&
                        line.any(Char::isLetter) &&
                        !line.startsWith("http", ignoreCase = true) &&
                        !EMAIL_REGEX.containsMatchIn(line)
                }
            else -> lines.firstOrNull { it.length in 3..60 && it.any(Char::isLetter) }
        }
    }
}

object OcrExporter {
    fun exportToTxt(text: String, destFile: File): Result<File> = runCatching {
        destFile.parentFile?.mkdirs()
        destFile.writeText(text, Charsets.UTF_8)
        destFile
    }

    fun exportToDocx(title: String, text: String, destFile: File): Result<File> = runCatching {
        destFile.parentFile?.mkdirs()
        destFile.outputStream().use { out ->
            OfficeDocumentHelper.writeDocx(title, text.split("\n\n"), out).getOrThrow()
        }
        destFile
    }

    fun exportToCsv(rows: List<List<String>>, destFile: File): Result<File> = runCatching {
        destFile.parentFile?.mkdirs()
        destFile.outputStream().use { out ->
            OfficeDocumentHelper.writeCsv(rows, out).getOrThrow()
        }
        destFile
    }

    fun exportToXlsx(sheetName: String, rows: List<List<String>>, destFile: File): Result<File> = runCatching {
        destFile.parentFile?.mkdirs()
        destFile.outputStream().use { out ->
            OfficeDocumentHelper.writeXlsx(sheetName, rows, out).getOrThrow()
        }
        destFile
    }

    fun exportVCard(fields: ExtractedDocFields, fallbackName: String, destFile: File): Result<File> = runCatching {
        destFile.parentFile?.mkdirs()
        val vcf = OfficeDocumentHelper.buildVCard(
            name = fields.merchantOrVendor ?: fallbackName,
            organization = fields.merchantOrVendor,
            phone = fields.phones.firstOrNull(),
            email = fields.emails.firstOrNull(),
            address = fields.addresses.firstOrNull(),
            url = fields.urls.firstOrNull(),
        )
        destFile.writeText(vcf, Charsets.UTF_8)
        destFile
    }
}

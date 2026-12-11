package com.chartis.core.common

import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.text.DecimalFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class DocumentFormat(
    val extension: String,
    val mimeType: String,
    val displayName: String,
    val isPreviewableInApp: Boolean,
) {
    PDF("pdf", "application/pdf", "PDF", true),
    JPEG("jpg", "image/jpeg", "JPEG", true),
    PNG("png", "image/png", "PNG", true),
    WEBP("webp", "image/webp", "WebP", true),
    HEIC("heic", "image/heic", "HEIC", android.os.Build.VERSION.SDK_INT >= 28),
    TXT("txt", "text/plain", "Text", true),
    CSV("csv", "text/csv", "CSV", true),
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "DOCX", true),
    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "XLSX", true),
    PPTX("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation", "PPTX", true),
    RTF("rtf", "application/rtf", "RTF", true),
    LEGACY_DOC("doc", "application/msword", "DOC (Legacy)", false),
    LEGACY_XLS("xls", "application/vnd.ms-excel", "XLS (Legacy)", false),
    LEGACY_PPT("ppt", "application/vnd.ms-powerpoint", "PPT (Legacy)", false),
    UNKNOWN("bin", "application/octet-stream", "Unsupported", false),
}

object FormatUtils {
    private val INVALID_FILE_CHARS = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]+")
    private val MULTI_UNDERSCORE = Regex("_+")

    fun sanitizeFilename(raw: String, fallback: String = "Document"): String {
        val cleaned = raw.trim()
            .replace(INVALID_FILE_CHARS, "_")
            .replace(MULTI_UNDERSCORE, "_")
            .trim('_', '.', ' ')
            .take(120)
        return cleaned.ifBlank { fallback }
    }

    fun resolveUniqueName(desiredBase: String, existingLowercaseNames: Set<String>): String {
        val safe = sanitizeFilename(desiredBase)
        if (safe.lowercase(Locale.ROOT) !in existingLowercaseNames) return safe
        var index = 2
        while (true) {
            val candidate = "${safe}_$index"
            if (candidate.lowercase(Locale.ROOT) !in existingLowercaseNames) return candidate
            index++
        }
    }

    fun formatFromTemplate(
        template: String,
        documentType: String,
        epochMillis: Long,
        titleOrMerchant: String,
        datePattern: String = "yyyy-MM-dd",
        sequenceNumber: Int? = null,
    ): String {
        val formatter = runCatching {
            DateTimeFormatter.ofPattern(datePattern, Locale.US).withZone(ZoneId.systemDefault())
        }.getOrElse {
            DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US).withZone(ZoneId.systemDefault())
        }
        val dateStr = formatter.format(Instant.ofEpochMilli(epochMillis))
        val cleanType = sanitizeFilename(documentType.lowercase(Locale.ROOT), "doc")
        val cleanTitle = sanitizeFilename(titleOrMerchant, "scan")
        var rendered = template
            .replace("{document_type}", cleanType)
            .replace("{date}", dateStr)
            .replace("{merchant_or_title}", cleanTitle)
        if (rendered.contains("{seq}")) {
            rendered = rendered.replace("{seq}", (sequenceNumber ?: 1).toString().padStart(3, '0'))
        } else if (sequenceNumber != null && sequenceNumber > 1) {
            rendered = "${rendered}_$sequenceNumber"
        }
        return sanitizeFilename(rendered, "Document_$dateStr")
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unitIndex = -1
        while (value >= 1024.0 && unitIndex < units.lastIndex) {
            value /= 1024.0
            unitIndex++
        }
        val df = DecimalFormat(if (value >= 100) "#,##0" else "#,##0.0")
        return "${df.format(value)} ${units[unitIndex.coerceAtLeast(0)]}"
    }

    fun formatShortDate(epochMillis: Long): String =
        DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(epochMillis))

    fun formatDateTime(epochMillis: Long): String =
        DateTimeFormatter.ofPattern("MMM d, yyyy HH:mm", Locale.getDefault())
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(epochMillis))

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun sha256Hex(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            var read = input.read(buf)
            while (read > 0) {
                md.update(buf, 0, read)
                read = input.read(buf)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun sha256Hex(stream: InputStream): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(16 * 1024)
        var read = stream.read(buf)
        while (read > 0) {
            md.update(buf, 0, read)
            read = stream.read(buf)
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun detectFormat(fileName: String?, mimeType: String?, header: ByteArray?): DocumentFormat {
        if (header != null && header.size >= 4) {
            // PDF: %PDF
            if (header[0] == 0x25.toByte() && header[1] == 0x50.toByte() &&
                header[2] == 0x44.toByte() && header[3] == 0x46.toByte()
            ) return DocumentFormat.PDF
            // PNG
            if (header[0] == 0x89.toByte() && header[1] == 0x50.toByte() &&
                header[2] == 0x4E.toByte() && header[3] == 0x47.toByte()
            ) return DocumentFormat.PNG
            // JPEG
            if (header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()) {
                return DocumentFormat.JPEG
            }
            // WebP: RIFF....WEBP
            if (header.size >= 12 &&
                header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
                header[8] == 'W'.code.toByte() && header[9] == 'E'.code.toByte() &&
                header[10] == 'B'.code.toByte() && header[11] == 'P'.code.toByte()
            ) return DocumentFormat.WEBP
            // HEIC/HEIF ftyp box
            if (header.size >= 12 && header[4] == 'f'.code.toByte() && header[5] == 't'.code.toByte() &&
                header[6] == 'y'.code.toByte() && header[7] == 'p'.code.toByte()
            ) {
                val brand = String(header, 8, 4, Charsets.US_ASCII).lowercase(Locale.ROOT)
                if (brand in setOf("heic", "heix", "hevc", "mif1", "msf1")) return DocumentFormat.HEIC
            }
            // RTF: {\rtf
            if (header.size >= 5 && String(header, 0, 5, Charsets.US_ASCII) == "{\\rtf") {
                return DocumentFormat.RTF
            }
            // Legacy OLE2 compound binary (doc/xls/ppt)
            if (header[0] == 0xD0.toByte() && header[1] == 0xCF.toByte() &&
                header[2] == 0x11.toByte() && header[3] == 0xE0.toByte()
            ) {
                return when (fileName?.substringAfterLast('.', "")?.lowercase(Locale.ROOT)) {
                    "xls" -> DocumentFormat.LEGACY_XLS
                    "ppt" -> DocumentFormat.LEGACY_PPT
                    else -> DocumentFormat.LEGACY_DOC
                }
            }
        }
        val ext = fileName?.substringAfterLast('.', "")?.lowercase(Locale.ROOT).orEmpty()
        return when {
            ext == "pdf" || mimeType == "application/pdf" -> DocumentFormat.PDF
            ext in setOf("jpg", "jpeg") || mimeType == "image/jpeg" -> DocumentFormat.JPEG
            ext == "png" || mimeType == "image/png" -> DocumentFormat.PNG
            ext == "webp" || mimeType == "image/webp" -> DocumentFormat.WEBP
            ext in setOf("heic", "heif") || mimeType in setOf("image/heic", "image/heif") -> DocumentFormat.HEIC
            ext == "docx" || mimeType == DocumentFormat.DOCX.mimeType -> DocumentFormat.DOCX
            ext == "xlsx" || mimeType == DocumentFormat.XLSX.mimeType -> DocumentFormat.XLSX
            ext == "pptx" || mimeType == DocumentFormat.PPTX.mimeType -> DocumentFormat.PPTX
            ext == "csv" || mimeType in setOf("text/csv", "text/comma-separated-values") -> DocumentFormat.CSV
            ext == "rtf" || mimeType == "application/rtf" -> DocumentFormat.RTF
            ext == "doc" || mimeType == "application/msword" -> DocumentFormat.LEGACY_DOC
            ext == "xls" || mimeType == "application/vnd.ms-excel" -> DocumentFormat.LEGACY_XLS
            ext == "ppt" || mimeType == "application/vnd.ms-powerpoint" -> DocumentFormat.LEGACY_PPT
            ext in setOf("txt", "md", "log") || mimeType?.startsWith("text/") == true -> DocumentFormat.TXT
            else -> DocumentFormat.UNKNOWN
        }
    }
}

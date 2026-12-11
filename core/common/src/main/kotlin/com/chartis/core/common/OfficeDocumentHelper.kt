package com.chartis.core.common

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Pure-Kotlin OOXML / CSV / RTF / vCard reader & writer using Android's built-in Zip and XmlPullParser.
 * Produces valid Word (.docx) and Excel (.xlsx) files without bloating APK size with Apache POI.
 */
object OfficeDocumentHelper {

    fun readDocxParagraphs(inputStream: InputStream): Result<List<String>> = runCatching {
        val docBytes = readZipEntry(inputStream, "word/document.xml")
            ?: throw AppError.CorruptFile("DOCX archive is missing word/document.xml.")
        val paragraphs = mutableListOf<String>()
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            setInput(ByteArrayInputStream(docBytes), "UTF-8")
        }
        val current = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "p" -> current.clear()
                        "tab" -> current.append('\t')
                        "br" -> current.append('\n')
                    }
                }
                XmlPullParser.TEXT -> current.append(parser.text.orEmpty())
                XmlPullParser.END_TAG -> {
                    if (parser.name == "p") {
                        val line = current.toString().trimEnd()
                        if (line.isNotEmpty()) paragraphs += line
                    }
                }
            }
            event = parser.next()
        }
        paragraphs
    }

    fun writeDocx(title: String, paragraphs: List<String>, outputStream: OutputStream): Result<Unit> = runCatching {
        val bodyXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>""")
            if (title.isNotBlank()) {
                append("<w:p><w:r><w:rPr><w:b/><w:sz w:val=\"32\"/></w:rPr><w:t xml:space=\"preserve\">")
                append(escapeXml(title))
                append("</w:t></w:r></w:p>")
            }
            val lines = if (paragraphs.isEmpty()) listOf("") else paragraphs
            for (para in lines) {
                for (subLine in para.split('\n')) {
                    append("<w:p><w:r><w:t xml:space=\"preserve\">")
                    append(escapeXml(subLine))
                    append("</w:t></w:r></w:p>")
                }
            }
            append("""<w:sectPr/></w:body></w:document>""")
        }
        ZipOutputStream(outputStream).use { zos ->
            putEntry(
                zos,
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>""".trimIndent(),
            )
            putEntry(
                zos,
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>""".trimIndent(),
            )
            putEntry(zos, "word/document.xml", bodyXml)
        }
    }

    fun readXlsxRows(inputStream: InputStream): Result<List<List<String>>> = runCatching {
        val entries = readAllSmallXmlEntries(inputStream)
        val sharedStrings = entries["xl/sharedStrings.xml"]?.let(::parseSharedStrings).orEmpty()
        val sheetBytes = entries.entries
            .filter { it.key.startsWith("xl/worksheets/sheet") && it.key.endsWith(".xml") }
            .minByOrNull { it.key }?.value
            ?: throw AppError.CorruptFile("XLSX archive contains no readable worksheet XML.")

        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            setInput(ByteArrayInputStream(sheetBytes), "UTF-8")
        }
        var currentRow = mutableListOf<String>()
        var currentType: String? = null
        var inValue = false
        var currentVal = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> currentRow = mutableListOf()
                    "c" -> currentType = parser.getAttributeValue(null, "t")
                    "v", "t" -> {
                        inValue = true
                        currentVal.clear()
                    }
                }
                XmlPullParser.TEXT -> if (inValue) currentVal.append(parser.text.orEmpty())
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v", "t" -> {
                        inValue = false
                        val raw = currentVal.toString()
                        val resolved = if (currentType == "s") {
                            raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: raw
                        } else {
                            raw
                        }
                        currentRow += resolved
                    }
                    "row" -> if (currentRow.isNotEmpty()) rows += currentRow
                }
            }
            event = parser.next()
        }
        rows
    }

    fun writeXlsx(sheetName: String, rows: List<List<String>>, outputStream: OutputStream): Result<Unit> = runCatching {
        val safeSheetName = escapeXml(sheetName.take(31).ifBlank { "Extracted" })
        val sheetXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            rows.forEachIndexed { rowIdx, cols ->
                val r = rowIdx + 1
                append("""<row r="$r">""")
                cols.forEachIndexed { colIdx, value ->
                    val ref = "${columnLetter(colIdx)}$r"
                    val asNumber = value.trim().toDoubleOrNull()
                    if (asNumber != null && !value.startsWith("0") && value.length <= 15) {
                        append("""<c r="$ref"><v>$asNumber</v></c>""")
                    } else {
                        append("""<c r="$ref" t="inlineStr"><is><t xml:space="preserve">${escapeXml(value)}</t></is></c>""")
                    }
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }
        ZipOutputStream(outputStream).use { zos ->
            putEntry(
                zos,
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>""".trimIndent(),
            )
            putEntry(
                zos,
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>""".trimIndent(),
            )
            putEntry(
                zos,
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="$safeSheetName" sheetId="1" r:id="rId1"/></sheets>
</workbook>""".trimIndent(),
            )
            putEntry(
                zos,
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>""".trimIndent(),
            )
            putEntry(zos, "xl/worksheets/sheet1.xml", sheetXml)
        }
    }

    fun readPptxSlides(inputStream: InputStream): Result<List<String>> = runCatching {
        val entries = readAllSmallXmlEntries(inputStream)
        val slideKeys = entries.keys
            .filter { it.startsWith("ppt/slides/slide") && it.endsWith(".xml") }
            .sortedBy {
                it.removePrefix("ppt/slides/slide").removeSuffix(".xml").toIntOrNull() ?: Int.MAX_VALUE
            }
        if (slideKeys.isEmpty()) throw AppError.CorruptFile("PPTX archive contains no readable slides.")
        slideKeys.map { key ->
            val bytes = entries.getValue(key)
            val parser = Xml.newPullParser().apply {
                setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
                setInput(ByteArrayInputStream(bytes), "UTF-8")
            }
            val sb = StringBuilder()
            var inText = false
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> if (parser.name == "t") inText = true
                    XmlPullParser.TEXT -> if (inText) sb.append(parser.text.orEmpty())
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "t") inText = false
                        if (parser.name == "p" && sb.isNotEmpty() && sb.last() != '\n') sb.append('\n')
                    }
                }
                event = parser.next()
            }
            sb.toString().trim()
        }
    }

    fun readRtfText(inputStream: InputStream): Result<String> = runCatching {
        val raw = inputStream.bufferedReader(Charsets.ISO_8859_1).readText()
        val out = StringBuilder()
        var depth = 0
        var skipGroupDepth = Int.MAX_VALUE
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            when (ch) {
                '{' -> {
                    depth++
                    i++
                }
                '}' -> {
                    if (depth == skipGroupDepth) skipGroupDepth = Int.MAX_VALUE
                    depth = (depth - 1).coerceAtLeast(0)
                    i++
                }
                '\\' -> {
                    i++
                    if (i >= raw.length) break
                    val next = raw[i]
                    if (next == '\\' || next == '{' || next == '}') {
                        if (depth < skipGroupDepth) out.append(next)
                        i++
                    } else if (next == '\'') {
                        val hex = raw.substring((i + 1).coerceAtMost(raw.length), (i + 3).coerceAtMost(raw.length))
                        hex.toIntOrNull(16)?.let { code ->
                            if (depth < skipGroupDepth) out.append(code.toChar())
                        }
                        i += 3
                    } else {
                        val start = i
                        while (i < raw.length && raw[i].isLetter()) i++
                        val word = raw.substring(start, i)
                        if (i < raw.length && (raw[i] == '-' || raw[i].isDigit())) {
                            if (raw[i] == '-') i++
                            while (i < raw.length && raw[i].isDigit()) i++
                        }
                        if (i < raw.length && raw[i] == ' ') i++
                        if (word in setOf("fonttbl", "colortbl", "stylesheet", "info", "pict", "object")) {
                            skipGroupDepth = depth
                        } else if (word in setOf("par", "line") && depth < skipGroupDepth) {
                            out.append('\n')
                        } else if (word == "tab" && depth < skipGroupDepth) {
                            out.append('\t')
                        }
                    }
                }
                '\r', '\n' -> i++
                else -> {
                    if (depth < skipGroupDepth) out.append(ch)
                    i++
                }
            }
        }
        out.toString().trim()
    }

    fun readCsvRows(inputStream: InputStream): Result<List<List<String>>> = runCatching {
        val text = inputStream.bufferedReader(Charsets.UTF_8).readText()
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        cell.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    cell.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow += cell.toString()
                        cell.clear()
                    }
                    '\n' -> {
                        currentRow += cell.toString()
                        cell.clear()
                        if (currentRow.any { it.isNotEmpty() }) rows += currentRow.toList()
                        currentRow.clear()
                    }
                    '\r' -> {}
                    else -> cell.append(ch)
                }
            }
            i++
        }
        if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow += cell.toString()
            rows += currentRow.toList()
        }
        rows
    }

    fun writeCsv(rows: List<List<String>>, outputStream: OutputStream): Result<Unit> = runCatching {
        outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
            for (row in rows) {
                writer.write(row.joinToString(",") { cell ->
                    if (cell.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
                        "\"${cell.replace("\"", "\"\"")}\""
                    } else {
                        cell
                    }
                })
                writer.newLine()
            }
        }
    }

    fun buildVCard(
        name: String,
        organization: String? = null,
        phone: String? = null,
        email: String? = null,
        address: String? = null,
        url: String? = null,
    ): String = buildString {
        appendLine("BEGIN:VCARD")
        appendLine("VERSION:3.0")
        appendLine("FN:${name.replace("\n", " ").trim()}")
        organization?.takeIf { it.isNotBlank() }?.let { appendLine("ORG:${it.trim()}") }
        phone?.takeIf { it.isNotBlank() }?.let { appendLine("TEL;TYPE=WORK,VOICE:${it.trim()}") }
        email?.takeIf { it.isNotBlank() }?.let { appendLine("EMAIL;TYPE=INTERNET:${it.trim()}") }
        address?.takeIf { it.isNotBlank() }?.let { appendLine("ADR:;;${it.replace("\n", ", ").trim()};;;;") }
        url?.takeIf { it.isNotBlank() }?.let { appendLine("URL:${it.trim()}") }
        appendLine("END:VCARD")
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            setInput(ByteArrayInputStream(bytes), "UTF-8")
        }
        val sb = StringBuilder()
        var inSi = false
        var inT = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "si" -> {
                        inSi = true
                        sb.clear()
                    }
                    "t" -> if (inSi) inT = true
                }
                XmlPullParser.TEXT -> if (inT) sb.append(parser.text.orEmpty())
                XmlPullParser.END_TAG -> when (parser.name) {
                    "t" -> inT = false
                    "si" -> {
                        inSi = false
                        list += sb.toString()
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun readZipEntry(inputStream: InputStream, targetName: String): ByteArray? {
        ZipInputStream(inputStream).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                if (entry.name == targetName) return zis.readBytes()
                entry = zis.nextEntry
            }
        }
        return null
    }

    private fun readAllSmallXmlEntries(inputStream: InputStream): Map<String, ByteArray> {
        val map = mutableMapOf<String, ByteArray>()
        ZipInputStream(inputStream).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            var total = 0L
            while (entry != null) {
                if (!entry.isDirectory && entry.name.endsWith(".xml") && !entry.name.contains("..")) {
                    val bytes = zis.readBytes()
                    total += bytes.size
                    if (total > 20 * 1024 * 1024) break
                    map[entry.name] = bytes
                }
                entry = zis.nextEntry
            }
        }
        return map
    }

    private fun putEntry(zos: ZipOutputStream, name: String, content: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun escapeXml(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> if (ch.code >= 0x20 || ch == '\t' || ch == '\n' || ch == '\r') append(ch)
            }
        }
    }

    private fun columnLetter(index: Int): String {
        var idx = index
        val sb = StringBuilder()
        while (idx >= 0) {
            sb.insert(0, ('A'.code + (idx % 26)).toChar())
            idx = idx / 26 - 1
        }
        return sb.toString()
    }
}

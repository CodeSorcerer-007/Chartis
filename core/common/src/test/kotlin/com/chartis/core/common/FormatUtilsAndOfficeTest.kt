package com.chartis.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class FormatUtilsAndOfficeTest {

    @Test
    fun sanitizeFilename_removesUnsafeCharsAndFallbacks() {
        assertEquals("Receipt_2026_Store", FormatUtils.sanitizeFilename("Receipt/2026:Store*?"))
        assertEquals("Document", FormatUtils.sanitizeFilename("///...   "))
    }

    @Test
    fun resolveUniqueName_handlesCaseInsensitiveConflicts() {
        val existing = setOf("invoice_2026", "invoice_2026_2")
        assertEquals("Invoice_2026_3", FormatUtils.resolveUniqueName("Invoice_2026", existing))
    }

    @Test
    fun formatFromTemplate_substitutesFields() {
        val result = FormatUtils.formatFromTemplate(
            template = "{document_type}_{date}_{merchant_or_title}",
            documentType = "Receipt",
            epochMillis = 1700000000000L,
            titleOrMerchant = "Acme / Coffee",
        )
        assertTrue(result.startsWith("receipt_2023-11-"))
        assertTrue(result.endsWith("_Acme _ Coffee") || result.contains("Acme"))
    }

    @Test
    fun detectFormat_readsMagicBytes() {
        assertEquals(DocumentFormat.PDF, FormatUtils.detectFormat("unknown.bin", null, "%PDF-1.7".toByteArray()))
        assertEquals(DocumentFormat.RTF, FormatUtils.detectFormat(null, null, "{\\rtf1\\ansi Hello}".toByteArray()))
        assertFalse(DocumentFormat.LEGACY_DOC.isPreviewableInApp)
    }

    @Test
    fun officeDocxAndXlsxAndCsv_roundTrip() {
        val docxOut = ByteArrayOutputStream()
        OfficeDocumentHelper.writeDocx("Test Title", listOf("Line 1", "Line & 2 <tag>"), docxOut).getOrThrow()
        // Zip magic header check
        val bytes = docxOut.toByteArray()
        assertEquals('P'.code.toByte(), bytes[0])
        assertEquals('K'.code.toByte(), bytes[1])

        val csvOut = ByteArrayOutputStream()
        OfficeDocumentHelper.writeCsv(listOf(listOf("Item", "Amount"), listOf("Coffee, Hot", "4.50")), csvOut).getOrThrow()
        val csvText = csvOut.toString("UTF-8")
        assertTrue(csvText.contains("\"Coffee, Hot\""))
        assertTrue(csvText.contains("4.50"))

        val xlsxOut = ByteArrayOutputStream()
        OfficeDocumentHelper.writeXlsx("Receipts", listOf(listOf("Merchant", "Total"), listOf("Store", "12.34")), xlsxOut).getOrThrow()
        val xlsxBytes = xlsxOut.toByteArray()
        assertEquals('P'.code.toByte(), xlsxBytes[0])
    }

    @Test
    fun rtfParser_extractsReadableText() {
        val rtf = "{\\rtf1\\ansi{\\fonttbl\\f0 Arial;}Hello \\b World\\b0\\par Next line}"
        val text = OfficeDocumentHelper.readRtfText(ByteArrayInputStream(rtf.toByteArray())).getOrThrow()
        assertTrue(text.contains("Hello"))
        assertTrue(text.contains("World"))
        assertTrue(text.contains("Next line"))
    }
}

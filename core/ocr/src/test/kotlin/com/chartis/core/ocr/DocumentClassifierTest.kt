package com.chartis.core.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentClassifierTest {

    @Test
    fun classifyReceipt_extractsMerchantTotalTaxAndDate() {
        val sample = """
            BLUE BOTTLE COFFEE
            300 Webster St, Oakland
            Date: 2026-11-12
            Receipt #REC-4481
            Subtotal         4.50
            Tax              0.42
            Total Due:       ${'$'}4.92
            support@bluebottle.example
        """.trimIndent()
        val fields = DocumentClassifier.classifyAndExtract(sample)
        assertEquals(DocumentCategory.RECEIPT, fields.category)
        assertEquals("BLUE BOTTLE COFFEE", fields.merchantOrVendor)
        assertEquals("2026-11-12", fields.detectedDate)
        assertTrue(fields.totalAmount?.contains("4.92") == true)
        assertTrue(fields.taxAmount?.contains("0.42") == true)
        assertEquals(listOf("support@bluebottle.example"), fields.emails)
    }

    @Test
    fun classifyInvoice_detectsInvoiceCategory() {
        val invoiceSample = """
            ACME DESIGN STUDIO LLC
            Bill To: Northwind Corp
            Invoice #INV-9001
            Payment Terms: Net 30
            Total Due: 1250.00
        """.trimIndent()
        val fields = DocumentClassifier.classifyAndExtract(invoiceSample)
        assertEquals(DocumentCategory.INVOICE, fields.category)
        assertEquals("INV-9001", fields.invoiceNumber)
    }

    @Test
    fun extractTableRows_groupsAlignedLinesIntoColumns() {
        val lines = listOf(
            OcrLineBox("Item", 0.05f, 0.10f, 0.25f, 0.13f),
            OcrLineBox("Price", 0.70f, 0.102f, 0.90f, 0.132f),
            OcrLineBox("Notebook", 0.05f, 0.20f, 0.35f, 0.23f),
            OcrLineBox("9.99", 0.72f, 0.201f, 0.90f, 0.231f),
        )
        val rows = DocumentClassifier.extractTableRows(lines)
        assertEquals(2, rows.size)
        assertEquals(listOf("Item", "Price"), rows[0])
        assertEquals(listOf("Notebook", "9.99"), rows[1])
    }
}

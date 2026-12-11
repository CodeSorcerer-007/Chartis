package com.chartis.docscanner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.chartis.core.ocr.OcrLineBox
import com.chartis.core.ocr.OcrWordBox
import com.chartis.core.ocr.PageOcrResult
import com.chartis.core.pdf.BakedAnnotation
import com.chartis.core.pdf.PdfCompressionPreset
import com.chartis.core.pdf.PdfCreatePageInput
import com.chartis.core.pdf.PdfPageSize
import com.chartis.core.pdf.PdfRedactionZone
import com.chartis.core.storage.RestoreConflictPolicy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ChartisEndToEndAndroidTest {

    private fun app(): ChartisApplication = ApplicationProvider.getApplicationContext()

    private fun createSyntheticPageImage(dir: File, name: String, label: String): File {
        val bmp = Bitmap.createBitmap(800, 1100, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 48f
        }
        c.drawText(label, 80f, 180f, paint)
        c.drawText("SECRET_SSN_123_45_6789", 80f, 340f, paint)
        val f = File(dir, name)
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bmp.recycle()
        return f
    }

    @Test
    fun fullPdfPipeline_createSearchableMergeSplitProtectRedactSanitize() = runTest {
        val c = app().container
        val tmpDir = File(app().cacheDir, "e2e_pdf_${System.nanoTime()}").apply { mkdirs() }
        try {
            val img1 = createSyntheticPageImage(tmpDir, "p1.jpg", "Chartis Invoice 9001")
            val img2 = createSyntheticPageImage(tmpDir, "p2.jpg", "Chartis Receipt 9002")

            val ocr1 = PageOcrResult(
                fullText = "Chartis Invoice 9001\nSECRET_SSN_123_45_6789",
                lines = listOf(
                    OcrLineBox(
                        text = "Chartis Invoice 9001",
                        left = 0.1f, top = 0.12f, right = 0.7f, bottom = 0.18f,
                        words = listOf(
                            OcrWordBox("Chartis", 0.1f, 0.12f, 0.3f, 0.18f),
                            OcrWordBox("Invoice", 0.32f, 0.12f, 0.52f, 0.18f),
                            OcrWordBox("9001", 0.54f, 0.12f, 0.7f, 0.18f),
                        ),
                    ),
                    OcrLineBox(
                        text = "SECRET_SSN_123_45_6789",
                        left = 0.1f, top = 0.28f, right = 0.8f, bottom = 0.35f,
                        words = listOf(OcrWordBox("SECRET_SSN_123_45_6789", 0.1f, 0.28f, 0.8f, 0.35f)),
                    ),
                ),
            )

            // 1. Create searchable PDF
            val pdf1 = File(tmpDir, "doc1.pdf")
            c.pdfEngine.createPdfFromImages(
                pages = listOf(PdfCreatePageInput(img1, ocr1)),
                destFile = pdf1,
                pageSize = PdfPageSize.A4,
                embedOcrTextLayer = true,
                title = "Invoice 9001",
            ).getOrThrow()
            assertTrue(pdf1.exists() && pdf1.length() > 1000)

            val hits = c.pdfEngine.searchInPdf(pdf1, "9001").getOrThrow()
            assertEquals(1, hits.size)

            // 2. Create 2nd PDF and Merge
            val pdf2 = File(tmpDir, "doc2.pdf")
            c.pdfEngine.createPdfFromImages(listOf(PdfCreatePageInput(img2, null)), pdf2).getOrThrow()

            val merged = File(tmpDir, "merged.pdf")
            c.pdfEngine.mergePdfs(listOf(pdf1, pdf2), merged).getOrThrow()
            assertEquals(2, c.pdfRenderer.getPageCount(merged).getOrThrow())

            // 3. Split merged PDF
            val splitParts = c.pdfEngine.splitPdf(merged, listOf(0..0, 1..1), tmpDir, "split").getOrThrow()
            assertEquals(2, splitParts.size)

            // 4. Compress
            val compressed = File(tmpDir, "compressed.pdf")
            val compReport = c.pdfEngine.compressPdf(merged, compressed, PdfCompressionPreset.SMALL_FILE).getOrThrow()
            assertTrue(compReport.imagesProcessed >= 2)

            // 5. Bake annotation & verify page count
            val annotated = File(tmpDir, "annotated.pdf")
            c.pdfEngine.fillFormAndBakeAnnotations(
                sourceFile = pdf1,
                destFile = annotated,
                formValues = emptyMap(),
                checkboxValues = emptyMap(),
                flattenForms = false,
                bakedAnnotations = listOf(
                    BakedAnnotation(pageIndex = 0, type = "HIGHLIGHT", rectLeft = 0.1f, rectTop = 0.1f, rectRight = 0.5f, rectBottom = 0.2f),
                ),
            ).getOrThrow()
            assertEquals(1, c.pdfRenderer.getPageCount(annotated).getOrThrow())

            // 6. Password-protect and unlock
            val protectedPdf = File(tmpDir, "protected.pdf")
            c.pdfEngine.protectWithPassword(pdf1, protectedPdf, "pass1234").getOrThrow()
            val meta = c.pdfEngine.inspectMetadata(protectedPdf, "pass1234").getOrThrow()
            assertTrue(meta.isEncrypted)

            val unlockedPdf = File(tmpDir, "unlocked.pdf")
            c.pdfEngine.removePassword(protectedPdf, unlockedPdf, "pass1234").getOrThrow()
            assertFalse(c.pdfEngine.inspectMetadata(unlockedPdf).getOrThrow().isEncrypted)

            // 7. Permanent redaction & verification
            val redactedPdf = File(tmpDir, "redacted.pdf")
            val redactionReport = c.pdfEngine.redactPermanently(
                sourceFile = pdf1,
                destFile = redactedPdf,
                zones = listOf(PdfRedactionZone(0, RectF(0.05f, 0.24f, 0.9f, 0.4f))),
            ).getOrThrow()
            assertTrue(redactionReport.verifiedNoRecoverableText)
            val extractedAfter = c.pdfEngine.extractAllTextByPage(redactedPdf).getOrThrow().joinToString()
            assertFalse(extractedAfter.contains("SECRET_SSN"))

            // 8. Metadata sanitization
            val sanitizedPdf = File(tmpDir, "sanitized.pdf")
            val sanitizedInfo = c.pdfEngine.updateOrSanitizeMetadata(pdf1, sanitizedPdf, sanitizeAll = true).getOrThrow()
            assertEquals("", sanitizedInfo.title)
            assertEquals(0, sanitizedInfo.attachmentCount)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun vaultEncryption_encryptsAtRestAndHidesPlaintext() = runTest {
        val c = app().container
        val tmpDir = File(app().cacheDir, "e2e_vault_${System.nanoTime()}").apply { mkdirs() }
        try {
            val dek = c.vaultCrypto.configureVaultWithPin("2468").getOrThrow()
            c.vaultSession.unlock(dek)

            val plain = File(tmpDir, "secret.txt").apply { writeText("TOP_SECRET_BANK_CREDENTIALS_9981") }
            val encrypted = File(tmpDir, "secret.chv")
            c.vaultCrypto.encryptFile(dek, plain, encrypted)
            assertTrue(c.vaultCrypto.isEncryptedVaultFile(encrypted))

            // Verify raw encrypted bytes do NOT contain plaintext secret
            val rawBytesText = encrypted.readBytes().toString(Charsets.ISO_8859_1)
            assertFalse(rawBytesText.contains("TOP_SECRET_BANK_CREDENTIALS"))

            // Wrong PIN fails
            assertTrue(c.vaultCrypto.unlockWithPin("0000").isFailure)

            // Correct PIN unwraps DEK and decrypts faithfully
            val unlockedDek = c.vaultCrypto.unlockWithPin("2468").getOrThrow()
            val decrypted = File(tmpDir, "decrypted.txt")
            c.vaultCrypto.decryptFile(unlockedDek, encrypted, decrypted)
            assertEquals("TOP_SECRET_BANK_CREDENTIALS_9981", decrypted.readText())
        } finally {
            c.vaultSession.lock()
            c.vaultCrypto.resetVaultKeysCompletely()
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun ocrAndBackupPipeline_recognizesSyntheticDocumentAndVerifiesBackup() = runTest {
        val c = app().container
        val tmpDir = File(app().cacheDir, "e2e_ocr_bk_${System.nanoTime()}").apply { mkdirs() }
        try {
            val img = createSyntheticPageImage(tmpDir, "scan.jpg", "RECEIPT TOTAL 42.50")
            val bmp = android.graphics.BitmapFactory.decodeFile(img.absolutePath)
            val ocrRes = c.ocrEngine.recognizeBitmap(bmp).getOrThrow()
            bmp.recycle()
            assertTrue("Expected ML Kit OCR to detect RECEIPT/42.50, got '${ocrRes.fullText}'", ocrRes.fullText.contains("42.50") || ocrRes.fullText.contains("RECEIPT"))

            // Register document and export encrypted backup + verify + restore
            val savedDoc = c.documentRepository.registerDerivedDocument(img, "BackupTestDoc", com.chartis.core.common.DocumentFormat.JPEG).getOrThrow()
            assertNotNull(c.documentRepository.getDocumentOnce(savedDoc.id))

            val backupFile = File(tmpDir, "test.chartisbackup")
            val verify = c.documentRepository.exportVerifiedBackup(Uri.fromFile(backupFile), "bkpass123").getOrThrow()
            assertTrue(verify.verifiedChecksums >= 1)
            assertTrue(verify.isEncrypted)

            val preview = c.documentRepository.previewRestoreBackup(Uri.fromFile(backupFile), "bkpass123").getOrThrow()
            assertTrue(preview.manifest.documents.any { it.title == savedDoc.title })

            val restoredCount = c.documentRepository.restoreFromBackup(Uri.fromFile(backupFile), "bkpass123", RestoreConflictPolicy.RENAME).getOrThrow()
            assertTrue(restoredCount >= 1)

            // Cleanup test doc
            c.documentRepository.permanentlyDelete(savedDoc.id)
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun benchmark_ocrPdfRenderAndLargeFtsSearch() = runTest {
        val c = app().container
        val tmpDir = File(app().cacheDir, "e2e_bench_${System.nanoTime()}").apply { mkdirs() }
        try {
            // 1. Measure OCR throughput on 1200x1600 text page
            val bmp = Bitmap.createBitmap(1200, 1600, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 36f }
            for (line in 0 until 22) {
                canvas.drawText("Invoice line $line: Chartis Scanner Benchmark Item #${1000 + line}  $${line * 12}.50", 60f, 90f + line * 65f, paint)
            }
            val ocrStart = android.os.SystemClock.elapsedRealtime()
            val ocrRes = c.ocrEngine.recognizeBitmap(bmp).getOrThrow()
            val ocrMs = android.os.SystemClock.elapsedRealtime() - ocrStart
            assertTrue(ocrRes.fullText.contains("Benchmark"))

            val imgFile = File(tmpDir, "bench.jpg").apply {
                outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            }
            bmp.recycle()

            // 2. Measure Searchable PDF creation + render latency
            val pdfFile = File(tmpDir, "bench.pdf")
            val pdfStart = android.os.SystemClock.elapsedRealtime()
            c.pdfEngine.createPdfFromImages(
                pages = listOf(PdfCreatePageInput(imgFile, ocrRes)),
                destFile = pdfFile,
                embedOcrTextLayer = true,
            ).getOrThrow()
            val pdfCreateMs = android.os.SystemClock.elapsedRealtime() - pdfStart

            val renderStart = android.os.SystemClock.elapsedRealtime()
            val rendered = c.pdfRenderer.renderPage(pdfFile, 0, 1280, cacheable = false).getOrThrow()
            val pdfRenderMs = android.os.SystemClock.elapsedRealtime() - renderStart
            rendered.recycle()

            // 3. Seed 300 documents and measure Room FTS4 search latency
            val db = androidx.room.Room.inMemoryDatabaseBuilder(app(), com.chartis.core.database.ChartisDatabase::class.java).build()
            try {
                val docDao = db.documentDao()
                val now = System.currentTimeMillis()
                for (i in 1..300) {
                    docDao.upsert(
                        com.chartis.core.database.DocumentEntity(
                            id = "bench-$i",
                            title = if (i == 175) "Target Medical Insurance Policy" else "Scanned Receipt #$i",
                            originalFilename = "doc_$i.pdf",
                            format = "PDF",
                            mimeType = "application/pdf",
                            filePath = "documents/bench-$i.pdf",
                            ocrText = "Merchant Store $i Subtotal 15.00 Tax 1.20 " + if (i == 175) "SpecialPolicyToken77" else "GeneralItem",
                            ocrStatus = "DONE",
                            createdAt = now + i,
                            modifiedAt = now + i,
                        ),
                    )
                }
                val ftsStart = android.os.SystemClock.elapsedRealtime()
                val ftsHits = docDao.searchFts("SpecialPolicyToken77*")
                val ftsMs = android.os.SystemClock.elapsedRealtime() - ftsStart
                assertEquals(1, ftsHits.size)

                android.util.Log.i(
                    "CHARTIS_BENCH",
                    "ocrMs=$ocrMs pdfCreateMs=$pdfCreateMs pdfRenderMs=$pdfRenderMs fts300DocsMs=$ftsMs ocrChars=${ocrRes.fullText.length}",
                )
            } finally {
                db.close()
            }
        } finally {
            tmpDir.deleteRecursively()
        }
    }
}

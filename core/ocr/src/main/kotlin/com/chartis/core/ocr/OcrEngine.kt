package com.chartis.core.ocr

import android.graphics.Bitmap
import com.chartis.core.common.AppError
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Offline-first OCR & barcode recognition powered by ML Kit bundled Latin text recognizer
 * and bundled barcode scanner. Requires zero internet access or user account.
 */
class OcrEngine {

    private val latinRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val barcodeScanner by lazy {
        BarcodeScanning.getClient()
    }

    fun availableLanguagePacks(): List<OcrLanguagePack> = listOf(
        OcrLanguagePack(
            code = "en-Latn",
            displayName = "Latin Script (Offline)",
            scriptsCovered = "English, Spanish, French, German, Italian, Portuguese, Dutch, Polish, Nordic, Turkish",
            isBundledOffline = true,
            isInstalled = true,
            statusNote = "Installed on device. Works 100% offline.",
        ),
        OcrLanguagePack(
            code = "hi-Deva",
            displayName = "Devanagari",
            scriptsCovered = "Hindi, Marathi, Nepali, Sanskrit",
            isBundledOffline = false,
            isInstalled = false,
            statusNote = "Optional script pack not bundled in offline base build.",
        ),
        OcrLanguagePack(
            code = "zh-Hans",
            displayName = "Chinese (Simplified / Traditional)",
            scriptsCovered = "Mandarin, Cantonese",
            isBundledOffline = false,
            isInstalled = false,
            statusNote = "Optional script pack not bundled in offline base build.",
        ),
        OcrLanguagePack(
            code = "ja-Jpan",
            displayName = "Japanese",
            scriptsCovered = "Kanji, Hiragana, Katakana",
            isBundledOffline = false,
            isInstalled = false,
            statusNote = "Optional script pack not bundled in offline base build.",
        ),
        OcrLanguagePack(
            code = "ko-Kore",
            displayName = "Korean",
            scriptsCovered = "Hangul",
            isBundledOffline = false,
            isInstalled = false,
            statusNote = "Optional script pack not bundled in offline base build.",
        ),
    )

    suspend fun recognizeBitmap(
        bitmap: Bitmap,
        languageCode: String = "en-Latn",
        scanBarcodes: Boolean = true,
    ): Result<PageOcrResult> = runCatching {
        val pack = availableLanguagePacks().firstOrNull { it.code == languageCode }
        if (pack != null && !pack.isInstalled) {
            throw AppError.OcrFailure(
                "${pack.displayName} offline pack is not installed. Switch to Latin Script (Offline) or install the script module.",
            )
        }
        val image = InputImage.fromBitmap(bitmap, 0)
        val w = bitmap.width.toFloat().coerceAtLeast(1f)
        val h = bitmap.height.toFloat().coerceAtLeast(1f)

        val mlText = suspendCancellableCoroutine { cont ->
            latinRecognizer.process(image)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result)
                }
                .addOnFailureListener { e ->
                    if (cont.isActive) cont.resumeWithException(AppError.OcrFailure("Text recognition failed.", e))
                }
        }

        val lines = mutableListOf<OcrLineBox>()
        val confidences = mutableListOf<Float>()
        val langs = linkedSetOf<String>()

        for (block in mlText.textBlocks) {
            for (line in block.lines) {
                if (line.recognizedLanguage.isNotBlank() && line.recognizedLanguage != "und") {
                    langs += line.recognizedLanguage
                }
                val lineConf = line.confidence.takeIf { it > 0f && it <= 1f }
                val words = line.elements.mapNotNull { el ->
                    val box = el.boundingBox ?: return@mapNotNull null
                    val c = el.confidence.takeIf { it > 0f && it <= 1f }
                    if (c != null) confidences += c
                    OcrWordBox(
                        text = el.text,
                        left = (box.left / w).coerceIn(0f, 1f),
                        top = (box.top / h).coerceIn(0f, 1f),
                        right = (box.right / w).coerceIn(0f, 1f),
                        bottom = (box.bottom / h).coerceIn(0f, 1f),
                        confidence = c,
                    )
                }
                val box = line.boundingBox
                if (box != null) {
                    lines += OcrLineBox(
                        text = line.text,
                        left = (box.left / w).coerceIn(0f, 1f),
                        top = (box.top / h).coerceIn(0f, 1f),
                        right = (box.right / w).coerceIn(0f, 1f),
                        bottom = (box.bottom / h).coerceIn(0f, 1f),
                        confidence = lineConf,
                        words = words,
                    )
                }
            }
        }

        val barcodes = if (scanBarcodes) detectBarcodes(image).getOrDefault(emptyList()) else emptyList()
        val meanConf = if (confidences.isNotEmpty()) confidences.average().toFloat() else null

        PageOcrResult(
            fullText = mlText.text.trim(),
            lines = lines.sortedWith(compareBy({ it.top }, { it.left })),
            meanConfidence = meanConf,
            detectedLanguages = langs.toList(),
            barcodes = barcodes,
        )
    }

    suspend fun detectBarcodes(bitmap: Bitmap): Result<List<DetectedBarcode>> =
        detectBarcodes(InputImage.fromBitmap(bitmap, 0))

    private suspend fun detectBarcodes(image: InputImage): Result<List<DetectedBarcode>> = runCatching {
        val raw = suspendCancellableCoroutine { cont ->
            barcodeScanner.process(image)
                .addOnSuccessListener { list -> if (cont.isActive) cont.resume(list) }
                .addOnFailureListener { e -> if (cont.isActive) cont.resumeWithException(e) }
        }
        raw.mapNotNull { bc ->
            val value = bc.rawValue ?: bc.displayValue ?: return@mapNotNull null
            DetectedBarcode(
                rawValue = value,
                displayValue = bc.displayValue ?: value,
                formatLabel = formatName(bc.format),
            )
        }
    }

    private fun formatName(format: Int): String = when (format) {
        Barcode.FORMAT_QR_CODE -> "QR Code"
        Barcode.FORMAT_CODE_128 -> "Code 128"
        Barcode.FORMAT_CODE_39 -> "Code 39"
        Barcode.FORMAT_EAN_13 -> "EAN-13"
        Barcode.FORMAT_EAN_8 -> "EAN-8"
        Barcode.FORMAT_UPC_A -> "UPC-A"
        Barcode.FORMAT_PDF417 -> "PDF417"
        Barcode.FORMAT_DATA_MATRIX -> "Data Matrix"
        Barcode.FORMAT_AZTEC -> "Aztec"
        else -> "Barcode"
    }
}

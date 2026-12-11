package com.chartis.core.vision

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.chartis.core.common.AppError
import com.chartis.core.common.DocumentFormat
import kotlinx.serialization.Serializable
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

enum class FilterMode(val label: String) {
    ORIGINAL("Original"),
    AUTO_COLOR("Auto Color"),
    MAGIC_DOCUMENT("Magic Doc"),
    GRAYSCALE("Grayscale"),
    BLACK_AND_WHITE("B&W Text"),
    WHITEBOARD("Whiteboard"),
}

@Serializable
data class EnhanceParams(
    val quad: EdgeQuad = EdgeQuad.FULL,
    val filterMode: FilterMode = FilterMode.AUTO_COLOR,
    val rotationDegrees: Int = 0,
    val fineAngleDegrees: Float = 0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val exposure: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val bwThresholdBias: Float = 0.14f,
    val sharpen: Float = 0.15f,
    val denoise: Float = 0f,
)

/**
 * Non-destructive document enhancement pipeline: rotation, straighten, flip, perspective crop,
 * shadow/illumination normalization, adaptive Bradley-Roth B&W thresholding, tone controls,
 * denoise, and sharpening.
 */
object ImageEnhancer {

    fun processPage(original: Bitmap, params: EnhanceParams, maxDimension: Int = 2400): Bitmap {
        var current = PerspectiveWarper.warp(original, params.quad, maxDimension)

        // Apply rotation, fine straighten, and flips
        val totalAngle = (params.rotationDegrees % 360) + params.fineAngleDegrees
        if (totalAngle != 0f || params.flipHorizontal || params.flipVertical) {
            val m = Matrix().apply {
                if (params.flipHorizontal || params.flipVertical) {
                    postScale(if (params.flipHorizontal) -1f else 1f, if (params.flipVertical) -1f else 1f)
                }
                if (totalAngle != 0f) {
                    postRotate(totalAngle)
                }
            }
            val rotated = Bitmap.createBitmap(current, 0, 0, current.width, current.height, m, true)
            if (current !== original) current.recycle()
            current = rotated
        }

        // Apply filter preset
        val filtered = when (params.filterMode) {
            FilterMode.ORIGINAL -> current
            FilterMode.AUTO_COLOR -> applyColorMatrix(current, contrast = 1.15f, brightness = 10f, saturation = 1.12f)
            FilterMode.MAGIC_DOCUMENT -> applyBackgroundWhitening(current, strength = 0.85f)
            FilterMode.GRAYSCALE -> applyColorMatrix(current, contrast = 1.12f, brightness = 6f, saturation = 0f)
            FilterMode.BLACK_AND_WHITE -> applyBradleyAdaptiveThreshold(current, params.bwThresholdBias)
            FilterMode.WHITEBOARD -> applyBackgroundWhitening(current, strength = 1.0f, boostColor = true)
        }
        if (filtered !== current && current !== original) current.recycle()
        current = filtered

        // Apply user tone sliders (brightness, contrast, exposure, shadows/highlights)
        val hasToneEdit = params.brightness != 0f || params.contrast != 1f ||
            params.exposure != 0f || params.shadows != 0f || params.highlights != 0f
        if (hasToneEdit) {
            val toned = applyToneAdjustments(current, params)
            if (toned !== current && current !== original) current.recycle()
            current = toned
        }

        if (params.denoise > 0.05f) {
            val denoised = applySoftDenoise(current, params.denoise)
            if (denoised !== current && current !== original) current.recycle()
            current = denoised
        }

        if (params.sharpen > 0.05f) {
            val sharpened = applyUnsharpMask(current, params.sharpen)
            if (sharpened !== current && current !== original) current.recycle()
            current = sharpened
        }

        return current
    }

    private fun applyColorMatrix(source: Bitmap, contrast: Float, brightness: Float, saturation: Float): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cm = ColorMatrix().apply { setSaturation(saturation) }
        val scale = contrast
        val translate = (-0.5f * scale + 0.5f) * 255f + brightness
        val tone = ColorMatrix(
            floatArrayOf(
                scale, 0f, 0f, 0f, translate,
                0f, scale, 0f, 0f, translate,
                0f, 0f, scale, 0f, translate,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        cm.postConcat(tone)
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    /**
     * Normalizes uneven lighting / shadows by estimating local background illumination on a downscaled
     * box-blurred grid and dividing pixel intensities against the estimated paper brightness.
     */
    private fun applyBackgroundWhitening(
        source: Bitmap,
        strength: Float,
        boostColor: Boolean = false,
    ): Bitmap {
        val w = source.width
        val h = source.height
        val bgW = (w / 16).coerceIn(24, 96)
        val bgH = (h / 16).coerceIn(24, 96)
        val small = Bitmap.createScaledBitmap(source, bgW, bgH, true)
        val bgPixels = IntArray(bgW * bgH)
        small.getPixels(bgPixels, 0, bgW, 0, 0, bgW, bgH)
        small.recycle()

        // Local max filter in 5x5 neighborhood on the coarse grid approximates paper background color
        val dilated = IntArray(bgW * bgH)
        for (y in 0 until bgH) {
            for (x in 0 until bgW) {
                var maxR = 40
                var maxG = 40
                var maxB = 40
                for (dy in -2..2) {
                    val ny = (y + dy).coerceIn(0, bgH - 1)
                    for (dx in -2..2) {
                        val nx = (x + dx).coerceIn(0, bgW - 1)
                        val c = bgPixels[ny * bgW + nx]
                        maxR = max(maxR, (c shr 16) and 0xFF)
                        maxG = max(maxG, (c shr 8) and 0xFF)
                        maxB = max(maxB, c and 0xFF)
                    }
                }
                dilated[y * bgW + x] = (0xFF shl 24) or (maxR shl 16) or (maxG shl 8) or maxB
            }
        }
        val bgUp = Bitmap.createBitmap(bgW, bgH, Bitmap.Config.ARGB_8888).apply {
            setPixels(dilated, 0, bgW, 0, 0, bgW, bgH)
        }
        val fullBg = Bitmap.createScaledBitmap(bgUp, w, h, true)
        bgUp.recycle()

        val srcPx = IntArray(w * h)
        val bgPx = IntArray(w * h)
        source.getPixels(srcPx, 0, w, 0, 0, w, h)
        fullBg.getPixels(bgPx, 0, w, 0, 0, w, h)
        fullBg.recycle()

        val contrastGain = if (boostColor) 1.25f else 1.15f
        for (i in srcPx.indices) {
            val s = srcPx[i]
            val b = bgPx[i]
            val sr = (s shr 16) and 0xFF
            val sg = (s shr 8) and 0xFF
            val sb = s and 0xFF

            val br = ((b shr 16) and 0xFF).coerceAtLeast(32)
            val bg = ((b shr 8) and 0xFF).coerceAtLeast(32)
            val bb = (b and 0xFF).coerceAtLeast(32)

            var nr = ((sr * 255f / br) * strength + sr * (1f - strength))
            var ng = ((sg * 255f / bg) * strength + sg * (1f - strength))
            var nb = ((sb * 255f / bb) * strength + sb * (1f - strength))

            nr = ((nr - 128f) * contrastGain + 134f).coerceIn(0f, 255f)
            ng = ((ng - 128f) * contrastGain + 134f).coerceIn(0f, 255f)
            nb = ((nb - 128f) * contrastGain + 134f).coerceIn(0f, 255f)
            srcPx[i] = (0xFF shl 24) or (nr.toInt() shl 16) or (ng.toInt() shl 8) or nb.toInt()
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(srcPx, 0, w, 0, 0, w, h)
        }
    }

    /**
     * O(N) Bradley-Roth integral-image adaptive thresholding for crisp B&W text pages.
     */
    private fun applyBradleyAdaptiveThreshold(source: Bitmap, tBias: Float): Bitmap {
        val w = source.width
        val h = source.height
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)

        val integral = LongArray(w * h)
        for (y in 0 until h) {
            var rowSum = 0L
            val offset = y * w
            for (x in 0 until w) {
                val c = px[offset + x]
                val luma = (((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
                px[offset + x] = luma
                rowSum += luma
                integral[offset + x] = rowSum + if (y > 0) integral[(y - 1) * w + x] else 0L
            }
        }

        val s = (max(w, h) / 18).coerceIn(12, 48)
        val half = s / 2
        val factor = (1f - tBias.coerceIn(0.03f, 0.35f))

        for (y in 0 until h) {
            val y1 = (y - half).coerceAtLeast(0)
            val y2 = (y + half).coerceAtMost(h - 1)
            val offset = y * w
            for (x in 0 until w) {
                val x1 = (x - half).coerceAtLeast(0)
                val x2 = (x + half).coerceAtMost(w - 1)
                val count = (x2 - x1 + 1) * (y2 - y1 + 1)
                var sum = integral[y2 * w + x2]
                if (y1 > 0) sum -= integral[(y1 - 1) * w + x2]
                if (x1 > 0) sum -= integral[y2 * w + x1 - 1]
                if (y1 > 0 && x1 > 0) sum += integral[(y1 - 1) * w + x1 - 1]

                val lum = px[offset + x]
                val isInk = (lum * count) < (sum * factor)
                px[offset + x] = if (isInk) 0xFF101010.toInt() else 0xFFFFFFFF.toInt()
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(px, 0, w, 0, 0, w, h)
        }
    }

    private fun applyToneAdjustments(source: Bitmap, params: EnhanceParams): Bitmap {
        val w = source.width
        val h = source.height
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        val expGain = 2f.pow(params.exposure)
        val brightOffset = params.brightness * 100f
        val contrast = params.contrast

        val lut = IntArray(256) { v ->
            var x = v.toFloat() * expGain
            if (params.shadows != 0f && x < 128f) {
                x += (1f - x / 128f) * params.shadows * 60f
            }
            if (params.highlights != 0f && x > 128f) {
                x += ((x - 128f) / 127f) * params.highlights * 60f
            }
            x = (x - 128f) * contrast + 128f + brightOffset
            x.roundToInt().coerceIn(0, 255)
        }

        for (i in px.indices) {
            val c = px[i]
            val r = lut[(c shr 16) and 0xFF]
            val g = lut[(c shr 8) and 0xFF]
            val b = lut[c and 0xFF]
            px[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(px, 0, w, 0, 0, w, h)
        }
    }

    private fun applySoftDenoise(source: Bitmap, amount: Float): Bitmap {
        val w = source.width
        val h = source.height
        val src = IntArray(w * h)
        val dst = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)
        System.arraycopy(src, 0, dst, 0, src.size)
        val alpha = amount.coerceIn(0f, 0.8f)

        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                var sr = 0
                var sg = 0
                var sb = 0
                for (dy in -1..1) {
                    val nr = (y + dy) * w
                    for (dx in -1..1) {
                        val c = src[nr + x + dx]
                        sr += (c shr 16) and 0xFF
                        sg += (c shr 8) and 0xFF
                        sb += c and 0xFF
                    }
                }
                val orig = src[row + x]
                val or = (orig shr 16) and 0xFF
                val og = (orig shr 8) and 0xFF
                val ob = orig and 0xFF
                val r = (or * (1f - alpha) + (sr / 9f) * alpha).roundToInt().coerceIn(0, 255)
                val g = (og * (1f - alpha) + (sg / 9f) * alpha).roundToInt().coerceIn(0, 255)
                val b = (ob * (1f - alpha) + (sb / 9f) * alpha).roundToInt().coerceIn(0, 255)
                dst[row + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(dst, 0, w, 0, 0, w, h)
        }
    }

    private fun applyUnsharpMask(source: Bitmap, amount: Float): Bitmap {
        val w = source.width
        val h = source.height
        val src = IntArray(w * h)
        val dst = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)
        System.arraycopy(src, 0, dst, 0, src.size)
        val strength = amount.coerceIn(0f, 1f) * 1.4f

        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val c = src[row + x]
                val t = src[row - w + x]
                val b = src[row + w + x]
                val l = src[row + x - 1]
                val r = src[row + x + 1]

                val cr = (c shr 16) and 0xFF
                val cg = (c shr 8) and 0xFF
                val cb = c and 0xFF

                val avgR = (((t shr 16) and 0xFF) + ((b shr 16) and 0xFF) + ((l shr 16) and 0xFF) + ((r shr 16) and 0xFF)) / 4f
                val avgG = (((t shr 8) and 0xFF) + ((b shr 8) and 0xFF) + ((l shr 8) and 0xFF) + ((r shr 8) and 0xFF)) / 4f
                val avgB = ((t and 0xFF) + (b and 0xFF) + (l and 0xFF) + (r and 0xFF)) / 4f

                val nr = (cr + (cr - avgR) * strength).roundToInt().coerceIn(0, 255)
                val ng = (cg + (cg - avgG) * strength).roundToInt().coerceIn(0, 255)
                val nb = (cb + (cb - avgB) * strength).roundToInt().coerceIn(0, 255)
                dst[row + x] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(dst, 0, w, 0, 0, w, h)
        }
    }
}

object PerceptualHasher {
    fun computeDHash(bitmap: Bitmap): Long {
        val small = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        var hash = 0L
        var bit = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val p1 = luma(small.getPixel(x, y))
                val p2 = luma(small.getPixel(x + 1, y))
                if (p1 > p2) {
                    hash = hash or (1L shl bit)
                }
                bit++
            }
        }
        small.recycle()
        return hash
    }

    fun hammingDistance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    private fun luma(c: Int): Int =
        (((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
}

data class ImageConversionOutcome(
    val outputFile: File,
    val originalWidth: Int,
    val originalHeight: Int,
    val outputWidth: Int,
    val outputHeight: Int,
    val originalBytes: Long,
    val outputBytes: Long,
    val format: DocumentFormat,
)

object ImageToolkit {

    fun decodeSafely(file: File, maxDimension: Int = 2560, formatHint: DocumentFormat? = null): Bitmap {
        if (!file.exists() || file.length() == 0L) {
            throw AppError.CorruptFile("Image file is missing or empty.")
        }
        if (formatHint == DocumentFormat.HEIC) {
            if (Build.VERSION.SDK_INT < 28) {
                throw AppError.UnsupportedFormat("HEIC", "HEIC decoding requires Android 9 (API 28) or higher.")
            }
            val source = ImageDecoder.createSource(file)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.isMutableRequired = true
                val maxSide = max(info.size.width, info.size.height)
                if (maxSide > maxDimension) {
                    val ratio = maxDimension.toFloat() / maxSide
                    decoder.setTargetSize(
                        (info.size.width * ratio).roundToInt().coerceAtLeast(1),
                        (info.size.height * ratio).roundToInt().coerceAtLeast(1),
                    )
                }
            }
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw AppError.CorruptFile("Unable to decode image dimensions.")
        }

        var inSampleSize = 1
        while ((bounds.outWidth / inSampleSize) > maxDimension || (bounds.outHeight / inSampleSize) > maxDimension) {
            inSampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeFile(file.absolutePath, opts)
            ?: throw AppError.CorruptFile("Image decoder returned null.")

        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        }
        return if (!matrix.isIdentity) {
            val fixed = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            raw.recycle()
            fixed
        } else {
            raw
        }
    }

    fun convertOrCompress(
        sourceFile: File,
        destFile: File,
        targetFormat: DocumentFormat,
        quality: Int = 85,
        targetWidth: Int? = null,
        targetHeight: Int? = null,
        scalePercent: Int? = null,
        sourceFormat: DocumentFormat? = null,
    ): ImageConversionOutcome {
        val originalBytes = sourceFile.length()
        val decoded = decodeSafely(sourceFile, maxDimension = 3600, formatHint = sourceFormat)
        val origW = decoded.width
        val origH = decoded.height

        val (outW, outH) = computeTargetSize(origW, origH, targetWidth, targetHeight, scalePercent)
        val scaled = if (outW != origW || outH != origH) {
            Bitmap.createScaledBitmap(decoded, outW, outH, true).also { decoded.recycle() }
        } else {
            decoded
        }

        // Flatten alpha on white only when exporting to JPEG (which has no alpha channel)
        val finalBitmap = if (targetFormat == DocumentFormat.JPEG && scaled.hasAlpha()) {
            Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888).apply {
                val c = Canvas(this)
                c.drawColor(android.graphics.Color.WHITE)
                c.drawBitmap(scaled, 0f, 0f, null)
                scaled.recycle()
            }
        } else {
            scaled
        }

        val compressFormat = when (targetFormat) {
            DocumentFormat.PNG -> Bitmap.CompressFormat.PNG
            DocumentFormat.WEBP -> if (Build.VERSION.SDK_INT >= 30) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            DocumentFormat.JPEG -> Bitmap.CompressFormat.JPEG
            else -> throw AppError.UnsupportedFormat(targetFormat.displayName, "Image conversion only outputs JPEG, PNG, or WebP.")
        }

        destFile.parentFile?.mkdirs()
        destFile.outputStream().use { out ->
            finalBitmap.compress(compressFormat, quality.coerceIn(10, 100), out)
        }
        val finalW = finalBitmap.width
        val finalH = finalBitmap.height
        finalBitmap.recycle()

        return ImageConversionOutcome(
            outputFile = destFile,
            originalWidth = origW,
            originalHeight = origH,
            outputWidth = finalW,
            outputHeight = finalH,
            originalBytes = originalBytes,
            outputBytes = destFile.length(),
            format = targetFormat,
        )
    }

    fun generateThumbnail(source: Bitmap, destFile: File, maxSide: Int = 360) {
        val scale = maxSide.toFloat() / max(source.width, source.height).coerceAtLeast(1)
        val thumb = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                source,
                (source.width * scale).roundToInt().coerceAtLeast(1),
                (source.height * scale).roundToInt().coerceAtLeast(1),
                true,
            )
        } else {
            source
        }
        destFile.parentFile?.mkdirs()
        destFile.outputStream().use { out ->
            thumb.compress(Bitmap.CompressFormat.JPEG, 82, out)
        }
        if (thumb !== source) thumb.recycle()
    }

    private fun computeTargetSize(
        origW: Int,
        origH: Int,
        targetW: Int?,
        targetH: Int?,
        scalePercent: Int?,
    ): Pair<Int, Int> {
        if (scalePercent != null && scalePercent in 5..200) {
            val f = scalePercent / 100f
            return (origW * f).roundToInt().coerceAtLeast(1) to (origH * f).roundToInt().coerceAtLeast(1)
        }
        if (targetW != null && targetW > 0 && targetH == null) {
            val ratio = targetW.toFloat() / origW
            return targetW to (origH * ratio).roundToInt().coerceAtLeast(1)
        }
        if (targetH != null && targetH > 0 && targetW == null) {
            val ratio = targetH.toFloat() / origH
            return (origW * ratio).roundToInt().coerceAtLeast(1) to targetH
        }
        if (targetW != null && targetH != null && targetW > 0 && targetH > 0) {
            val ratio = min(targetW.toFloat() / origW, targetH.toFloat() / origH)
            return (origW * ratio).roundToInt().coerceAtLeast(1) to (origH * ratio).roundToInt().coerceAtLeast(1)
        }
        return origW to origH
    }
}

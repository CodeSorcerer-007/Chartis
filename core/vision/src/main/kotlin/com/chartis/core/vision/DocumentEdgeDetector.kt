package com.chartis.core.vision

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

@Serializable
data class NormalizedPoint(val x: Float, val y: Float)

@Serializable
data class EdgeQuad(
    val topLeft: NormalizedPoint = NormalizedPoint(0.06f, 0.06f),
    val topRight: NormalizedPoint = NormalizedPoint(0.94f, 0.06f),
    val bottomRight: NormalizedPoint = NormalizedPoint(0.94f, 0.94f),
    val bottomLeft: NormalizedPoint = NormalizedPoint(0.06f, 0.94f),
) {
    fun ordered(): EdgeQuad {
        val pts = listOf(topLeft, topRight, bottomRight, bottomLeft)
        val tl = pts.minBy { it.x + it.y }
        val br = pts.maxBy { it.x + it.y }
        val tr = pts.maxBy { it.x - it.y }
        val bl = pts.minBy { it.x - it.y }
        return EdgeQuad(tl, tr, br, bl)
    }

    fun areaFraction(): Float {
        val pts = listOf(topLeft, topRight, bottomRight, bottomLeft)
        var area = 0f
        for (i in pts.indices) {
            val j = (i + 1) % pts.size
            area += pts[i].x * pts[j].y - pts[j].x * pts[i].y
        }
        return abs(area) * 0.5f
    }

    fun isFullFrame(): Boolean =
        topLeft.x <= 0.01f && topLeft.y <= 0.01f &&
            topRight.x >= 0.99f && topRight.y <= 0.01f &&
            bottomRight.x >= 0.99f && bottomRight.y >= 0.99f &&
            bottomLeft.x <= 0.01f && bottomLeft.y >= 0.99f

    companion object {
        val FULL = EdgeQuad(
            NormalizedPoint(0f, 0f),
            NormalizedPoint(1f, 0f),
            NormalizedPoint(1f, 1f),
            NormalizedPoint(0f, 1f),
        )
    }
}

data class FrameDetectionResult(
    val quad: EdgeQuad?,
    val confidence: Float,
    val sharpnessScore: Float,
    val meanLuma: Float,
    val glareRatio: Float,
    val isBlurry: Boolean,
    val isLowLight: Boolean,
    val isGlare: Boolean,
    val isSkewed: Boolean,
    val isIncomplete: Boolean,
    val guidanceHint: String?,
)

/**
 * Fast pure-Kotlin document boundary & quality detector for CameraX luma frames and bitmaps.
 * Runs on a downscaled analysis grid (~160px) to keep preview analysis under ~15ms on mid-range hardware.
 */
object DocumentEdgeDetector {

    fun analyzeLumaFrame(
        luma: ByteArray,
        width: Int,
        height: Int,
        rowStride: Int,
        rotationDegrees: Int,
    ): FrameDetectionResult {
        if (width <= 8 || height <= 8 || luma.isEmpty()) {
            return FrameDetectionResult(null, 0f, 0f, 128f, 0f, false, false, false, false, false, null)
        }
        val targetW = 128
        val targetH = ((height.toFloat() / width) * targetW).toInt().coerceIn(72, 200)
        val grid = IntArray(targetW * targetH)
        var sumLuma = 0L
        var glareCount = 0

        for (y in 0 until targetH) {
            val srcY = (y * height) / targetH
            val rowOffset = srcY * rowStride
            for (x in 0 until targetW) {
                val srcX = (x * width) / targetW
                val idx = (rowOffset + srcX).coerceIn(0, luma.lastIndex)
                val v = luma[idx].toInt() and 0xFF
                grid[y * targetW + x] = v
                sumLuma += v
                if (v >= 248) glareCount++
            }
        }

        val total = (targetW * targetH).coerceAtLeast(1)
        val meanLuma = sumLuma.toFloat() / total
        val glareRatio = glareCount.toFloat() / total

        // Apply display rotation to grid coordinates if needed
        val (rotGrid, rw, rh) = rotateGrid(grid, targetW, targetH, rotationDegrees)
        return detectOnGrayGrid(rotGrid, rw, rh, meanLuma, glareRatio)
    }

    fun detectFromBitmap(bitmap: android.graphics.Bitmap): EdgeQuad {
        val targetW = 140
        val targetH = ((bitmap.height.toFloat() / bitmap.width.coerceAtLeast(1)) * targetW).toInt().coerceIn(80, 220)
        val scaled = android.graphics.Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        val pixels = IntArray(targetW * targetH)
        scaled.getPixels(pixels, 0, targetW, 0, 0, targetW, targetH)
        if (scaled !== bitmap) scaled.recycle()

        val gray = IntArray(pixels.size)
        var sum = 0L
        for (i in pixels.indices) {
            val c = pixels[i]
            val l = ((((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8)
            gray[i] = l
            sum += l
        }
        val res = detectOnGrayGrid(gray, targetW, targetH, sum.toFloat() / gray.size, 0f)
        return res.quad ?: EdgeQuad(
            NormalizedPoint(0.05f, 0.05f),
            NormalizedPoint(0.95f, 0.05f),
            NormalizedPoint(0.95f, 0.95f),
            NormalizedPoint(0.05f, 0.95f),
        )
    }

    private fun detectOnGrayGrid(
        gray: IntArray,
        w: Int,
        h: Int,
        meanLuma: Float,
        glareRatio: Float,
    ): FrameDetectionResult {
        var laplacianSum = 0.0
        var laplacianSqSum = 0.0
        var count = 0
        val grad = IntArray(w * h)
        var maxGrad = 1

        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val c = gray[row + x]
                val lap = -4 * c + gray[row + x - 1] + gray[row + x + 1] + gray[row - w + x] + gray[row + w + x]
                laplacianSum += lap
                laplacianSqSum += lap.toDouble() * lap
                count++

                val gx = -gray[row - w + x - 1] + gray[row - w + x + 1] -
                    2 * gray[row + x - 1] + 2 * gray[row + x + 1] -
                    gray[row + w + x - 1] + gray[row + w + x + 1]
                val gy = -gray[row - w + x - 1] - 2 * gray[row - w + x] - gray[row - w + x + 1] +
                    gray[row + w + x - 1] + 2 * gray[row + w + x] + gray[row + w + x + 1]
                val mag = abs(gx) + abs(gy)
                grad[row + x] = mag
                if (mag > maxGrad) maxGrad = mag
            }
        }

        val meanLap = if (count > 0) laplacianSum / count else 0.0
        val lapVar = if (count > 0) (laplacianSqSum / count) - meanLap * meanLap else 0.0
        val sharpness = lapVar.toFloat().coerceAtLeast(0f)

        val edgeThresh = max(140, (maxGrad * 0.24f).toInt())
        var minSum = Int.MAX_VALUE
        var maxSum = Int.MIN_VALUE
        var minDiff = Int.MAX_VALUE
        var maxDiff = Int.MIN_VALUE
        var tl = NormalizedPoint(0.08f, 0.08f)
        var br = NormalizedPoint(0.92f, 0.92f)
        var tr = NormalizedPoint(0.92f, 0.08f)
        var bl = NormalizedPoint(0.08f, 0.92f)
        var edgeHits = 0

        val marginX = (w * 0.04f).toInt().coerceAtLeast(2)
        val marginY = (h * 0.04f).toInt().coerceAtLeast(2)
        for (y in marginY until h - marginY) {
            val row = y * w
            for (x in marginX until w - marginX) {
                if (grad[row + x] >= edgeThresh) {
                    edgeHits++
                    val s = x + y
                    val d = x - y
                    if (s < minSum) {
                        minSum = s
                        tl = NormalizedPoint(x.toFloat() / w, y.toFloat() / h)
                    }
                    if (s > maxSum) {
                        maxSum = s
                        br = NormalizedPoint(x.toFloat() / w, y.toFloat() / h)
                    }
                    if (d > maxDiff) {
                        maxDiff = d
                        tr = NormalizedPoint(x.toFloat() / w, y.toFloat() / h)
                    }
                    if (d < minDiff) {
                        minDiff = d
                        bl = NormalizedPoint(x.toFloat() / w, y.toFloat() / h)
                    }
                }
            }
        }

        val candidate = if (edgeHits >= 18) EdgeQuad(tl, tr, br, bl).ordered() else null
        val area = candidate?.areaFraction() ?: 0f
        val validQuad = if (candidate != null && area in 0.16f..0.94f && isConvex(candidate)) candidate else null

        val isLowLight = meanLuma < 52f
        val isBlurry = sharpness < 180f
        val isGlare = glareRatio > 0.16f
        val isIncomplete = validQuad != null && (
            validQuad.topLeft.x < 0.05f || validQuad.topLeft.y < 0.05f ||
                validQuad.bottomRight.x > 0.95f || validQuad.bottomRight.y > 0.95f
            )
        val isSkewed = validQuad != null && computeSkewFactor(validQuad) > 0.22f
        val confidence = if (validQuad == null) 0f else min(1f, (area * 0.9f) + (edgeHits / 300f).coerceAtMost(0.3f))

        val hint = when {
            isLowLight -> "Too dark — turn on torch or move to brighter light"
            isGlare -> "Strong glare detected — tilt slightly away from light"
            isBlurry -> "Hold steady to sharpen text"
            validQuad == null -> "Align document edges inside frame"
            isIncomplete -> "Move back slightly so all four corners are visible"
            isSkewed -> "Hold phone parallel to the page"
            else -> null
        }

        return FrameDetectionResult(
            quad = validQuad,
            confidence = confidence,
            sharpnessScore = sharpness,
            meanLuma = meanLuma,
            glareRatio = glareRatio,
            isBlurry = isBlurry,
            isLowLight = isLowLight,
            isGlare = isGlare,
            isSkewed = isSkewed,
            isIncomplete = isIncomplete,
            guidanceHint = hint,
        )
    }

    private fun isConvex(q: EdgeQuad): Boolean {
        val pts = listOf(q.topLeft, q.topRight, q.bottomRight, q.bottomLeft)
        var sign = 0f
        for (i in pts.indices) {
            val p0 = pts[i]
            val p1 = pts[(i + 1) % 4]
            val p2 = pts[(i + 2) % 4]
            val cross = (p1.x - p0.x) * (p2.y - p1.y) - (p1.y - p0.y) * (p2.x - p1.x)
            if (cross != 0f) {
                if (sign == 0f) sign = cross else if (sign * cross < 0f) return false
            }
        }
        return true
    }

    private fun computeSkewFactor(q: EdgeQuad): Float {
        val topW = hypot(q.topRight.x - q.topLeft.x, q.topRight.y - q.topLeft.y)
        val botW = hypot(q.bottomRight.x - q.bottomLeft.x, q.bottomRight.y - q.bottomLeft.y)
        val leftH = hypot(q.bottomLeft.x - q.topLeft.x, q.bottomLeft.y - q.topLeft.y)
        val rightH = hypot(q.bottomRight.x - q.topRight.x, q.bottomRight.y - q.topRight.y)
        val wDiff = abs(topW - botW) / max(topW, botW).coerceAtLeast(0.01f)
        val hDiff = abs(leftH - rightH) / max(leftH, rightH).coerceAtLeast(0.01f)
        return max(wDiff, hDiff)
    }

    private fun rotateGrid(grid: IntArray, w: Int, h: Int, rotation: Int): Triple<IntArray, Int, Int> {
        return when ((rotation % 360 + 360) % 360) {
            90 -> {
                val out = IntArray(w * h)
                for (y in 0 until h) for (x in 0 until w) {
                    out[x * h + (h - 1 - y)] = grid[y * w + x]
                }
                Triple(out, h, w)
            }
            180 -> {
                val out = IntArray(w * h)
                for (i in grid.indices) out[grid.lastIndex - i] = grid[i]
                Triple(out, w, h)
            }
            270 -> {
                val out = IntArray(w * h)
                for (y in 0 until h) for (x in 0 until w) {
                    out[(w - 1 - x) * h + y] = grid[y * w + x]
                }
                Triple(out, h, w)
            }
            else -> Triple(grid, w, h)
        }
    }
}

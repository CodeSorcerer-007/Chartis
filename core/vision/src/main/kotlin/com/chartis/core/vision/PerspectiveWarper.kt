package com.chartis.core.vision

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Perspective correction and page-splitting operations using native Skia poly-to-poly mapping.
 */
object PerspectiveWarper {

    fun warp(source: Bitmap, quad: EdgeQuad, maxDimension: Int = 2400): Bitmap {
        if (quad.isFullFrame()) return source
        val ordered = quad.ordered()
        val w = source.width.toFloat()
        val h = source.height.toFloat()

        val src = floatArrayOf(
            ordered.topLeft.x * w, ordered.topLeft.y * h,
            ordered.topRight.x * w, ordered.topRight.y * h,
            ordered.bottomRight.x * w, ordered.bottomRight.y * h,
            ordered.bottomLeft.x * w, ordered.bottomLeft.y * h,
        )

        val topWidth = hypot(src[2] - src[0], src[3] - src[1])
        val bottomWidth = hypot(src[4] - src[6], src[5] - src[7])
        val leftHeight = hypot(src[6] - src[0], src[7] - src[1])
        val rightHeight = hypot(src[4] - src[2], src[5] - src[3])

        var outW = max(topWidth, bottomWidth).roundToInt().coerceAtLeast(64)
        var outH = max(leftHeight, rightHeight).roundToInt().coerceAtLeast(64)

        val scale = max(outW, outH).toFloat()
        if (scale > maxDimension) {
            val ratio = maxDimension / scale
            outW = (outW * ratio).roundToInt().coerceAtLeast(64)
            outH = (outH * ratio).roundToInt().coerceAtLeast(64)
        }

        val dst = floatArrayOf(
            0f, 0f,
            outW.toFloat(), 0f,
            outW.toFloat(), outH.toFloat(),
            0f, outH.toFloat(),
        )

        val matrix = Matrix()
        if (!matrix.setPolyToPoly(src, 0, dst, 0, 4)) {
            return source
        }
        val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, matrix, paint)
        return output
    }

    fun splitBookSpread(source: Bitmap, splitRatio: Float = 0.5f): Pair<Bitmap, Bitmap> {
        val ratio = splitRatio.coerceIn(0.25f, 0.75f)
        val splitX = (source.width * ratio).roundToInt().coerceIn(32, source.width - 32)
        val left = Bitmap.createBitmap(source, 0, 0, splitX, source.height)
        val right = Bitmap.createBitmap(source, splitX, 0, source.width - splitX, source.height)
        return left to right
    }
}

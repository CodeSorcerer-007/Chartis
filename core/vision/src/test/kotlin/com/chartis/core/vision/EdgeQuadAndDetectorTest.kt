package com.chartis.core.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EdgeQuadAndDetectorTest {

    @Test
    fun orderedQuad_sortsCornersCorrectly() {
        val scrambled = EdgeQuad(
            topLeft = NormalizedPoint(0.9f, 0.9f),
            topRight = NormalizedPoint(0.1f, 0.1f),
            bottomRight = NormalizedPoint(0.1f, 0.9f),
            bottomLeft = NormalizedPoint(0.9f, 0.1f),
        )
        val ordered = scrambled.ordered()
        assertEquals(NormalizedPoint(0.1f, 0.1f), ordered.topLeft)
        assertEquals(NormalizedPoint(0.9f, 0.1f), ordered.topRight)
        assertEquals(NormalizedPoint(0.9f, 0.9f), ordered.bottomRight)
        assertEquals(NormalizedPoint(0.1f, 0.9f), ordered.bottomLeft)
        assertTrue(ordered.areaFraction() > 0.6f)
    }

    @Test
    fun analyzeLumaFrame_detectsLowLightAndRectangle() {
        val w = 160
        val h = 220
        val dark = ByteArray(w * h) { 12 }
        val darkRes = DocumentEdgeDetector.analyzeLumaFrame(dark, w, h, w, 0)
        assertTrue(darkRes.isLowLight)

        val brightPage = ByteArray(w * h) { 30 }
        // Draw bright crisp white page inside frame
        for (y in 30 until 190) {
            for (x in 25 until 135) {
                brightPage[y * w + x] = 220.toByte()
            }
        }
        val pageRes = DocumentEdgeDetector.analyzeLumaFrame(brightPage, w, h, w, 0)
        assertTrue(pageRes.quad != null)
        assertTrue(pageRes.confidence > 0.3f)
    }
}

package com.chartis.core.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageRangeParserTest {

    @Test
    fun parseRanges_parsesValidMixedRanges() {
        val res = PageRangeParser.parseRanges("1-3, 5, 7-8", totalPages = 10).getOrThrow()
        assertEquals(listOf(0..2, 4..4, 6..7), res)
    }

    @Test
    fun parseRanges_rejectsOutOfBounds() {
        val res = PageRangeParser.parseRanges("1-15", totalPages = 10)
        assertTrue(res.isFailure)
    }

    @Test
    fun splitByInterval_chunksAllPages() {
        val res = PageRangeParser.splitByInterval(totalPages = 7, everyNPages = 3)
        assertEquals(listOf(0..2, 3..5, 6..6), res)
    }
}

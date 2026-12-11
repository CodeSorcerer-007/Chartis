package com.chartis.core.pdf

/**
 * Parses 1-based user page range specs (e.g. "1-3, 5, 8-10") into 0-based IntRanges.
 */
object PageRangeParser {
    fun parseRanges(spec: String, totalPages: Int): Result<List<IntRange>> = runCatching {
        require(totalPages > 0) { "PDF has no pages." }
        val trimmed = spec.trim()
        require(trimmed.isNotEmpty()) { "Enter page ranges such as 1-3, 4, 5-8." }
        val parts = trimmed.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val ranges = mutableListOf<IntRange>()
        for (part in parts) {
            if ('-' in part) {
                val bounds = part.split('-').map { it.trim() }
                require(bounds.size == 2) { "Invalid range '$part'." }
                val start = bounds[0].toIntOrNull() ?: error("Invalid page number '${bounds[0]}'.")
                val end = bounds[1].toIntOrNull() ?: error("Invalid page number '${bounds[1]}'.")
                require(start in 1..totalPages && end in 1..totalPages && start <= end) {
                    "Page range '$part' is outside 1..$totalPages."
                }
                ranges += (start - 1)..(end - 1)
            } else {
                val page = part.toIntOrNull() ?: error("Invalid page number '$part'.")
                require(page in 1..totalPages) { "Page $page is outside 1..$totalPages." }
                ranges += (page - 1)..(page - 1)
            }
        }
        ranges
    }

    fun splitByInterval(totalPages: Int, everyNPages: Int): List<IntRange> {
        val step = everyNPages.coerceAtLeast(1)
        val result = mutableListOf<IntRange>()
        var start = 0
        while (start < totalPages) {
            val end = (start + step - 1).coerceAtMost(totalPages - 1)
            result += start..end
            start += step
        }
        return result
    }
}

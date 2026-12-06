package com.copas.mybca

/** One visible piece of text, reduced to what ordering needs. */
data class TextRow(val text: String, val top: Int, val left: Int)

/**
 * Turns a page of accessibility nodes into ordered lines, and glues pages together
 * after a scroll without repeating the rows visible in both.
 *
 * Kept free of Android types so it can be unit-tested.
 */
object StatementStitcher {

    /** Two nodes whose tops differ by at most this many pixels sit on the same visual row. */
    const val ROW_TOLERANCE_PX = 12

    /** Sort top-to-bottom, then left-to-right, joining cells of one row with a space. */
    fun order(rows: List<TextRow>, tolerancePx: Int = ROW_TOLERANCE_PX): List<String> {
        val sorted = rows.sortedWith(compareBy({ it.top }, { it.left }))
        val lines = mutableListOf<String>()
        var bucket = mutableListOf<TextRow>()
        var bucketTop = 0

        fun flush() {
            if (bucket.isNotEmpty()) {
                lines += bucket.sortedBy { it.left }.joinToString(" ") { it.text }
                bucket = mutableListOf()
            }
        }

        for (row in sorted) {
            if (bucket.isNotEmpty() && row.top - bucketTop > tolerancePx) flush()
            if (bucket.isEmpty()) bucketTop = row.top
            bucket += row
        }
        flush()
        return lines
    }

    /**
     * Append [page] to [acc], dropping the head of [page] that repeats the tail of [acc]
     * (the rows still visible after scrolling). Only the seam is matched, so genuinely
     * repeated transactions elsewhere in the statement survive.
     */
    fun append(acc: List<String>, page: List<String>): List<String> {
        if (acc.isEmpty()) return page
        val max = minOf(acc.size, page.size)
        for (overlap in max downTo 1) {
            if (acc.subList(acc.size - overlap, acc.size) == page.subList(0, overlap)) {
                return acc + page.drop(overlap)
            }
        }
        return acc + page
    }
}

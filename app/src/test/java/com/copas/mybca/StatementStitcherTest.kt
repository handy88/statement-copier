package com.copas.mybca

import org.junit.Assert.assertEquals
import org.junit.Test

class StatementStitcherTest {

    private fun row(text: String, top: Int, left: Int = 0) = TextRow(text, top, left)

    @Test
    fun `orders top to bottom`() {
        val rows = listOf(row("C", 300), row("A", 100), row("B", 200))
        assertEquals(listOf("A", "B", "C"), StatementStitcher.order(rows))
    }

    @Test
    fun `joins cells on the same visual row left to right`() {
        val rows = listOf(
            row("50.000", 110, left = 600),
            row("01/02 TRANSFER", 100, left = 40),
            row("100.000", 210, left = 600),
            row("02/02 CASH", 200, left = 40)
        )
        assertEquals(
            listOf("01/02 TRANSFER 50.000", "02/02 CASH 100.000"),
            StatementStitcher.order(rows)
        )
    }

    @Test
    fun `wrapped line beyond tolerance becomes its own line`() {
        val rows = listOf(row("DESC", 100), row("continued", 140))
        assertEquals(listOf("DESC", "continued"), StatementStitcher.order(rows))
    }

    @Test
    fun `append drops the rows visible in both pages`() {
        val first = listOf("A", "B", "C")
        val second = listOf("B", "C", "D")
        assertEquals(listOf("A", "B", "C", "D"), StatementStitcher.append(first, second))
    }

    @Test
    fun `append keeps a repeated row that is not at the seam`() {
        val first = listOf("100.000", "X", "100.000")
        val second = listOf("Y", "100.000")
        assertEquals(
            listOf("100.000", "X", "100.000", "Y", "100.000"),
            StatementStitcher.append(first, second)
        )
    }

    @Test
    fun `append without overlap concatenates`() {
        assertEquals(listOf("A", "B"), StatementStitcher.append(listOf("A"), listOf("B")))
    }

    @Test
    fun `append into empty accumulator returns the page`() {
        assertEquals(listOf("A", "B"), StatementStitcher.append(emptyList(), listOf("A", "B")))
    }

    @Test
    fun `identical pages collapse`() {
        assertEquals(listOf("A", "B"), StatementStitcher.append(listOf("A", "B"), listOf("A", "B")))
    }
}

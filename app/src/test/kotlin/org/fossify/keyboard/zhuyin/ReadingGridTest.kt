package org.fossify.keyboard.zhuyin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ported from McBopomofo's Source/Engine/gramambular2/reading_grid_test.cpp. */
class ReadingGridTest {
    private fun ReadingGrid.readingAt(loc: Int, length: Int) = nodeAt(loc, length)?.reading

    private fun abcGrid() = ReadingGrid(MockLanguageModel()).apply {
        separator = ";"
        insertReading("a")
        insertReading("b")
        insertReading("c")
    }

    @Test
    fun basicOperations() {
        val grid = ReadingGrid(MockLanguageModel())
        assertEquals(ReadingGrid.DEFAULT_SEPARATOR, grid.separator)
        assertEquals(0, grid.cursor)
        assertEquals(0, grid.length)

        grid.insertReading("a")
        assertEquals(1, grid.cursor)
        assertEquals(1, grid.length)
        assertEquals(1, grid.spanCount)
        assertEquals(1, grid.spanMaxLength(0))
        assertEquals("a", grid.readingAt(0, 1))

        grid.deleteReadingBeforeCursor()
        assertEquals(0, grid.cursor)
        assertEquals(0, grid.length)
        assertEquals(0, grid.spanCount)
    }

    @Test
    fun invalidOperations() {
        val grid = ReadingGrid(SimpleLanguageModel(SimpleLanguageModel.SAMPLE_DATA))
        grid.separator = ";"
        assertTrue(!grid.insertReading("bogus"))
        assertTrue(!grid.insertReading(""))
        assertTrue(!grid.insertReading(";"))
        assertTrue(!grid.deleteReadingBeforeCursor())
        assertTrue(!grid.deleteReadingAfterCursor())
        assertEquals(0, grid.length)
    }

    @Test
    fun multipleSpans() {
        val grid = abcGrid()
        assertEquals(3, grid.cursor)
        assertEquals(3, grid.length)
        assertEquals(3, grid.spanCount)
        assertEquals(3, grid.spanMaxLength(0))
        assertEquals("a", grid.readingAt(0, 1))
        assertEquals("a;b", grid.readingAt(0, 2))
        assertEquals("a;b;c", grid.readingAt(0, 3))
        assertEquals(2, grid.spanMaxLength(1))
        assertEquals("b", grid.readingAt(1, 1))
        assertEquals("b;c", grid.readingAt(1, 2))
        assertEquals(1, grid.spanMaxLength(2))
        assertEquals("c", grid.readingAt(2, 1))
    }

    @Test
    fun spanDeletionSimple() {
        val grid = abcGrid()
        grid.deleteReadingBeforeCursor()
        assertEquals(2, grid.cursor)
        assertEquals(2, grid.length)
        assertEquals(2, grid.spanCount)
        assertEquals(2, grid.spanMaxLength(0))
        assertEquals("a", grid.readingAt(0, 1))
        assertEquals("a;b", grid.readingAt(0, 2))
        assertEquals(1, grid.spanMaxLength(1))
        assertEquals("b", grid.readingAt(1, 1))
    }

    @Test
    fun spanDeletionFromMiddle() {
        val grid = abcGrid()
        grid.cursor = 2
        grid.deleteReadingBeforeCursor()
        assertMiddleDeleted(grid)
    }

    @Test
    fun spanDeletionFromMiddleUsingDeleteAfterCursor() {
        val grid = abcGrid()
        grid.cursor = 1
        grid.deleteReadingAfterCursor()
        assertMiddleDeleted(grid)
    }

    private fun assertMiddleDeleted(grid: ReadingGrid) {
        assertEquals(1, grid.cursor)
        assertEquals(2, grid.length)
        assertEquals(2, grid.spanCount)
        assertEquals(2, grid.spanMaxLength(0))
        assertEquals("a", grid.readingAt(0, 1))
        assertEquals("a;c", grid.readingAt(0, 2))
        assertEquals(1, grid.spanMaxLength(1))
        assertEquals("c", grid.readingAt(1, 1))
    }

    @Test
    fun spanInsertion() {
        val grid = abcGrid()
        grid.cursor = 1
        grid.insertReading("X")

        assertEquals(2, grid.cursor)
        assertEquals(4, grid.length)
        assertEquals(4, grid.spanCount)
        assertEquals(4, grid.spanMaxLength(0))
        assertEquals("a", grid.readingAt(0, 1))
        assertEquals("a;X", grid.readingAt(0, 2))
        assertEquals("a;X;b", grid.readingAt(0, 3))
        assertEquals("a;X;b;c", grid.readingAt(0, 4))
        assertEquals(3, grid.spanMaxLength(1))
        assertEquals("X", grid.readingAt(1, 1))
        assertEquals("X;b", grid.readingAt(1, 2))
        assertEquals("X;b;c", grid.readingAt(1, 3))
        assertEquals(2, grid.spanMaxLength(2))
        assertEquals("b", grid.readingAt(2, 1))
        assertEquals("b;c", grid.readingAt(2, 2))
        assertEquals(1, grid.spanMaxLength(3))
        assertEquals("c", grid.readingAt(3, 1))
    }

    @Test
    fun longGridKeepsSpansWithinMaximumLength() {
        val grid = ReadingGrid(MockLanguageModel())
        grid.separator = ""
        "abcdefghijklmn".forEach { grid.insertReading(it.toString()) }
        for (loc in 0 until grid.spanCount) {
            assertEquals(minOf(ReadingGrid.MAX_SPAN_LENGTH, grid.length - loc), grid.spanMaxLength(loc))
        }

        grid.cursor = 7
        grid.deleteReadingBeforeCursor()
        assertEquals("abcdefhi", grid.readingAt(0, 8))
        assertEquals("fhijklmn", grid.readingAt(5, 8))
    }

    @Test
    fun isCrossed() {
        val grid = ReadingGrid(SimpleLanguageModel(SimpleLanguageModel.SAMPLE_DATA))
        grid.separator = ""
        listOf("ㄍㄠ", "ㄎㄜ", "ㄐㄧˋ", "ㄍㄨㄥ", "ㄙ").forEach { grid.insertReading(it) }
        assertTrue(grid.isCrossed(1)) // 高科技
        assertTrue(grid.isCrossed(2))
        assertTrue(grid.isCrossed(3)) // 濟公
        assertTrue(grid.isCrossed(4)) // 公司
        assertTrue(!grid.isCrossed(0))
        assertTrue(!grid.isCrossed(5))

        grid.clear()
        listOf("ㄋㄧㄢˊ", "ㄓㄨㄥ", "ㄐㄧㄤˇ", "ㄐㄧㄣ").forEach { grid.insertReading(it) }
        assertTrue(grid.isCrossed(1)) // 年中
        assertTrue(!grid.isCrossed(2)) // between 年中 and 獎金
    }

    @Test
    fun inputTest() {
        val grid = ReadingGrid(SimpleLanguageModel(SimpleLanguageModel.SAMPLE_DATA))
        grid.separator = ""
        grid.insertReading("ㄍㄠ")
        grid.insertReading("ㄐㄧˋ")
        grid.cursor = 1
        grid.insertReading("ㄎㄜ")
        grid.cursor = 0
        grid.deleteReadingAfterCursor()
        grid.insertReading("ㄍㄠ")
        grid.cursor = grid.length
        listOf("ㄍㄨㄥ", "ㄙ", "ㄉㄜ˙", "ㄋㄧㄢˊ", "ㄓㄨㄥ", "ㄐㄧㄤˇ", "ㄐㄧㄣ").forEach { grid.insertReading(it) }
        assertEquals(listOf("高科技", "公司", "的", "年中", "獎金"), grid.walk().values)

        assertEquals(10, grid.length)
        grid.cursor = 7 // Before 年中
        val candidates = grid.candidatesAt(grid.cursor).map { it.value }
        assertTrue(candidates.containsAll(listOf("年中", "年終", "中", "鍾")))

        assertTrue(grid.overrideCandidate(7, "年終"))
        assertEquals(listOf("高科技", "公司", "的", "年終", "獎金"), grid.walk().values)
    }

    @Test
    fun overrideResetOverlappingNodes() {
        val grid = ReadingGrid(SimpleLanguageModel(SimpleLanguageModel.SAMPLE_DATA))
        grid.separator = ""
        listOf("ㄍㄠ", "ㄎㄜ", "ㄐㄧˋ").forEach { grid.insertReading(it) }
        grid.cursor = 0

        assertTrue(grid.overrideCandidate(grid.cursor, "膏"))
        assertEquals(listOf("膏", "科技"), grid.walk().values)
        assertTrue(grid.overrideCandidate(1, "高科技"))
        assertEquals(listOf("高科技"), grid.walk().values)
        assertTrue(grid.overrideCandidate(0, "膏"))
        assertEquals(listOf("膏", "科技"), grid.walk().values)
        assertTrue(grid.overrideCandidate(1, "柯"))
        assertEquals(listOf("膏", "柯", "際"), grid.walk().values)
        assertTrue(grid.overrideCandidate(2, "暨"))
        assertEquals(listOf("膏", "柯", "暨"), grid.walk().values)
        assertTrue(grid.overrideCandidate(3, "高科技"))
        assertEquals(listOf("高科技"), grid.walk().values)
    }

    @Test
    fun overrideResetTest() {
        val data = SimpleLanguageModel.SAMPLE_DATA + "\nㄓㄨㄥㄐㄧㄤˇ 終講 -11.0\nㄐㄧㄤˇㄐㄧㄣ 槳襟 -11.0\n"
        val grid = ReadingGrid(SimpleLanguageModel(data))
        grid.separator = ""
        listOf("ㄋㄧㄢˊ", "ㄓㄨㄥ", "ㄐㄧㄤˇ", "ㄐㄧㄣ").forEach { grid.insertReading(it) }
        assertEquals(listOf("年中", "獎金"), grid.walk().values)

        assertTrue(grid.overrideCandidate(1, "終講"))
        assertEquals(listOf("年", "終講", "金"), grid.walk().values)
        assertTrue(grid.overrideCandidate(2, "槳襟"))
        assertEquals(listOf("年中", "槳襟"), grid.walk().values)
        assertTrue(grid.overrideCandidate(0, "年終"))
        assertEquals(listOf("年終", "槳襟"), grid.walk().values)
    }

    @Test
    fun findNodeAt() {
        val grid = ReadingGrid(SimpleLanguageModel(SimpleLanguageModel.SAMPLE_DATA))
        grid.separator = ""
        listOf("ㄍㄠ", "ㄎㄜ", "ㄐㄧˋ", "ㄍㄨㄥ", "ㄙ").forEach { grid.insertReading(it) }
        val result = grid.walk()
        assertEquals(listOf("高科技", "公司"), result.values)
        assertEquals(0 to 3, result.findNodeAt(0))
        assertEquals(0 to 3, result.findNodeAt(2))
        assertEquals(1 to 5, result.findNodeAt(3))
        assertEquals(1 to 5, result.findNodeAt(5))
    }
}

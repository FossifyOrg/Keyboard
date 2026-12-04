package org.fossify.keyboard.zhuyin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AssociatedPhrasesTest {
    private val small = AssociatedPhrases(
        """
        今 天 年 日
        今天 晚上 天
        天 氣 空
        """.trimIndent().toByteArray()
    )

    @Test
    fun predictsFromTheLastCharacters() {
        assertEquals(listOf("天", "年", "日"), small.predict("今"))
        assertEquals(listOf("氣", "空"), small.predict("明天"))
        assertEquals(listOf("天", "年"), small.predict("今", limit = 2))
    }

    @Test
    fun prefersLongerKeysAndDropsDuplicates() {
        assertEquals(listOf("晚上", "天", "氣", "空"), small.predict("今天"))
    }

    @Test
    fun unknownTextHasNoPredictions() {
        assertTrue(small.predict("").isEmpty())
        assertTrue(small.predict("abc").isEmpty())
        assertTrue(AssociatedPhrases(ByteArray(0)).predict("今").isEmpty())
    }

    @Test
    fun realAssociatedPhrasesAreSortedAndSearchable() {
        assertTrue(realAssociatedPhrases.predict("你").contains("們"))
        assertTrue(realAssociatedPhrases.predict("台灣").contains("人"))
        assertTrue(realAssociatedPhrases.predict("我們").size <= AssociatedPhrases.MAX_PREDICTIONS)
    }
}

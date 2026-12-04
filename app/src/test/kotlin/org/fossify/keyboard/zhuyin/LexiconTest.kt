package org.fossify.keyboard.zhuyin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LexiconTest {
    private val small = Lexicon(
        """
        ㄅㄚ 八 -3.5 巴 -4.0
        ㄅㄚ-ㄅㄚ 爸爸 -4.2
        ㄅㄚˇ 把 -2.9
        ㄇㄚ 媽 -3.8
        """.trimIndent().toByteArray()
    )

    @Test
    fun findsExactReadingsOnly() {
        assertEquals(listOf(Unigram("八", -3.5), Unigram("巴", -4.0)), small.getUnigrams("ㄅㄚ"))
        assertEquals(listOf(Unigram("爸爸", -4.2)), small.getUnigrams("ㄅㄚ-ㄅㄚ"))
        assertEquals(listOf(Unigram("把", -2.9)), small.getUnigrams("ㄅㄚˇ"))
        assertEquals(listOf(Unigram("媽", -3.8)), small.getUnigrams("ㄇㄚ"))
        assertTrue(small.getUnigrams("ㄅ").isEmpty())
        assertFalse(small.hasUnigrams("ㄅㄚ-"))
        assertFalse(small.hasUnigrams("ㄈㄚ"))
    }

    @Test
    fun findsReadingPrefixes() {
        assertTrue(small.hasReadingsStartingWith("ㄅㄚ-"))
        assertTrue(small.hasReadingsStartingWith("ㄇ"))
        assertFalse(small.hasReadingsStartingWith("ㄅㄚˇ-"))
        assertFalse(small.hasReadingsStartingWith("ㄇㄚ-"))
        assertFalse(small.hasReadingsStartingWith("ㄈ"))
        assertTrue(realLexicon.hasReadingsStartingWith("ㄍㄠ-ㄎㄜ-"))
    }

    @Test
    fun emptyLexicon() {
        assertFalse(Lexicon(ByteArray(0)).hasUnigrams("ㄅㄚ"))
    }

    @Test
    fun realLexiconIsSortedAndSearchable() {
        assertEquals("你好", realLexicon.getUnigrams("ㄋㄧˇ-ㄏㄠˇ").first().value)
        assertEquals("是", realLexicon.getUnigrams("ㄕˋ").first().value)
        assertEquals("的", realLexicon.getUnigrams("ㄉㄜ˙").first().value)
        assertFalse(realLexicon.hasUnigrams("ㄅㄧㄤ"))
    }
}

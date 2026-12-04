package org.fossify.keyboard.zhuyin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZhuyinEngineTest {
    private val engine = ZhuyinEngine(realLexicon)

    /** Types symbols; a space stands for the first tone. */
    private fun type(keys: String) {
        keys.forEach { if (it == ' ') engine.onSpace() else engine.onKey(it) }
    }

    @Test
    fun convertsPhrases() {
        type("ㄋㄧˇㄏㄠˇ")
        assertEquals("你好", engine.composingText)
        assertEquals("你好", engine.commit())
        assertFalse(engine.isComposing)
    }

    @Test
    fun convertsSentence() {
        type("ㄓㄨˋㄧㄣ ㄕㄨ ㄖㄨˋㄈㄚˇ")
        assertEquals("注音輸入法", engine.composingText)
    }

    @Test
    fun showsSyllableBeingTyped() {
        type("ㄋㄧˇㄏㄠ")
        assertEquals("你ㄏㄠ", engine.composingText)
        assertTrue(engine.candidates().isEmpty())
    }

    @Test
    fun spaceAddsFirstToneOnlyWhileTyping() {
        assertFalse(engine.onSpace())
        type("ㄇㄚ")
        assertTrue(engine.onSpace())
        assertEquals(realLexicon.getUnigrams("ㄇㄚ").first().value, engine.composingText)
        assertFalse(engine.onSpace())
    }

    @Test
    fun invalidSyllableDropsTone() {
        type("ㄅㄧㄤˋ")
        assertEquals("ㄅㄧㄤ", engine.composingText)
        type("ˇ")
        assertEquals("ㄅㄧㄤ", engine.composingText)
    }

    @Test
    fun nonBopomofoKeysAreNotHandled() {
        assertFalse(engine.onKey('a'))
        assertFalse(engine.isComposing)
    }

    @Test
    fun backspaceRemovesSymbolsThenReadings() {
        type("ㄋㄧˇㄏㄠˇ")
        assertTrue(engine.onBackspace())
        assertEquals("你", engine.composingText)
        type("ㄏ")
        assertTrue(engine.onBackspace())
        assertEquals("你", engine.composingText)
        assertTrue(engine.onBackspace())
        assertFalse(engine.isComposing)
        assertFalse(engine.onBackspace())
    }

    @Test
    fun selectingCandidateOverridesLastReading() {
        type("ㄕˋ")
        val candidates = engine.candidates()
        assertEquals("是", candidates.first())
        assertTrue(candidates.contains("事"))
        assertTrue(engine.selectCandidate("事"))
        assertEquals("事", engine.composingText)
        assertFalse(engine.selectCandidate("not a candidate"))
    }

    /** Types [keys] into an auto-committing engine and returns the committed text and the longest composition. */
    private fun typeWithAutoCommit(keys: String): Triple<String, ZhuyinEngine, Int> {
        val autoEngine = ZhuyinEngine(realLexicon, autoCommitPhrases = true)
        val committed = StringBuilder()
        var longest = 0
        keys.forEach {
            if (it == ' ') autoEngine.onSpace() else autoEngine.onKey(it)
            committed.append(autoEngine.takeOverflow())
            if (it == ' ' || it in BopomofoSyllable.TONES) {
                longest = maxOf(longest, autoEngine.composingText.length)
            }
        }
        return Triple(committed.toString(), autoEngine, longest)
    }

    @Test
    fun autoCommitGivesTheSameTextAsConvertingAtOnce() {
        listOf(
            "ㄐㄧㄣ ㄊㄧㄢ ㄊㄧㄢ ㄑㄧˋㄏㄣˇㄏㄠˇㄨㄛˇㄇㄣ˙ㄑㄩˋㄍㄨㄥ ㄩㄢˊㄙㄢˋㄅㄨˋ",
            "ㄍㄠ ㄎㄜ ㄐㄧˋㄍㄨㄥ ㄙ ㄉㄜ˙ㄋㄧㄢˊㄓㄨㄥ ㄐㄧㄤˇㄐㄧㄣ ",
            "ㄨㄛˇㄒㄧㄤˇㄧㄠˋㄧ ㄅㄟ ㄎㄚ ㄈㄟ ",
        ).forEach { keys ->
            engine.reset()
            type(keys)
            val expected = engine.commit()

            val (committed, autoEngine, longest) = typeWithAutoCommit(keys)
            assertTrue(committed.isNotEmpty())
            assertTrue("composition grew to $longest", longest <= 5)
            assertEquals(expected, committed + autoEngine.commit())
        }
    }

    @Test
    fun autoCommitWaitsForLongerPhrases() {
        val (committed, autoEngine, _) = typeWithAutoCommit("ㄍㄠ ㄎㄜ ")
        assertEquals("", committed)
        "ㄐㄧˋ".forEach { autoEngine.onKey(it) }
        assertEquals("", autoEngine.takeOverflow())
        assertEquals("高科技", autoEngine.composingText)
    }

    @Test
    fun autoCommitDoesNotSplitAPhrase() {
        val (committed, autoEngine, _) = typeWithAutoCommit("ㄋㄧˇㄏㄠˇ")
        assertEquals("", committed)
        assertEquals("你好", autoEngine.composingText)
    }

    @Test
    fun longCompositionOverflowsFromTheFront() {
        repeat(ZhuyinEngine.MAX_READINGS + 3) { type("ㄇㄚ ") }
        val overflow = engine.takeOverflow()
        assertTrue(overflow.isNotEmpty())
        assertEquals("", engine.takeOverflow())
        assertEquals(ZhuyinEngine.MAX_READINGS + 3, (overflow + engine.composingText).length)
    }
}

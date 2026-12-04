package org.fossify.keyboard.zhuyin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BopomofoSyllableTest {
    private fun syllable(symbols: String) = BopomofoSyllable().apply { symbols.forEach { add(it) } }

    @Test
    fun composesInReadingOrder() {
        // Typed out of order on purpose: the slots decide the order.
        assertEquals("ㄋㄧˇ", syllable("ㄧㄋˇ").reading)
        assertEquals("ㄓㄨㄤˋ", syllable("ㄤㄨㄓˋ").reading)
        assertEquals("ㄉㄜ˙", syllable("ㄉㄜ˙").reading)
    }

    @Test
    fun sameSlotReplacesSymbol() {
        assertEquals("ㄇㄚ", syllable("ㄅㄚㄇ").reading)
        assertEquals("ㄏㄠˇ", syllable("ㄏㄠˊˇ").reading)
    }

    @Test
    fun rejectsOtherCharacters() {
        val syllable = BopomofoSyllable()
        assertFalse(syllable.add('a'))
        assertFalse(syllable.add('，'))
        assertTrue(syllable.isEmpty)
    }

    @Test
    fun backspaceRemovesLastComponentInReadingOrder() {
        val syllable = syllable("ㄒㄧㄠˇ")
        syllable.backspace()
        assertEquals("ㄒㄧㄠ", syllable.reading)
        syllable.backspace()
        assertEquals("ㄒㄧ", syllable.reading)
        syllable.backspace()
        assertEquals("ㄒ", syllable.reading)
        syllable.backspace()
        assertTrue(syllable.isEmpty)
    }

    @Test
    fun allLayoutSymbolsAreRecognized() {
        val layout = "ㄅㄉˇˋㄓˊ˙ㄚㄞㄢㄦㄆㄊㄍㄐㄔㄗㄧㄛㄟㄣㄇㄋㄎㄑㄕㄘㄨㄜㄠㄤㄈㄌㄏㄒㄖㄙㄩㄝㄡㄥ"
        assertEquals(41, layout.length)
        layout.forEach { assertTrue("$it", BopomofoSyllable.isBopomofo(it)) }
    }
}

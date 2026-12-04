package org.fossify.keyboard.zhuyin

/**
 * A Bopomofo syllable being typed on the standard (Dachen) layout.
 *
 * A syllable has four slots: initial, medial, final and tone. Typing a symbol
 * that belongs to an occupied slot replaces the symbol in that slot, the same
 * way McBopomofo's standard layout behaves.
 */
class BopomofoSyllable {
    private var initial: Char? = null
    private var medial: Char? = null
    private var final: Char? = null
    private var tone: Char? = null

    val isEmpty: Boolean
        get() = initial == null && medial == null && final == null && tone == null

    val hasTone: Boolean
        get() = tone != null

    /** The reading as used by the lexicon, e.g. "ㄋㄧˇ". The first tone has no marker. */
    val reading: String
        get() = buildString {
            initial?.let(::append)
            medial?.let(::append)
            final?.let(::append)
            tone?.let(::append)
        }

    fun add(symbol: Char): Boolean {
        when {
            symbol in INITIALS -> initial = symbol
            symbol in MEDIALS -> medial = symbol
            symbol in FINALS -> final = symbol
            symbol in TONES -> tone = symbol
            else -> return false
        }
        return true
    }

    /** Removes the last component in reading order. */
    fun backspace() {
        when {
            tone != null -> tone = null
            final != null -> final = null
            medial != null -> medial = null
            else -> initial = null
        }
    }

    fun removeTone() {
        tone = null
    }

    fun clear() {
        initial = null
        medial = null
        final = null
        tone = null
    }

    companion object {
        const val INITIALS = "ㄅㄆㄇㄈㄉㄊㄋㄌㄍㄎㄏㄐㄑㄒㄓㄔㄕㄖㄗㄘㄙ"
        const val MEDIALS = "ㄧㄨㄩ"
        const val FINALS = "ㄚㄛㄜㄝㄞㄟㄠㄡㄢㄣㄤㄥㄦ"
        const val TONES = "ˊˇˋ˙"

        fun isBopomofo(symbol: Char): Boolean {
            return symbol in INITIALS || symbol in MEDIALS || symbol in FINALS || symbol in TONES
        }
    }
}

package org.fossify.keyboard.zhuyin

/**
 * Converts typed Bopomofo into Chinese text.
 *
 * Symbols are collected into a [BopomofoSyllable]. A tone key (or [onSpace] for the first tone)
 * completes the syllable and adds its reading to a [ReadingGrid], which is then walked to find the
 * most likely phrases. The cursor always stays at the end of the composition.
 */
class ZhuyinEngine(private val languageModel: LanguageModel) {
    private val grid = ReadingGrid(languageModel)
    private val syllable = BopomofoSyllable()
    private var walkResult = grid.walk()
    private val overflow = StringBuilder()

    val isComposing: Boolean
        get() = !syllable.isEmpty || grid.length > 0

    /** The text to show as composing: the converted phrases followed by the syllable being typed. */
    val composingText: String
        get() = walkResult.values.joinToString("") + syllable.reading

    /**
     * Handles a Bopomofo symbol. Returns false if [symbol] is not one, so the caller can handle it.
     * When the syllable is complete but no phrase has that reading, the tone is dropped so that the
     * user can fix the syllable.
     */
    fun onKey(symbol: Char): Boolean {
        if (!syllable.add(symbol)) {
            return false
        }

        if (syllable.hasTone) {
            completeSyllable()
        }
        return true
    }

    /**
     * Handles the space key. With a syllable being typed it adds the first tone and returns true.
     * Otherwise it returns false and the caller should commit the composition.
     */
    fun onSpace(): Boolean {
        if (syllable.isEmpty) {
            return false
        }

        completeSyllable()
        return true
    }

    /** Returns false when there is nothing left to delete, so the caller deletes committed text. */
    fun onBackspace(): Boolean {
        when {
            !syllable.isEmpty -> syllable.backspace()
            grid.length > 0 -> {
                grid.deleteReadingBeforeCursor()
                walkResult = grid.walk()
            }

            else -> return false
        }
        return true
    }

    /** Candidates for the last reading, longer phrases first. Empty while a syllable is being typed. */
    fun candidates(): List<String> {
        if (!syllable.isEmpty || grid.length == 0) {
            return emptyList()
        }
        return grid.candidatesAt(grid.cursor).map { it.value }.distinct()
    }

    fun selectCandidate(value: String): Boolean {
        val candidate = grid.candidatesAt(grid.cursor).firstOrNull { it.value == value } ?: return false
        if (!grid.overrideCandidate(grid.cursor, candidate)) {
            return false
        }

        walkResult = grid.walk()
        return true
    }

    /** Returns the composing text and clears the composition. */
    fun commit(): String {
        val text = composingText
        reset()
        return text
    }

    /**
     * Returns and clears text that was pushed out of the front of a long composition. The caller should
     * commit it after each key.
     */
    fun takeOverflow(): String {
        val text = overflow.toString()
        overflow.clear()
        return text
    }

    fun reset() {
        syllable.clear()
        grid.clear()
        walkResult = grid.walk()
        overflow.clear()
    }

    private fun completeSyllable() {
        val reading = syllable.reading
        if (languageModel.hasUnigrams(reading) && grid.insertReading(reading)) {
            syllable.clear()
            walkResult = grid.walk()
            trimOverflow()
        } else {
            syllable.removeTone()
        }
    }

    /** Commits the first phrase while the composition is longer than [MAX_READINGS]. */
    private fun trimOverflow() {
        while (grid.length > MAX_READINGS) {
            val first = walkResult.nodes.firstOrNull() ?: return
            overflow.append(first.value)
            val cursorAfter = grid.cursor - first.spanningLength
            grid.cursor = first.spanningLength
            repeat(first.spanningLength) { grid.deleteReadingBeforeCursor() }
            grid.cursor = cursorAfter
            walkResult = grid.walk()
        }
    }

    companion object {
        const val MAX_READINGS = 20
    }
}

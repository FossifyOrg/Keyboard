package org.fossify.keyboard.zhuyin

import java.io.InputStream

/**
 * Predicts what may follow committed text, kept in memory as the raw bytes of
 * `assets/zhuyin/associated.txt`.
 *
 * Each line is `<key> <ending> [<ending> ...]`: the endings of phrases that start with the key,
 * best first. Keys are the first one or two characters of a phrase. See
 * scripts/zhuyin/build_lexicon.py.
 */
class AssociatedPhrases(data: ByteArray) {
    private val lines = SortedLines(data)

    /**
     * Returns endings for the last characters of [text], those that continue its last two
     * characters first, without duplicates.
     */
    fun predict(text: String, limit: Int = MAX_PREDICTIONS): List<String> {
        val predictions = LinkedHashSet<String>()
        for (keyLength in MAX_KEY_LENGTH downTo 1) {
            if (text.length >= keyLength) {
                lines.fieldsFor(text.takeLast(keyLength))?.let { predictions.addAll(it) }
            }
        }
        return predictions.take(limit)
    }

    companion object {
        const val ASSET_PATH = "zhuyin/associated.txt"
        const val MAX_PREDICTIONS = 30
        private const val MAX_KEY_LENGTH = 2

        fun fromStream(stream: InputStream): AssociatedPhrases = stream.use { AssociatedPhrases(it.readBytes()) }
    }
}

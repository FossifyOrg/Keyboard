package org.fossify.keyboard.zhuyin

import java.io.InputStream

/** A unigram language model: maps a reading such as "ㄋㄧˇ-ㄏㄠˇ" to scored values. */
interface LanguageModel {
    fun getUnigrams(reading: String): List<Unigram>
    fun hasUnigrams(reading: String): Boolean

    /** Whether some longer reading starts with [readingPrefix], e.g. "ㄍㄠ-ㄎㄜ-" for "ㄍㄠ-ㄎㄜ-ㄐㄧˋ". */
    fun hasReadingsStartingWith(readingPrefix: String): Boolean = false
}

/** A value with a score, usually a log probability. */
data class Unigram(val value: String, val score: Double)

/**
 * The phrase lexicon, kept in memory as the raw bytes of `assets/zhuyin/lexicon.txt`.
 *
 * Each line is `<reading> <value> <score> [<value> <score> ...]` and lines are sorted by
 * the UTF-8 bytes of the reading, so lookups binary search over the line offsets and only
 * decode the line that matches. See scripts/zhuyin/build_lexicon.py.
 */
class Lexicon(private val data: ByteArray) : LanguageModel {
    private val lineStarts: IntArray = indexLines(data)

    override fun getUnigrams(reading: String): List<Unigram> {
        val line = findLine(reading)
        if (line < 0) {
            return emptyList()
        }

        val start = lineStarts[line]
        val end = lineEnd(start)
        val fields = String(data, start, end - start, Charsets.UTF_8).split(' ')
        val unigrams = ArrayList<Unigram>((fields.size - 1) / 2)
        var i = 1
        while (i + 1 < fields.size) {
            fields[i + 1].toDoubleOrNull()?.let { unigrams.add(Unigram(fields[i], it)) }
            i += 2
        }
        return unigrams
    }

    override fun hasUnigrams(reading: String): Boolean = findLine(reading) >= 0

    override fun hasReadingsStartingWith(readingPrefix: String): Boolean {
        val key = readingPrefix.toByteArray(Charsets.UTF_8)
        // Lines are sorted, so the first line not below the prefix is the only candidate.
        var low = 0
        var high = lineStarts.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (compareKey(lineStarts[mid], key) < 0) {
                low = mid + 1
            } else {
                high = mid
            }
        }
        return low < lineStarts.size && readingStartsWith(lineStarts[low], key)
    }

    private fun findLine(reading: String): Int {
        val key = reading.toByteArray(Charsets.UTF_8)
        var low = 0
        var high = lineStarts.size - 1
        while (low <= high) {
            val mid = (low + high) ushr 1
            val cmp = compareKey(lineStarts[mid], key)
            when {
                cmp < 0 -> low = mid + 1
                cmp > 0 -> high = mid - 1
                else -> return mid
            }
        }
        return -1
    }

    /** Compares the reading of the line starting at [start] with [key], byte by byte. */
    private fun compareKey(start: Int, key: ByteArray): Int {
        var i = 0
        while (true) {
            val pos = start + i
            val lineEnded = pos >= data.size || data[pos] == SPACE || data[pos] == NEWLINE
            val keyEnded = i >= key.size
            when {
                lineEnded && keyEnded -> return 0
                lineEnded -> return -1
                keyEnded -> return 1
            }

            val diff = (data[pos].toInt() and BYTE_MASK) - (key[i].toInt() and BYTE_MASK)
            if (diff != 0) {
                return diff
            }
            i++
        }
    }

    /** Readings never contain spaces or newlines, so a byte mismatch also covers the end of the reading. */
    private fun readingStartsWith(start: Int, prefix: ByteArray): Boolean {
        return prefix.indices.all { i -> start + i < data.size && data[start + i] == prefix[i] }
    }

    private fun lineEnd(start: Int): Int {
        var pos = start
        while (pos < data.size && data[pos] != NEWLINE) {
            pos++
        }
        return pos
    }

    companion object {
        const val ASSET_PATH = "zhuyin/lexicon.txt"

        private const val SPACE = ' '.code.toByte()
        private const val NEWLINE = '\n'.code.toByte()
        private const val BYTE_MASK = 0xFF

        fun fromStream(stream: InputStream): Lexicon = stream.use { Lexicon(it.readBytes()) }

        private fun indexLines(data: ByteArray): IntArray {
            var count = 0
            for (i in data.indices) {
                if (data[i] == NEWLINE && i + 1 < data.size) {
                    count++
                }
            }

            val starts = IntArray(if (data.isEmpty()) 0 else count + 1)
            var line = 1
            for (i in data.indices) {
                if (data[i] == NEWLINE && i + 1 < data.size) {
                    starts[line++] = i + 1
                }
            }
            return starts
        }
    }
}

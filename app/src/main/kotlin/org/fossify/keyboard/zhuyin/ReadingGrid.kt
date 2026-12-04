// Kotlin port of McBopomofo's Gramambular2 reading grid
// (Source/Engine/gramambular2/reading_grid.{h,cpp}).
//
// Copyright (c) 2022 and onwards Lukhnos Liu.
//
// Permission is hereby granted, free of charge, to any person
// obtaining a copy of this software and associated documentation
// files (the "Software"), to deal in the Software without
// restriction, including without limitation the rights to use,
// copy, modify, merge, publish, distribute, sublicense, and/or sell
// copies of the Software, and to permit persons to whom the
// Software is furnished to do so, subject to the following
// conditions:
//
// The above copyright notice and this permission notice shall be
// included in all copies or substantial portions of the Software.
//
// THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
// EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES
// OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
// NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT
// HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
// WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING
// FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR
// OTHER DEALINGS IN THE SOFTWARE.

package org.fossify.keyboard.zhuyin

/**
 * A lattice of readings. Each span holds the nodes (phrases) that start at that reading, and
 * [walk] finds the highest scoring path through the lattice with the Viterbi algorithm.
 */
@Suppress("TooManyFunctions") // Kept close to the structure of the original C++ class.
class ReadingGrid(languageModel: LanguageModel) {
    private val lm = ScoreRankedLanguageModel(languageModel)
    private val readingList = ArrayList<String>()
    private val spans = ArrayList<Span>()

    var cursor = 0
        set(value) {
            require(value in 0..readingList.size)
            field = value
        }

    var separator = DEFAULT_SEPARATOR

    val length: Int
        get() = readingList.size

    val readings: List<String>
        get() = readingList

    internal val spanCount: Int
        get() = spans.size

    internal fun spanMaxLength(loc: Int): Int = spans[loc].maxLength

    internal fun nodeAt(loc: Int, length: Int): Node? = spans[loc].nodeOf(length)

    /** Whether any node starts before [boundary] and ends after it. */
    fun isCrossed(boundary: Int): Boolean {
        val begin = maxOf(0, boundary - (MAX_SPAN_LENGTH - 1))
        for (i in begin until minOf(boundary, spans.size)) {
            for (len in boundary - i + 1..spans[i].maxLength) {
                if (spans[i].nodeOf(len) != null) {
                    return true
                }
            }
        }
        return false
    }

    fun clear() {
        cursor = 0
        readingList.clear()
        spans.clear()
    }

    fun insertReading(reading: String): Boolean {
        if (reading.isEmpty() || reading == separator) {
            return false
        }

        val unigrams = lm.getUnigrams(reading)
        if (unigrams.isEmpty()) {
            return false
        }

        readingList.add(cursor, reading)
        expandGridAt(cursor)
        insert(cursor, Node(reading, 1, unigrams))
        update(cursor, EditType.INSERTION)
        // Cursor must only move after update().
        cursor++
        return true
    }

    fun deleteReadingBeforeCursor(): Boolean {
        if (cursor == 0) {
            return false
        }

        readingList.removeAt(cursor - 1)
        // Cursor must decrement for grid-shrinking and update to work.
        cursor--
        shrinkGridAt(cursor)
        update(cursor, EditType.DELETION)
        return true
    }

    fun deleteReadingAfterCursor(): Boolean {
        if (cursor == readingList.size) {
            return false
        }

        readingList.removeAt(cursor)
        shrinkGridAt(cursor)
        update(cursor, EditType.DELETION)
        return true
    }

    /**
     * Finds the weightiest path in the grid. Scores are log probabilities, so the path with
     * the largest total score is the most likely one. Runs in O(|V| + |E|) since the grid is a DAG.
     */
    fun walk(): WalkResult {
        if (spans.isEmpty()) {
            return WalkResult(emptyList(), 0)
        }

        val readingLen = readingList.size
        val maxScores = DoubleArray(readingLen + 1) { Double.NEGATIVE_INFINITY }
        val fromIndexes = IntArray(readingLen + 1)
        val fromNodes = arrayOfNulls<Node>(readingLen + 1)
        maxScores[0] = 0.0

        for (i in 0 until readingLen) {
            val span = spans[i]
            for (spanLen in 1..span.maxLength) {
                val node = span.nodeOf(spanLen) ?: continue
                val score = maxScores[i] + node.score
                val target = i + spanLen
                if (score > maxScores[target]) {
                    maxScores[target] = score
                    fromNodes[target] = node
                    fromIndexes[target] = i
                }
            }
        }

        val nodes = ArrayList<Node>()
        var totalReadingLen = 0
        var curr = readingLen
        while (curr > 0) {
            val node = checkNotNull(fromNodes[curr])
            totalReadingLen += node.spanningLength
            nodes.add(node)
            curr = fromIndexes[curr]
        }
        nodes.reverse()
        check(totalReadingLen == readingLen)
        return WalkResult(nodes, totalReadingLen)
    }

    /** All candidates overlapping [loc], longer phrases first. */
    fun candidatesAt(loc: Int): List<Candidate> {
        if (readingList.isEmpty() || loc > readingList.size) {
            return emptyList()
        }

        val nodes = overlappingNodesAt(if (loc == readingList.size) loc - 1 else loc)
            .sortedByDescending { it.node.spanningLength }
        return nodes.flatMap { nodeInSpan ->
            nodeInSpan.node.unigrams.map { Candidate(nodeInSpan.node.reading, it.value) }
        }
    }

    fun overrideCandidate(
        loc: Int,
        candidate: Candidate,
        overrideType: OverrideType = OverrideType.WITH_HIGH_SCORE,
    ): Boolean = overrideCandidate(loc, candidate.reading, candidate.value, overrideType)

    fun overrideCandidate(
        loc: Int,
        value: String,
        overrideType: OverrideType = OverrideType.WITH_HIGH_SCORE,
    ): Boolean = overrideCandidate(loc, null, value, overrideType)

    private fun overrideCandidate(loc: Int, reading: String?, value: String, overrideType: OverrideType): Boolean {
        if (loc > readingList.size || readingList.isEmpty()) {
            return false
        }

        val overridden = overlappingNodesAt(if (loc == readingList.size) loc - 1 else loc).firstOrNull {
            (reading == null || it.node.reading == reading) && it.node.selectOverrideUnigram(value, overrideType)
        } ?: return false

        // Reset all other nodes that share a location with the overridden node. For example, if the
        // walked nodes were "A BC" and the user picks "DEF" starting at A, then BC is reset but A is not.
        val end = minOf(overridden.spanIndex + overridden.node.spanningLength, spans.size)
        for (i in overridden.spanIndex until end) {
            overlappingNodesAt(i).forEach {
                if (it.node !== overridden.node) {
                    it.node.reset()
                }
            }
        }
        return true
    }

    private fun expandGridAt(loc: Int) {
        spans.add(loc, Span())
        if (loc != 0 && loc != spans.size - 1) {
            removeAffectedNodes(loc)
        }
    }

    private fun shrinkGridAt(loc: Int) {
        if (loc == spans.size) {
            return
        }

        spans.removeAt(loc)
        removeAffectedNodes(loc)
    }

    /** Removes nodes in earlier spans that were broken by inserting or deleting the span at [loc]. */
    private fun removeAffectedNodes(loc: Int) {
        if (spans.isEmpty() || loc == 0) {
            return
        }

        val affectedLength = MAX_SPAN_LENGTH - 1
        val begin = if (loc <= affectedLength) 0 else loc - affectedLength
        for (i in begin..loc - 1) {
            spans[i].removeNodesOfOrLongerThan(loc - i + 1)
        }
    }

    private fun insert(loc: Int, node: Node) {
        spans[loc].add(node)
    }

    private fun combineReading(from: Int, to: Int): String {
        return readingList.subList(from, to).joinToString(separator)
    }

    private fun hasNodeAt(loc: Int, readingLen: Int, reading: String): Boolean {
        if (loc >= spans.size) {
            return false
        }
        return spans[loc].nodeOf(readingLen)?.reading == reading
    }

    /**
     * Looks up the spans affected by an edit at [loc]. Spans that do not cross the edit keep their
     * previous lookup results.
     */
    private fun update(loc: Int, editType: EditType) {
        val affectedLength = MAX_SPAN_LENGTH - 1
        val begin = if (loc <= affectedLength) 0 else loc - affectedLength
        val end = minOf(if (editType == EditType.INSERTION) loc + 1 else loc, readingList.size)
        for (pos in begin until end) {
            val minimumLength = loc - pos + 1
            val maximumLength = minOf(MAX_SPAN_LENGTH, readingList.size - pos)
            for (len in minimumLength..maximumLength) {
                val combinedReading = combineReading(pos, pos + len)
                if (hasNodeAt(pos, len, combinedReading)) {
                    continue
                }

                val unigrams = lm.getUnigrams(combinedReading)
                if (unigrams.isNotEmpty()) {
                    insert(pos, Node(combinedReading, len, unigrams))
                }
            }
        }
    }

    private fun overlappingNodesAt(loc: Int): List<NodeInSpan> {
        val results = ArrayList<NodeInSpan>()
        if (spans.isEmpty() || loc >= spans.size) {
            return results
        }

        // First, all nodes that start at the location.
        for (len in 1..spans[loc].maxLength) {
            spans[loc].nodeOf(len)?.let { results.add(NodeInSpan(it, loc)) }
        }

        // Then, the nodes from earlier spans that cross the location.
        val begin = loc - minOf(loc, MAX_SPAN_LENGTH - 1)
        for (i in begin until loc) {
            for (len in loc - i + 1..spans[i].maxLength) {
                spans[i].nodeOf(len)?.let { results.add(NodeInSpan(it, i)) }
            }
        }
        return results
    }

    enum class OverrideType {
        NONE,
        WITH_HIGH_SCORE,
        WITH_SCORE_FROM_TOP_UNIGRAM,
    }

    /** A phrase spanning [spanningLength] readings, with its candidate values ranked by score. */
    class Node(val reading: String, val spanningLength: Int, val unigrams: List<Unigram>) {
        private var unigramIndex = 0
        var overrideType = OverrideType.NONE
            private set

        val currentUnigram: Unigram?
            get() = unigrams.getOrNull(unigramIndex)

        val value: String
            get() = currentUnigram?.value.orEmpty()

        val score: Double
            get() = when {
                unigrams.isEmpty() -> 0.0
                overrideType == OverrideType.WITH_HIGH_SCORE -> OVERRIDING_SCORE
                overrideType == OverrideType.WITH_SCORE_FROM_TOP_UNIGRAM -> unigrams[0].score
                else -> unigrams[unigramIndex].score
            }

        val isOverridden: Boolean
            get() = overrideType != OverrideType.NONE

        fun reset() {
            unigramIndex = 0
            overrideType = OverrideType.NONE
        }

        fun selectOverrideUnigram(value: String, type: OverrideType): Boolean {
            require(type != OverrideType.NONE)
            val index = unigrams.indexOfFirst { it.value == value }
            if (index < 0) {
                return false
            }

            unigramIndex = index
            overrideType = type
            return true
        }

        companion object {
            const val OVERRIDING_SCORE = 42.0
        }
    }

    class WalkResult(val nodes: List<Node>, val totalReadings: Int) {
        val values: List<String>
            get() = nodes.map { it.value }

        val readings: List<String>
            get() = nodes.map { it.reading }

        /** Returns the index of the node at [cursor] and the cursor position right past it. */
        fun findNodeAt(cursor: Int): Pair<Int, Int>? {
            if (nodes.isEmpty() || cursor > totalReadings) {
                return null
            }

            if (cursor == 0) {
                return 0 to nodes[0].spanningLength
            }

            // Covers both the "cursor is right at end" and "cursor is one reading before the end" cases.
            if (cursor >= totalReadings - 1) {
                return nodes.lastIndex to totalReadings
            }

            var accumulated = 0
            nodes.forEachIndexed { index, node ->
                accumulated += node.spanningLength
                if (accumulated > cursor) {
                    return index to accumulated
                }
            }
            return null
        }
    }

    data class Candidate(val reading: String, val value: String)

    private data class NodeInSpan(val node: Node, val spanIndex: Int)

    private enum class EditType {
        INSERTION,
        DELETION,
    }

    private class Span {
        private val nodes = arrayOfNulls<Node>(MAX_SPAN_LENGTH)
        var maxLength = 0
            private set

        fun add(node: Node) {
            require(node.spanningLength in 1..MAX_SPAN_LENGTH)
            nodes[node.spanningLength - 1] = node
            maxLength = maxOf(maxLength, node.spanningLength)
        }

        fun removeNodesOfOrLongerThan(length: Int) {
            require(length in 1..MAX_SPAN_LENGTH)
            for (i in length - 1 until MAX_SPAN_LENGTH) {
                nodes[i] = null
            }
            maxLength = 0
            for (i in length - 2 downTo 0) {
                if (nodes[i] != null) {
                    maxLength = i + 1
                    return
                }
            }
        }

        fun nodeOf(length: Int): Node? {
            require(length in 1..MAX_SPAN_LENGTH)
            return nodes[length - 1]
        }
    }

    private class ScoreRankedLanguageModel(private val lm: LanguageModel) : LanguageModel {
        override fun getUnigrams(reading: String): List<Unigram> {
            return lm.getUnigrams(reading).sortedByDescending { it.score }
        }

        override fun hasUnigrams(reading: String): Boolean = lm.hasUnigrams(reading)

        override fun hasReadingsStartingWith(readingPrefix: String): Boolean = lm.hasReadingsStartingWith(readingPrefix)
    }

    companion object {
        const val MAX_SPAN_LENGTH = 8
        const val DEFAULT_SEPARATOR = "-"
    }
}

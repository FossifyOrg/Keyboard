package org.fossify.keyboard.zhuyin

import java.io.File

/** Parses `reading value score` lines, like SimpleLM in McBopomofo's reading_grid_test.cpp. */
class SimpleLanguageModel(text: String) : LanguageModel {
    private val db = HashMap<String, MutableList<Unigram>>()

    init {
        text.lineSequence()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .forEach { line ->
                val (reading, value, score) = line.trim().split(Regex("\\s+"))
                db.getOrPut(reading) { ArrayList() }.add(Unigram(value, score.toDouble()))
            }
    }

    override fun getUnigrams(reading: String): List<Unigram> = db[reading].orEmpty()

    override fun hasUnigrams(reading: String): Boolean = reading in db

    companion object {
        val SAMPLE_DATA: String by lazy {
            checkNotNull(SimpleLanguageModel::class.java.getResource("/zhuyin/sample_lm.txt")).readText()
        }
    }
}

/** Returns the reading itself as the only value, like MockLM in reading_grid_test.cpp. */
class MockLanguageModel : LanguageModel {
    override fun getUnigrams(reading: String): List<Unigram> = listOf(Unigram(reading, -1.0))

    override fun hasUnigrams(reading: String): Boolean = true
}

/** The real lexicon shipped in the app. Unit tests run with the app module as working directory. */
val realLexicon: Lexicon by lazy {
    Lexicon(File("src/main/assets/${Lexicon.ASSET_PATH}").readBytes())
}

val realAssociatedPhrases: AssociatedPhrases by lazy {
    AssociatedPhrases(File("src/main/assets/${AssociatedPhrases.ASSET_PATH}").readBytes())
}

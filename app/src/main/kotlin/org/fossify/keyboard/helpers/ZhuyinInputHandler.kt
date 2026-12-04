package org.fossify.keyboard.helpers

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.inputmethod.InputConnection
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.keyboard.zhuyin.AssociatedPhrases
import org.fossify.keyboard.zhuyin.BopomofoSyllable
import org.fossify.keyboard.zhuyin.Lexicon
import org.fossify.keyboard.zhuyin.ZhuyinEngine
import java.io.IOException

/**
 * Connects [ZhuyinEngine] to the input connection: shows the composition as composing text and
 * reports candidates through [showCandidates]. After a commit, the candidates are predictions of
 * what may follow, from [AssociatedPhrases].
 */
class ZhuyinInputHandler(private val showCandidates: (List<String>) -> Unit) {
    private var engine: ZhuyinEngine? = null
    private var associatedPhrases: AssociatedPhrases? = null

    /** How far the cursor may move while predictions are shown, or -1 when none are. */
    private var predictionCursorAdvance = NO_PREDICTIONS
    private var isLanguageActive = false
    private var isLoading = false

    /** False for fields where conversion should not happen, such as passwords. */
    var isEnabledForField = true

    val isComposing: Boolean
        get() = engine?.isComposing == true

    /** Loads the lexicon in the background when Zhuyin becomes active and frees it when it is not. */
    fun setLanguageActive(context: Context, active: Boolean) {
        isLanguageActive = active
        if (!active) {
            engine = null
            associatedPhrases = null
            clearCandidates()
            return
        }

        if (engine != null || isLoading) {
            return
        }

        isLoading = true
        val assets = context.applicationContext.assets
        ensureBackgroundThread {
            val lexicon = try {
                Lexicon.fromStream(assets.open(Lexicon.ASSET_PATH))
            } catch (e: IOException) {
                Log.e(TAG, "Failed to load the Zhuyin lexicon", e)
                null
            }

            val associated = try {
                AssociatedPhrases.fromStream(assets.open(AssociatedPhrases.ASSET_PATH))
            } catch (e: IOException) {
                Log.e(TAG, "Failed to load the Zhuyin associated phrases", e)
                null
            }

            Handler(Looper.getMainLooper()).post {
                isLoading = false
                if (lexicon != null && isLanguageActive) {
                    engine = ZhuyinEngine(lexicon, autoCommitPhrases = true)
                    associatedPhrases = associated
                }
            }
        }
    }

    /**
     * Returns true if the key was handled. Other keys first commit the composition and are then
     * handled as usual, so that e.g. punctuation lands after the converted text.
     */
    fun handleKey(code: Int, inputConnection: InputConnection): Boolean {
        val engine = engine?.takeIf { isEnabledForField } ?: return false
        val symbol = code.toChar()
        when {
            code > 0 && BopomofoSyllable.isBopomofo(symbol) -> {
                predictionCursorAdvance = NO_PREDICTIONS
                engine.onKey(symbol)
                updateComposition(engine, inputConnection)
            }

            !engine.isComposing -> {
                clearPredictions()
                return false
            }

            code == MyKeyboard.KEYCODE_DELETE -> {
                engine.onBackspace()
                updateComposition(engine, inputConnection)
            }

            code == MyKeyboard.KEYCODE_SPACE -> {
                if (engine.onSpace()) {
                    updateComposition(engine, inputConnection)
                } else {
                    commit(engine, inputConnection)
                }
            }

            code == MyKeyboard.KEYCODE_ENTER -> commit(engine, inputConnection)

            else -> {
                commit(engine, inputConnection, predict = false)
                return false
            }
        }
        return true
    }

    /**
     * Applies the picked candidate and commits the composition, like pressing enter, or commits
     * the picked prediction.
     */
    fun selectCandidate(candidate: String, inputConnection: InputConnection?) {
        val engine = engine ?: return
        inputConnection ?: return
        if (engine.isComposing) {
            if (engine.selectCandidate(candidate)) {
                commit(engine, inputConnection)
            }
        } else if (predictionCursorAdvance != NO_PREDICTIONS) {
            inputConnection.commitText(candidate, 1)
            showPredictions(candidate)
        }
    }

    /** Keeps the composing text as it is shown and clears the composition. */
    fun finishComposing(inputConnection: InputConnection?) {
        if (isComposing) {
            inputConnection?.finishComposingText()
        }
        engine?.reset()
        clearCandidates()
    }

    /**
     * Abandons the composition when the cursor leaves it, e.g. when the user taps elsewhere, and
     * hides predictions unless the cursor only moved over the text that was just committed.
     */
    fun onSelectionChanged(
        oldSelStart: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesEnd: Int,
        inputConnection: InputConnection?
    ) {
        val isCursorAtCompositionEnd = newSelStart == candidatesEnd && newSelEnd == candidatesEnd
        if (isComposing && (candidatesEnd == -1 || !isCursorAtCompositionEnd)) {
            finishComposing(inputConnection)
        } else if (!isComposing && predictionCursorAdvance != NO_PREDICTIONS) {
            val advance = newSelStart - oldSelStart
            if (newSelStart != newSelEnd || advance !in 0..predictionCursorAdvance) {
                clearPredictions()
            }
        }
    }

    private fun updateComposition(engine: ZhuyinEngine, inputConnection: InputConnection) {
        inputConnection.beginBatchEdit()
        val overflow = engine.takeOverflow()
        if (overflow.isNotEmpty()) {
            inputConnection.commitText(overflow, 1)
        }

        val text = engine.composingText
        inputConnection.setComposingText(text, 1)
        if (text.isEmpty()) {
            inputConnection.finishComposingText()
        }
        inputConnection.endBatchEdit()
        showCandidates(engine.candidates())
    }

    private fun commit(engine: ZhuyinEngine, inputConnection: InputConnection, predict: Boolean = true) {
        val text = engine.commit()
        inputConnection.commitText(text, 1)
        if (predict) {
            showPredictions(text)
        } else {
            clearCandidates()
        }
    }

    private fun showPredictions(committedText: String) {
        val predictions = associatedPhrases?.predict(committedText).orEmpty()
        if (predictions.isEmpty()) {
            clearCandidates()
        } else {
            predictionCursorAdvance = committedText.length
            showCandidates(predictions)
        }
    }

    private fun clearPredictions() {
        if (predictionCursorAdvance != NO_PREDICTIONS) {
            clearCandidates()
        }
    }

    private fun clearCandidates() {
        predictionCursorAdvance = NO_PREDICTIONS
        showCandidates(emptyList())
    }

    companion object {
        private const val TAG = "ZhuyinInputHandler"
        private const val NO_PREDICTIONS = -1
    }
}

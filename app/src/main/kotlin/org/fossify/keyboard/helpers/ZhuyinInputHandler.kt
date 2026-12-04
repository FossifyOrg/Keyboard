package org.fossify.keyboard.helpers

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.inputmethod.InputConnection
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.keyboard.zhuyin.BopomofoSyllable
import org.fossify.keyboard.zhuyin.Lexicon
import org.fossify.keyboard.zhuyin.ZhuyinEngine
import java.io.IOException

/**
 * Connects [ZhuyinEngine] to the input connection: shows the composition as composing text and
 * reports candidates through [showCandidates].
 */
class ZhuyinInputHandler(private val showCandidates: (List<String>) -> Unit) {
    private var engine: ZhuyinEngine? = null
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
            showCandidates(emptyList())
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

            Handler(Looper.getMainLooper()).post {
                isLoading = false
                if (lexicon != null && isLanguageActive) {
                    engine = ZhuyinEngine(lexicon, autoCommitPhrases = true)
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
                engine.onKey(symbol)
                updateComposition(engine, inputConnection)
            }

            !engine.isComposing -> return false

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
                commit(engine, inputConnection)
                return false
            }
        }
        return true
    }

    /** Applies the picked candidate and commits the composition, like pressing enter. */
    fun selectCandidate(candidate: String, inputConnection: InputConnection?) {
        val engine = engine ?: return
        if (inputConnection != null && engine.selectCandidate(candidate)) {
            commit(engine, inputConnection)
        }
    }

    /** Keeps the composing text as it is shown and clears the composition. */
    fun finishComposing(inputConnection: InputConnection?) {
        if (isComposing) {
            inputConnection?.finishComposingText()
        }
        engine?.reset()
        showCandidates(emptyList())
    }

    /** Abandons the composition when the cursor leaves it, e.g. when the user taps elsewhere. */
    fun onSelectionChanged(newSelStart: Int, newSelEnd: Int, candidatesEnd: Int, inputConnection: InputConnection?) {
        val isCursorAtCompositionEnd = newSelStart == candidatesEnd && newSelEnd == candidatesEnd
        if (isComposing && (candidatesEnd == -1 || !isCursorAtCompositionEnd)) {
            finishComposing(inputConnection)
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

    private fun commit(engine: ZhuyinEngine, inputConnection: InputConnection) {
        inputConnection.commitText(engine.commit(), 1)
        showCandidates(emptyList())
    }

    companion object {
        private const val TAG = "ZhuyinInputHandler"
    }
}

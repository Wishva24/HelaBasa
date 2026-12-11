/*
 * This file is part of HelaBasa.
 * HelaBasa is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3. See <https://www.gnu.org/licenses/>.
 * Written for HelaBasa.
 */

package helabasa.sinhala.keyboard

import android.text.InputType
import android.view.KeyEvent
import android.view.Window
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.core.view.WindowCompat

/** What the key at the bottom right does for the current text field. */
enum class ActionBehaviour { SEND_ENTER, NEW_LINE, EDITOR_ACTION }

class ActionKey(val icon: Int, val behaviour: ActionBehaviour)

/** Picks the icon and behaviour of the action key from what the app asked of its text field. */
fun actionKeyFor(info: EditorInfo?): ActionKey {
    val multiLine = ((info?.inputType ?: 0) and EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE) != 0
    val newLine = ActionKey(R.drawable.ic_keyboard_return, ActionBehaviour.NEW_LINE)
    if (info == null || multiLine) return newLine
    return when (info.imeOptions and EditorInfo.IME_MASK_ACTION) {
        EditorInfo.IME_ACTION_GO, EditorInfo.IME_ACTION_NEXT ->
            ActionKey(R.drawable.ic_keyboard_arrow_right, ActionBehaviour.EDITOR_ACTION)

        EditorInfo.IME_ACTION_SEARCH -> ActionKey(R.drawable.ic_search, ActionBehaviour.EDITOR_ACTION)
        EditorInfo.IME_ACTION_PREVIOUS -> ActionKey(R.drawable.ic_keyboard_arrow_left, ActionBehaviour.EDITOR_ACTION)
        EditorInfo.IME_ACTION_DONE -> ActionKey(R.drawable.ic_check, ActionBehaviour.SEND_ENTER)
        EditorInfo.IME_ACTION_SEND -> ActionKey(R.drawable.ic_send, ActionBehaviour.SEND_ENTER)
        else -> newLine
    }
}

/** True for password, e-mail address and web-address fields. */
fun isCredentialField(info: EditorInfo?): Boolean {
    val type = info?.inputType ?: return false
    if (type and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
    return (type and InputType.TYPE_MASK_VARIATION) in CREDENTIAL_VARIATIONS
}

private val CREDENTIAL_VARIATIONS = setOf(
    InputType.TYPE_TEXT_VARIATION_PASSWORD,
    InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
    InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
    InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
    InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
    InputType.TYPE_TEXT_VARIATION_URI
)

/** Colours the navigation bar and picks dark or light icons for it. */
fun Window.styleNavigationBar(colour: Int, darkBar: Boolean) {
    navigationBarColor = colour
    WindowCompat.getInsetsController(this, decorView).isAppearanceLightNavigationBars = !darkBar
}

/**
 * The text field the keyboard is typing into. Every call is safe when no field is
 * connected: it simply does nothing.
 */
class TextTarget(private val connection: () -> InputConnection?) {

    /** The few characters before the cursor, which is all the typing engine looks at. */
    fun textBefore(length: Int = CONTEXT_LENGTH): String = connection()?.getTextBeforeCursor(length, 0)?.toString() ?: ""

    fun hasTextBefore() = !connection()?.getTextBeforeCursor(1, 0).isNullOrEmpty()

    fun hasTextAfter() = !connection()?.getTextAfterCursor(1, 0).isNullOrEmpty()

    fun insert(text: String) {
        connection()?.commitText(text, 1)
    }

    /** Replaces the text before the cursor as the engine asks, in one step. */
    fun apply(edit: SinhalaEngine.Edit) {
        val ic = connection() ?: return
        ic.beginBatchEdit()
        if (edit.deleteBefore > 0) ic.deleteSurroundingText(edit.deleteBefore, 0)
        if (edit.insert.isNotEmpty()) ic.commitText(edit.insert, 1)
        ic.endBatchEdit()
    }

    /** Backspace: removes the selection if there is one, otherwise whatever the engine says. */
    fun backspace() {
        val ic = connection() ?: return
        if (ic.getSelectedText(0).isNullOrBlank()) apply(SinhalaEngine.backspace(textBefore()))
        else ic.commitText("", 1)
    }

    /** Erases one whole character and returns it. Emoji and letters with a joiner count as one. */
    fun eraseWhole(): String {
        val ic = connection() ?: return ""
        val before = textBefore()
        if (before.isEmpty()) {
            ic.deleteSurroundingText(1, 0)
            return ""
        }
        var count = 1
        while (count < before.length) {
            val c = before[before.length - count]
            if (c.isLowSurrogate() || c == ZERO_WIDTH_JOINER || c == EMOJI_STYLE) count++ else break
        }
        ic.deleteSurroundingText(count, 0)
        return before.takeLast(count)
    }

    fun pressKey(keyCode: Int) {
        connection()?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
    }

    fun performEditorAction(action: Int) {
        connection()?.performEditorAction(action)
    }

    private companion object {
        const val CONTEXT_LENGTH = 12
        const val ZERO_WIDTH_JOINER = '‍'
        const val EMOJI_STYLE = '️'
    }
}

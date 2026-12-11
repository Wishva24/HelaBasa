/*
 * This file is part of HelaBasa.
 * HelaBasa is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3. See <https://www.gnu.org/licenses/>.
 * Written for HelaBasa.
 */

package helabasa.sinhala.keyboard

import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.isVisible
import helabasa.sinhala.keyboard.KeyboardLayout.ENGLISH
import helabasa.sinhala.keyboard.KeyboardLayout.SINGLISH
import helabasa.sinhala.keyboard.KeyboardLayout.WIJESEKARA

/**
 * The keyboard service: owns the typing state (layout, shift, symbols page, emoji search),
 * turns key presses into text for the focused field, and rebuilds the keyboard when the
 * look settings change.
 */
class InputMethodService : InputMethodService(), KeyboardView.KeyEvents, KeyboardView.SwipeEvents {

    private lateinit var prefs: Prefs
    private lateinit var clipStore: ClipStore
    private lateinit var recentStore: RecentEmoji
    private lateinit var keyboardView: KeyboardView

    private val engine = SinhalaEngine()
    private val target = TextTarget { currentInputConnection }
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener { rememberCopiedText() }

    // ---- typing state ----
    private var layout = SINGLISH
    private var symbols = false
    private var shift = false
    private var capsLock = false
    private var lastShiftTap = 0L
    private var actionKey = ActionKey(R.drawable.ic_keyboard_return, ActionBehaviour.NEW_LINE)

    /** True while a password / e-mail / web-address field forces the English layout. It is not saved. */
    private var layoutForced = false
    private var credentialField = false

    /** null = not searching emoji, otherwise the search text so far. Kept in memory only, never in the text field. */
    private var emojiQuery: String? = null

    /** Characters removed by the current erase swipe, so swiping back can return them. */
    private val erasedBySwipe = mutableListOf<String>()

    private var builtWithAppearance = ""

    // ---- service life cycle ----

    override fun onCreate() {
        prefs = Prefs(this)
        clipStore = ClipStore(prefs)
        recentStore = RecentEmoji(prefs)
        clipboard().addPrimaryClipChangedListener(clipListener)
        super.onCreate()
    }

    override fun onDestroy() {
        clipboard().removePrimaryClipChangedListener(clipListener)
        super.onDestroy()
    }

    override fun onWindowShown() {
        keyboardView.keyboardVisible = true
        super.onWindowShown()
    }

    override fun onWindowHidden() {
        keyboardView.keyboardVisible = false
        super.onWindowHidden()
    }

    override fun onCreateInputView(): View {
        val dark = isDarkTheme()
        val black = prefs.themeMode == Prefs.THEME_BLACK
        builtWithAppearance = prefs.appearanceKey(dark)

        val rowHeight = ((48 * prefs.heightPercentage / 100) * Resources.getSystem().displayMetrics.density).toInt()

        // A background picture uses light letters on see-through keys, like the dark gradient themes.
        val image = BackgroundImage.load(this)
        val preset = if (image != null) ThemePreset(Color.BLACK, Color.BLACK, false) else KeyboardThemes.resolve(prefs)
        styleNavigationBar(dark = preset?.darkText?.not() ?: dark, black = black && preset == null, filled = prefs.filledKeys)
        preset?.let { window.window?.navigationBarColor = it.bottom }

        keyboardView = KeyboardView(
            this, this, this, rowHeight,
            KeyboardStyle(
                dark = dark,
                black = black,
                accent = prefs.accent,
                keyBorders = prefs.keyBorders,
                oneHanded = prefs.oneHanded,
                swipeToErase = prefs.swipeToErase,
                swipeToMoveCursor = prefs.swipeToMoveCursor,
                textSize = prefs.textSize,
                toolbar = prefs.showToolbar,
                clipboard = prefs.clipboardHistory,
                filledKeys = prefs.filledKeys,
                numberRowAlways = prefs.numberRowAlways,
                recentEmojiRow = prefs.recentEmojiRow,
                layouts = enabledLayouts(),
                gradient = preset,
                image = image,
                imageDim = prefs.backgroundDim,
                keyGap = prefs.keyGap
            ),
            clipStore
        )
        refreshKeys()
        refreshLayoutViews()
        return keyboardView
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        layoutForced = false
        emojiQuery = null
        if (!::keyboardView.isInitialized) setInputView(onCreateInputView())
        if (layout !in enabledLayouts()) setLayout(nextLayout())
        if (builtWithAppearance != prefs.appearanceKey(isDarkTheme())) setInputView(onCreateInputView())

        capsLock = false
        setSymbols(false)
        setLayout(KeyboardLayout.valueOf(prefs.currentLayout))

        credentialField = isCredentialField(attribute)
        if (!prefs.clipboardHistoryActive()) clipStore.clearUnpinned()
        if (!prefs.recentEmoji) recentStore.clear()
        if (credentialField && prefs.englishInCredentialFields && prefs.layoutEnglish) forceEnglish()
        refreshKeys()
        super.onStartInput(attribute, restarting)
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        window.window?.let {
            if (prefs.secureWindow) it.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            else it.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        emojiQuery = null
        keyboardView.setEmojiSearch(false)
        keyboardView.showEmoji(false)
        setSymbols(false)
        refreshKeys()

        actionKey = actionKeyFor(currentInputEditorInfo)
        keyboardView.actionButton.setImageResource(actionKey.icon)
        super.onStartInputView(info, restarting)
    }

    override fun onFinishInput() {
        // Nothing typed is kept.
        erasedBySwipe.clear()
        super.onFinishInput()
    }

    // ---- layouts ----

    /** The layouts the user turned on, in cycling order. */
    private fun enabledLayouts(): List<KeyboardLayout> = listOfNotNull(
        ENGLISH.takeIf { prefs.layoutEnglish },
        WIJESEKARA.takeIf { prefs.layoutWijesekara },
        SINGLISH.takeIf { prefs.layoutSinglish }
    )

    /** The layout after the current one among the enabled ones; stays put if there is no other. */
    private fun nextLayout(): KeyboardLayout {
        val order = listOf(ENGLISH, WIJESEKARA, SINGLISH)
        val enabled = enabledLayouts()
        val start = order.indexOf(layout)
        for (step in 1..order.size) {
            val candidate = order[(start + step) % order.size]
            if (candidate in enabled) return candidate
        }
        return layout
    }

    /** Switches layout. A layout forced for a password field is temporary and does not replace the saved choice. */
    private fun setLayout(newLayout: KeyboardLayout) {
        layout = newLayout
        refreshLayoutViews()
        if (!layoutForced) prefs.currentLayout = newLayout.name
    }

    private fun refreshLayoutViews() {
        val wijesekara = layout == WIJESEKARA
        keyboardView.commaKey.isVisible = !wijesekara
        keyboardView.commaKeyWijesekara.isVisible = wijesekara
        keyboardView.semicolonKey.isVisible = wijesekara
        keyboardView.spacerLeft.isVisible = !wijesekara
        keyboardView.spacerRight.isVisible = !wijesekara
        keyboardView.setActiveLayout(layout)
        keyboardView.setLangIndicator(layout.shortLabel)
    }

    private fun forceEnglish() {
        layoutForced = true
        setLayout(ENGLISH)
    }

    /** Back to the saved layout after a temporary English one. */
    private fun restoreSavedLayout() {
        layoutForced = false
        setLayout(KeyboardLayout.valueOf(prefs.currentLayout))
        if (credentialField && prefs.englishInCredentialFields && prefs.layoutEnglish) forceEnglish()
    }

    // ---- shift, symbols and key labels ----

    private fun setShift(on: Boolean) {
        shift = on
        if (symbols) keyboardView.showSymbols(true, layout, if (on) symbolsMapShifted else symbolsMap)
        else keyboardView.shiftKey.setImageResource(if (on) R.drawable.ic_shift_pressed else R.drawable.ic_shift)
    }

    private fun setSymbols(on: Boolean) {
        setShift(false)
        symbols = on
        keyboardView.showSymbols(on, layout, symbolsMap)
    }

    /** One-shot shift ends after a key, unless caps lock is on. */
    private fun releaseShift() {
        if (!capsLock && shift && !symbols) {
            setShift(false)
            refreshKeys()
        }
    }

    private fun refreshKeys() {
        val wijesekaraLetters = layout == WIJESEKARA && !symbols
        val sinhalaLabels = wijesekaraLetters && prefs.sinhalaKeyLabels
        keyboardView.updateNumberRow(symbols, layout)
        keyboardView.setNumberKeys(if (wijesekaraLetters) keyLabelsNumbersWijesekara else keyLabelsNumbers)
        keyboardView.setLetterKeys(
            when {
                sinhalaLabels -> if (shift) keyLabelsLettersWijesekaraShifted else keyLabelsLettersWijesekara
                symbols -> if (shift) symbolsMapShifted else symbolsMap
                else -> if (shift) keyLabelsLettersEnglishShifted else keyLabelsLettersEnglish
            }
        )
        keyboardView.setSpecialKeys(
            when {
                !wijesekaraLetters -> keyLabelsSpecialEnglish
                sinhalaLabels -> if (shift) keyLabelsSpecialWijesekaraSinhalaShifted else keyLabelsSpecialWijesekaraSinhala
                else -> if (shift) keyLabelsSpecialWijesekaraShifted else keyLabelsSpecialWijesekara
            }
        )
    }

    // ---- appearance helpers ----

    private fun isDarkTheme(): Boolean = when (prefs.themeMode) {
        Prefs.THEME_LIGHT -> false
        Prefs.THEME_DARK, Prefs.THEME_BLACK -> true
        else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    private fun styleNavigationBar(dark: Boolean, black: Boolean, filled: Boolean) {
        val colour = when {
            dark && black -> R.color.black
            dark && filled -> R.color.soft_night_bg
            dark -> R.color.night_1
            filled -> R.color.soft_light_bg
            else -> R.color.light_1
        }
        window.window?.styleNavigationBar(ResourcesCompat.getColor(resources, colour, null), dark)
    }

    // ---- clipboard ----

    private fun clipboard() = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager

    private fun Prefs.clipboardHistoryActive() = showToolbar && clipboardHistory

    /** Remembers copied text in memory (see [ClipStore]). Clips an app marks as sensitive are ignored. */
    private fun rememberCopiedText() {
        if (!prefs.clipboardHistoryActive()) return
        try {
            val clip = clipboard().primaryClip ?: return
            if (clip.itemCount == 0) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                clip.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true
            ) return
            clipStore.add(clip.getItemAt(0).coerceToText(this)?.toString() ?: return)
        } catch (e: Exception) {
            // the clipboard cannot be read right now
        }
    }

    override fun onClipChosen(text: String) = insertIntoField(text)

    // ---- emoji ----

    override fun onEmojiChosen(emoji: String) {
        insertIntoField(emoji)
        recentStore.add(emoji)
        keyboardView.refreshRecents()
    }

    override fun latestEmoji(): List<String> = recentStore.all()

    override fun onEmojiSearchOpen() {
        emojiQuery = ""
        layoutForced = true
        setLayout(ENGLISH)
        setSymbols(false)
        refreshKeys()
        keyboardView.setEmojiSearch(true)
    }

    override fun onEmojiSearchClose() {
        stopEmojiSearch()
        keyboardView.showEmoji(true)
    }

    private fun stopEmojiSearch() {
        if (emojiQuery == null) return
        emojiQuery = null
        keyboardView.setEmojiSearch(false)
        restoreSavedLayout()
        refreshKeys()
    }

    /** While searching emoji, typed keys fill the search line instead of the text field. */
    private fun typeIntoSearch(text: String) {
        val query = ((emojiQuery ?: "") + text.replace('\n', ' ')).take(MAX_EMOJI_QUERY)
        emojiQuery = query
        keyboardView.updateEmojiSearch(query)
        releaseShift()
    }

    // ---- sending text ----

    /** Text goes to the emoji search line while searching, otherwise into the field. */
    private fun type(text: String) {
        if (emojiQuery != null) typeIntoSearch(text) else insertIntoField(text)
    }

    private fun insertIntoField(text: String) {
        target.insert(text)
        releaseShift()
    }

    private fun typeSinhala(edit: () -> SinhalaEngine.Edit, rawKey: String) {
        if (emojiQuery != null) {
            typeIntoSearch(rawKey)
        } else {
            target.apply(edit())
            releaseShift()
        }
    }

    private fun wijesekaraKey(key: String) = typeSinhala({ SinhalaEngine.wijesekara(target.textBefore(), key) }, key)

    private fun singlishKey(key: String) = typeSinhala({ engine.singlish(target.textBefore(), key[0]) }, key)

    // ---- key clicks ----

    override fun onTextKey(tag: String) {
        if (symbols) {
            (if (shift) symbolsMapShifted else symbolsMap)[tag]?.let { type(it) }
            return
        }
        val key = if (shift) tag.uppercase() else tag
        when (layout) {
            ENGLISH -> type(key)
            WIJESEKARA -> wijesekaraKey(key)
            SINGLISH -> singlishKey(key)
        }
    }

    override fun onNumberKey(tag: String) {
        if (layout == WIJESEKARA && !symbols) wijesekaraKey(tag) else type(tag)
    }

    override fun onPunctuationKey(tag: String) {
        if (layout != WIJESEKARA) {
            type(Char(tag.toInt()).toString())
            return
        }
        when (tag) {
            "44" -> if (symbols) type(",") else wijesekaraKey(if (shift) "<" else ",")
            "46" -> if (symbols) type(".") else wijesekaraKey(if (shift) ">" else ".")
            "59" -> wijesekaraKey(if (shift) ":" else ";")
            else -> type(Char(tag.toInt()).toString())
        }
    }

    override fun onLayoutChosen(layout: KeyboardLayout) {
        if (emojiQuery != null) return
        setLayout(layout)
        refreshKeys()
    }

    override fun onOpenSettings() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun onFunctionKey(type: Function) {
        when (type) {
            Function.ACTION -> actionClick()
            Function.SHIFT -> shiftClick()
            Function.BACKSPACE -> backspaceClick()
            Function.IME -> (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
            Function.LANG -> if (emojiQuery == null) {
                setLayout(nextLayout())
                refreshKeys()
            }

            Function.PANEL -> {
                setSymbols(!symbols)
                refreshKeys()
            }
        }
    }

    /** One tap turns shift on for one letter; a second tap within half a second locks capitals. */
    private fun shiftClick() {
        val now = SystemClock.uptimeMillis()
        if (shift && !symbols && now - lastShiftTap < DOUBLE_TAP_MS) {
            capsLock = true
            return
        }
        lastShiftTap = now
        capsLock = false
        setShift(!shift)
        refreshKeys()
    }

    private fun backspaceClick() {
        val query = emojiQuery
        if (query != null) {
            emojiQuery = query.dropLast(1)
            keyboardView.updateEmojiSearch(emojiQuery!!)
        } else target.backspace()
    }

    private fun actionClick() {
        if (emojiQuery != null) return
        when (actionKey.behaviour) {
            ActionBehaviour.SEND_ENTER -> target.pressKey(KeyEvent.KEYCODE_ENTER)
            ActionBehaviour.NEW_LINE -> insertIntoField("\n")
            ActionBehaviour.EDITOR_ACTION ->
                target.performEditorAction(currentInputEditorInfo.imeOptions and EditorInfo.IME_MASK_ACTION)
        }
    }

    // ---- swipes ----

    override fun onEraseStep() {
        erasedBySwipe.add(0, target.eraseWhole())
    }

    override fun onEraseBack() {
        if (erasedBySwipe.isEmpty()) return
        type(erasedBySwipe.removeAt(0))
    }

    override fun onEraseEnd() = erasedBySwipe.clear()

    override fun onCursorRight() {
        if (target.hasTextAfter()) target.pressKey(KeyEvent.KEYCODE_DPAD_RIGHT)
    }

    override fun onCursorLeft() {
        if (target.hasTextBefore()) target.pressKey(KeyEvent.KEYCODE_DPAD_LEFT)
    }

    private companion object {
        const val MAX_EMOJI_QUERY = 40
        const val DOUBLE_TAP_MS = 500
    }
}

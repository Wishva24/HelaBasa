/*
 * This file is part of HelaBasa.
 * HelaBasa is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3. See <https://www.gnu.org/licenses/>.
 * Written for HelaBasa.
 */

package helabasa.sinhala.keyboard

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/**
 * Every setting of the keyboard, stored in one private preferences file.
 *
 * Each setting is declared once with its storage key and default. Settings declared with
 * [flag] or [number] are automatically part of the settings backup; text values (the saved
 * layout, pinned clips and recent emoji) are not.
 */
class Prefs(context: Context) {
    private val appContext: Context = context.applicationContext ?: context
    private val store: SharedPreferences = context.getSharedPreferences(BuildConfig.APPLICATION_ID, Context.MODE_PRIVATE)

    // These two lists must come before the settings below: declaring a setting adds its key to one of them.
    private val flagKeys = mutableListOf<String>()
    private val numberKeys = mutableListOf<String>()

    private fun flag(key: String, default: Boolean): ReadWriteProperty<Any?, Boolean> {
        flagKeys += key
        return object : ReadWriteProperty<Any?, Boolean> {
            override fun getValue(thisRef: Any?, property: KProperty<*>) = store.getBoolean(key, default)
            override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) {
                store.edit().putBoolean(key, value).apply()
            }
        }
    }

    /** A whole number, kept inside [range] when one is given. */
    private fun number(key: String, default: Int, range: IntRange? = null): ReadWriteProperty<Any?, Int> {
        numberKeys += key
        return object : ReadWriteProperty<Any?, Int> {
            override fun getValue(thisRef: Any?, property: KProperty<*>): Int {
                val value = store.getInt(key, default)
                return if (range == null) value else value.coerceIn(range)
            }

            override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) {
                store.edit().putInt(key, value).apply()
            }
        }
    }

    private fun text(key: String, default: String): ReadWriteProperty<Any?, String> =
        object : ReadWriteProperty<Any?, String> {
            override fun getValue(thisRef: Any?, property: KProperty<*>) = store.getString(key, default) ?: default
            override fun setValue(thisRef: Any?, property: KProperty<*>, value: String) {
                store.edit().putString(key, value).apply()
            }
        }

    // ---- typing layouts ----
    var layoutEnglish by flag("LAYOUT_ENGLISH", true)
    var layoutWijesekara by flag("LAYOUT_WIJESEKARA", true)
    var layoutSinglish by flag("LAYOUT_SINGLISH", true)
    var sinhalaKeyLabels by flag("SINHALA_KEY_LABELS", true)

    /** The layout in use. Saved so the keyboard opens the way it was left. */
    var currentLayout by text("CURRENT_LAYOUT", KeyboardLayout.ENGLISH.name)

    // ---- look ----
    /** Only read to carry over the old dark/light switch; see [themeMode]. */
    var darkTheme by flag("DARK_THEME", true)
    var keyBorders by flag("KEY_BORDERS", true)

    /** Filled, rounded keys instead of outlined ones. */
    var filledKeys by flag("FILLED_KEYS", true)
    var heightPercentage by number("HEIGHT_PERCENTAGE", DEFAULT_HEIGHT_PERCENTAGE)
    var textSize by number("TEXT_SIZE", DEFAULT_TEXT_SIZE)

    /** Index of the accent colour; 0 is the default. */
    var accent by number("ACCENT", 0, 0 until ACCENT_COUNT)

    /** 0 = standard, 1..N = gradient presets, [KeyboardThemes.CUSTOM] = the two custom colours. */
    var keyboardTheme by number("KEYBOARD_THEME", 0, 0..KeyboardThemes.CUSTOM)
    var customColorTop by number("CUSTOM_COLOR_TOP", KeyboardThemes.DEFAULT_CUSTOM_TOP)
    var customColorBottom by number("CUSTOM_COLOR_BOTTOM", KeyboardThemes.DEFAULT_CUSTOM_BOTTOM)

    /** Gap between keys, 0 (none) to 4 (extra large). */
    var keyGap by number("KEY_GAP", 2, 0..4)

    /** How much the background picture is darkened, in percent. */
    var backgroundDim by number("BACKGROUND_DIM", 35, 0..80)

    /** [ONE_HANDED_OFF], [ONE_HANDED_LEFT] or [ONE_HANDED_RIGHT]. */
    var oneHanded by number("ONE_HANDED", ONE_HANDED_OFF, 0..2)

    /** true: the number row is always shown. false: only on the symbols page (Wijesekara keeps it, its keys hold letters). */
    var numberRowAlways by flag("NUMBER_ROW_ALWAYS", true)

    /** [THEME_SYSTEM], [THEME_LIGHT], [THEME_DARK] or [THEME_BLACK]. Falls back to the old dark/light switch if never set. */
    var themeMode: Int
        get() {
            val stored = when {
                store.contains(THEME_MODE_KEY) -> store.getInt(THEME_MODE_KEY, THEME_DARK)
                darkTheme -> THEME_DARK
                else -> THEME_LIGHT
            }
            return stored.coerceIn(THEME_SYSTEM, THEME_BLACK)
        }
        set(value) {
            store.edit().putInt(THEME_MODE_KEY, value).apply()
        }

    // ---- behaviour ----
    var swipeToErase by flag("SWIPE_TO_ERASE", false)
    var swipeToMoveCursor by flag("SWIPE_TO_MOVE_CURSOR", true)

    // ---- toolbar, clipboard and emoji ----
    var showToolbar by flag("SHOW_TOOLBAR", true)
    var clipboardHistory by flag("CLIPBOARD_HISTORY", true)
    var recentEmoji by flag("RECENT_EMOJI", true)

    /** A row of the latest emoji above the emoji grid and the letters. Needs the recent-emoji memory. */
    var recentEmojiRow by flag("RECENT_EMOJI_ROW", true)

    /** JSON list of recently used emoji symbols, nothing else. */
    var recentEmojiList by text("RECENT_EMOJI_LIST", "[]")

    /** JSON list of the clips the user pinned: the only clipboard text that is ever stored. */
    var pinnedClips by text("PINNED_CLIPS", "[]")

    // ---- privacy ----
    /** Hide the keyboard from screenshots, screen recording and the recent-apps preview. */
    var secureWindow by flag("SECURE_WINDOW", false)

    /** Use the English layout in password, e-mail and web-address fields (temporarily, not saved). */
    var englishInCredentialFields by flag("ENGLISH_IN_CREDENTIAL_FIELDS", true)

    // ---- the settings page itself ----
    /** [LANGUAGE_SINHALA], [LANGUAGE_ENGLISH] or [LANGUAGE_SYSTEM]. */
    var appLanguage by number("APP_LANGUAGE", LANGUAGE_SINHALA)

    /** Anything that changes how the keyboard view is built. The keyboard rebuilds its view when this changes. */
    fun appearanceKey(effectiveDark: Boolean): String = listOf(
        effectiveDark, themeMode, accent, keyBorders, heightPercentage, textSize, oneHanded,
        layoutEnglish, layoutWijesekara, layoutSinglish, swipeToErase, swipeToMoveCursor,
        showToolbar, clipboardHistory, filledKeys, numberRowAlways, recentEmojiRow, recentEmoji,
        keyboardTheme, customColorTop, customColorBottom, backgroundDim, keyGap, BackgroundImage.stamp(appContext)
    ).joinToString("|")

    /** All settings as JSON, for the local backup file. Typed text is never part of it. */
    fun exportJson(): String = JSONObject().apply {
        put("app", "helabasa")
        put("version", 1)
        for (key in flagKeys + numberKeys + THEME_MODE_KEY) if (store.contains(key)) put(key, store.all[key])
    }.toString(2)

    /** Reads a backup. Returns false when the text is not a HelaBasa settings file; unknown or mistyped entries are skipped. */
    fun importJson(text: String): Boolean {
        val json = try {
            JSONObject(text)
        } catch (e: Exception) {
            return false
        }
        if (json.optString("app") != "helabasa") return false
        val editor = store.edit()
        for (key in flagKeys) (json.opt(key) as? Boolean)?.let { editor.putBoolean(key, it) }
        for (key in numberKeys + THEME_MODE_KEY) (json.opt(key) as? Int)?.let { editor.putInt(key, it) }
        editor.apply()
        return true
    }

    companion object {
        private const val THEME_MODE_KEY = "THEME_MODE"

        const val LANGUAGE_SINHALA = 0
        const val LANGUAGE_ENGLISH = 1
        const val LANGUAGE_SYSTEM = 2

        const val THEME_SYSTEM = 0
        const val THEME_LIGHT = 1
        const val THEME_DARK = 2
        const val THEME_BLACK = 3

        const val ONE_HANDED_OFF = 0
        const val ONE_HANDED_LEFT = 1
        const val ONE_HANDED_RIGHT = 2

        const val ACCENT_COUNT = 7

        const val DEFAULT_HEIGHT_PERCENTAGE = 100
        const val DEFAULT_TEXT_SIZE = 20
    }
}

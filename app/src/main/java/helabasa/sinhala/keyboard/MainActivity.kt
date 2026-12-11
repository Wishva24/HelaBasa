/*
 * This file is part of HelaBasa.
 * HelaBasa is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3. See <https://www.gnu.org/licenses/>.
 * Written for HelaBasa.
 */

package helabasa.sinhala.keyboard

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputFilter
import android.view.Gravity
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.isVisible
import helabasa.sinhala.keyboard.databinding.HelpListItemBinding
import helabasa.sinhala.keyboard.databinding.KeyboardHelpDialogBinding
import java.util.Locale

/**
 * The settings page. It opens on a list of categories; each category is a page of cards
 * built in code with [SettingsUi], and the back button returns to the list.
 */
class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var ui: SettingsUi
    private lateinit var scroll: ScrollView

    private class Category(val title: Int, val subtitle: Int, val page: View)

    private lateinit var home: View
    private lateinit var categories: List<Category>
    private var openCategory = -1

    // parts of the home page and the appearance page that change while the page is open
    private lateinit var enableCard: View
    private lateinit var selectCard: View
    private lateinit var enableStep2: TextView
    private lateinit var enableButton: Button
    private lateinit var selectButton: Button
    private lateinit var themePreview: View
    private lateinit var customColoursButton: Button
    private lateinit var backgroundStatus: TextView
    private lateinit var removeBackgroundButton: Button
    private lateinit var backgroundDimRow: View

    /** The settings page can be shown in Sinhala or English, whatever the phone's language is. */
    override fun attachBaseContext(base: Context) {
        val language = Prefs(base).appLanguage
        if (language == Prefs.LANGUAGE_SYSTEM) {
            super.attachBaseContext(base)
            return
        }
        val configuration = Configuration(base.resources.configuration)
        configuration.setLocale(Locale(if (language == Prefs.LANGUAGE_ENGLISH) "en" else "si"))
        super.attachBaseContext(base.createConfigurationContext(configuration))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        ui = SettingsUi(this)

        categories = listOf(
            Category(R.string.cat_layouts, R.string.cat_layouts_sub, layoutsPage()),
            Category(R.string.cat_appearance, R.string.cat_appearance_sub, appearancePage()),
            Category(R.string.cat_typing, R.string.cat_typing_sub, typingPage()),
            Category(R.string.cat_extras, R.string.cat_extras_sub, extrasPage()),
            Category(R.string.privacy_header, R.string.cat_privacy_sub, privacyPage()),
            Category(R.string.backup_header, R.string.cat_backup_sub, backupPage()),
            Category(R.string.cat_language, R.string.cat_language_sub, languagePage()),
            Category(R.string.keyboard_help, R.string.cat_help_sub, helpPage())
        )
        home = homePage()

        val content = ui.column().apply {
            setPadding(ui.dp(16), ui.dp(16), ui.dp(16), ui.dp(40))
            addView(home)
            categories.forEach { addView(it.page) }
        }
        scroll = ScrollView(this).apply {
            setBackgroundColor(ui.colour(R.color.ui_bg))
            clipToPadding = false
            addView(content)
        }
        setContentView(scroll)

        actionBar?.elevation = 0f
        actionBar?.setBackgroundDrawable(ColorDrawable(ui.colour(R.color.ui_bg)))
        open(savedInstanceState?.getInt(STATE_CATEGORY, -1) ?: -1)
    }

    // ---- navigation ----

    private fun open(index: Int) {
        openCategory = index
        home.isVisible = index < 0
        categories.forEachIndexed { i, category -> category.page.isVisible = i == index }
        actionBar?.setDisplayHomeAsUpEnabled(index >= 0)
        actionBar?.title = getString(if (index < 0) R.string.app_name_si else categories[index].title)
        scroll.scrollTo(0, 0)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_CATEGORY, openCategory)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (openCategory >= 0) open(-1) else finishAfterTransition()
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.main, menu)
        return true
    }

    override fun onMenuItemSelected(featureId: Int, item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> {
                open(-1)
                return true
            }

            R.id.menu_about -> showAbout()
        }
        return super.onMenuItemSelected(featureId, item)
    }

    // ---- home ----

    private fun homePage(): View = ui.column().apply {
        addView(ui.title(getString(R.string.app_name_si)))
        addView(ui.subtitle(getString(R.string.settings_subtitle)))

        enableStep2 = ui.body("")
        enableButton = ui.button(getString(R.string.enable_button_text), filled = true) {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        enableCard = ui.panel(
            ui.heading(getString(R.string.enable_title)),
            ui.body(getString(R.string.enable_step_1)),
            enableStep2,
            ui.body(getString(R.string.enable_note)),
            ui.body(getString(R.string.enable_step_3)),
            enableButton
        ).apply { visibility = View.GONE }
        addView(enableCard)

        selectButton = ui.button(getString(R.string.select_button_text), filled = true) {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        }
        selectCard = ui.panel(
            ui.heading(getString(R.string.select_title)),
            ui.body(getString(R.string.select_step_1)),
            ui.body(getString(R.string.select_step_2)),
            selectButton
        ).apply { visibility = View.GONE }
        addView(selectCard)

        addView(View(context).apply { layoutParams = LinearLayout.LayoutParams(1, ui.dp(12)) })
        addView(ui.card(*categories.mapIndexed { index, category ->
            ui.navRow(getString(category.title), getString(category.subtitle)) { open(index) }
        }.toTypedArray()))
    }

    /** Shows the "turn the keyboard on" and "choose it" steps only while they are still needed. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        if (hasFocus) {
            val manager = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            val enabled = manager.enabledInputMethodList.any { it.packageName == BuildConfig.APPLICATION_ID }
            val selected = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
                ?.contains(BuildConfig.APPLICATION_ID) == true
            enableCard.isVisible = !enabled
            selectCard.isVisible = enabled && !selected
            enableStep2.text = getString(R.string.enable_help_step_2, getString(R.string.app_name))
        }
        super.onWindowFocusChanged(hasFocus)
    }

    // ---- pages ----

    private fun page(vararg blocks: View): View = ui.column().apply {
        visibility = View.GONE
        blocks.forEach { addView(it) }
    }

    private fun layoutsPage(): View {
        /** A layout can only be switched off while another one stays on. */
        fun layoutSwitch(label: String, get: () -> Boolean, set: (Boolean) -> Unit, othersOn: () -> Boolean) =
            ui.switchRow(label, get()) { on, view ->
                if (on || othersOn()) set(on) else view.isChecked = true
            }
        return page(
            ui.card(
                layoutSwitch("English", { prefs.layoutEnglish }, { prefs.layoutEnglish = it }) { prefs.layoutWijesekara || prefs.layoutSinglish },
                layoutSwitch(getString(R.string.wijesekara), { prefs.layoutWijesekara }, { prefs.layoutWijesekara = it }) { prefs.layoutEnglish || prefs.layoutSinglish },
                layoutSwitch(getString(R.string.singlish), { prefs.layoutSinglish }, { prefs.layoutSinglish = it }) { prefs.layoutEnglish || prefs.layoutWijesekara }
            )
        )
    }

    private fun appearancePage(): View {
        val gapNames = resources.getStringArray(R.array.key_gap_options)

        themePreview = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(44)).apply {
                setMargins(ui.dp(16), ui.dp(4), ui.dp(16), ui.dp(8))
            }
        }
        customColoursButton = ui.button(getString(R.string.custom_colors_button)) { showCustomColourDialog() }
        refreshThemePreview()

        backgroundStatus = ui.note("")
        removeBackgroundButton = ui.button(getString(R.string.background_remove)) {
            BackgroundImage.remove(this)
            refreshBackgroundControls()
        }
        backgroundDimRow = ui.sliderRow(getString(R.string.background_dim), 80, prefs.backgroundDim, { "$it%" }) { prefs.backgroundDim = it }
        refreshBackgroundControls()

        val heightMax = (MAX_HEIGHT - MIN_HEIGHT) / HEIGHT_STEP
        return page(
            ui.card(
                ui.choiceRow(getString(R.string.theme_label), R.array.theme_options, prefs.themeMode) { prefs.themeMode = it },
                ui.note(getString(R.string.accent_label)),
                ui.swatchRow(ACCENT_COLOURS, { prefs.accent }) { prefs.accent = it },
                ui.switchRow(getString(R.string.key_borders), prefs.keyBorders) { on, _ -> prefs.keyBorders = on },
                ui.switchRow(getString(R.string.filled_keys), prefs.filledKeys) { on, _ -> prefs.filledKeys = on },
                ui.switchRow(getString(R.string.sinhala_labels), prefs.sinhalaKeyLabels) { on, _ -> prefs.sinhalaKeyLabels = on }
            ),
            ui.card(
                ui.sliderRow(getString(R.string.height_label), heightMax, (prefs.heightPercentage - MIN_HEIGHT) / HEIGHT_STEP, { "${it * HEIGHT_STEP + MIN_HEIGHT}%" }) {
                    prefs.heightPercentage = it * HEIGHT_STEP + MIN_HEIGHT
                },
                ui.sliderRow(getString(R.string.text_size_label), MAX_TEXT_SIZE - MIN_TEXT_SIZE, prefs.textSize - MIN_TEXT_SIZE, { "${it + MIN_TEXT_SIZE}" }) {
                    prefs.textSize = it + MIN_TEXT_SIZE
                },
                ui.sliderRow(getString(R.string.key_gap_label), 4, prefs.keyGap, { gapNames[it] }) { prefs.keyGap = it },
                ui.choiceRow(getString(R.string.one_handed_label), R.array.one_handed_options, prefs.oneHanded) { prefs.oneHanded = it }
            ),
            ui.card(
                ui.choiceRow(getString(R.string.keyboard_theme_label), R.array.keyboard_theme_options, prefs.keyboardTheme) {
                    prefs.keyboardTheme = it
                    refreshThemePreview()
                },
                themePreview,
                customColoursButton
            ),
            ui.card(
                ui.note(getString(R.string.background_label)),
                backgroundStatus,
                ui.button(getString(R.string.background_choose)) {
                    startActivityForResult(
                        Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),
                        REQUEST_BACKGROUND
                    )
                },
                removeBackgroundButton,
                backgroundDimRow
            )
        )
    }

    private fun typingPage(): View = page(
        ui.card(
            ui.switchRow(getString(R.string.number_row_always), prefs.numberRowAlways) { on, _ -> prefs.numberRowAlways = on },
            ui.note(getString(R.string.number_row_hint))
        ),
        ui.card(
            ui.switchRow(getString(R.string.swipe_erase), prefs.swipeToErase) { on, _ -> prefs.swipeToErase = on },
            ui.switchRow(getString(R.string.swipe_cursor), prefs.swipeToMoveCursor) { on, _ -> prefs.swipeToMoveCursor = on }
        )
    )

    private fun extrasPage(): View = page(
        ui.card(
            ui.switchRow(getString(R.string.show_toolbar), prefs.showToolbar) { on, _ -> prefs.showToolbar = on },
            ui.switchRow(getString(R.string.clipboard_history), prefs.clipboardHistory) { on, _ -> prefs.clipboardHistory = on },
            ui.switchRow(getString(R.string.recent_emoji), prefs.recentEmoji) { on, _ -> prefs.recentEmoji = on },
            ui.switchRow(getString(R.string.recent_emoji_row), prefs.recentEmojiRow) { on, _ -> prefs.recentEmojiRow = on },
            ui.note(getString(R.string.emoji_hint))
        )
    )

    private fun privacyPage(): View = page(
        ui.card(
            ui.note(getString(R.string.privacy_note)),
            ui.switchRow(getString(R.string.english_credential), prefs.englishInCredentialFields) { on, _ -> prefs.englishInCredentialFields = on },
            ui.switchRow(getString(R.string.secure_window), prefs.secureWindow) { on, _ -> prefs.secureWindow = on }
        )
    )

    private fun backupPage(): View = page(
        ui.card(
            ui.note(getString(R.string.backup_note)),
            ui.button(getString(R.string.export_settings)) {
                startActivityForResult(
                    Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/json").putExtra(Intent.EXTRA_TITLE, "helabasa-settings.json"),
                    REQUEST_EXPORT
                )
            },
            ui.button(getString(R.string.import_settings)) {
                startActivityForResult(
                    Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),
                    REQUEST_IMPORT
                )
            }
        )
    )

    private fun languagePage(): View = page(
        ui.card(
            ui.choiceRow(getString(R.string.app_language_label), R.array.language_options, prefs.appLanguage) {
                if (it != prefs.appLanguage) {
                    prefs.appLanguage = it
                    recreate()
                }
            },
            ui.note(getString(R.string.app_language_note))
        )
    )

    private fun helpPage(): View = page(
        ui.card(
            ui.button(getString(R.string.wijesekara)) { showHelp(getString(R.string.wijesekara), helpMapWijesekara) },
            ui.button(getString(R.string.singlish)) { showHelp(getString(R.string.singlish), helpMapSinglish) }
        )
    )

    // ---- keyboard colour theme and background picture ----

    private fun refreshThemePreview() {
        val preset = KeyboardThemes.resolve(prefs)
        themePreview.isVisible = preset != null
        customColoursButton.isVisible = prefs.keyboardTheme == KeyboardThemes.CUSTOM
        if (preset != null)
            themePreview.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(preset.top, preset.bottom))
                .apply { cornerRadius = ui.dp(12).toFloat() }
    }

    private fun refreshBackgroundControls() {
        val has = BackgroundImage.exists(this)
        backgroundStatus.setText(if (has) R.string.background_set else R.string.background_none)
        removeBackgroundButton.isVisible = has
        backgroundDimRow.isVisible = has
    }

    private fun showCustomColourDialog() {
        fun field(hint: Int, colour: Int) = EditText(this).apply {
            setText(String.format("#%06X", 0xFFFFFF and colour))
            setHint(hint)
            setSingleLine()
            filters = arrayOf(InputFilter.LengthFilter(7))
        }
        val top = field(R.string.custom_top, prefs.customColorTop)
        val bottom = field(R.string.custom_bottom, prefs.customColorBottom)
        val form = ui.column().apply {
            setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0)
            addView(top)
            addView(bottom)
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.custom_colors_title)
            .setView(form)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                try {
                    val newTop = Color.parseColor(top.text.toString().trim())
                    val newBottom = Color.parseColor(bottom.text.toString().trim())
                    prefs.customColorTop = newTop
                    prefs.customColorBottom = newBottom
                    refreshThemePreview()
                } catch (e: IllegalArgumentException) {
                    Toast.makeText(this, R.string.invalid_color, Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // ---- files chosen by the user ----

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        when (requestCode) {
            REQUEST_BACKGROUND -> Thread {
                val saved = BackgroundImage.save(this, uri)
                runOnUiThread {
                    if (!saved) Toast.makeText(this, R.string.background_failed, Toast.LENGTH_SHORT).show()
                    refreshBackgroundControls()
                }
            }.start()

            REQUEST_EXPORT -> try {
                contentResolver.openOutputStream(uri)?.use { it.write(prefs.exportJson().toByteArray()) }
                Toast.makeText(this, R.string.export_done, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, R.string.import_failed, Toast.LENGTH_LONG).show()
            }

            REQUEST_IMPORT -> try {
                val text = contentResolver.openInputStream(uri)?.use { String(it.readBytes()) }
                if (text != null && prefs.importJson(text)) {
                    Toast.makeText(this, R.string.import_done, Toast.LENGTH_SHORT).show()
                    recreate()
                } else Toast.makeText(this, R.string.import_failed, Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(this, R.string.import_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    // ---- dialogs ----

    /** A dialog in the keyboard's night theme, shown as a card in the middle of the screen. */
    private fun cardDialog(cancelOnOutside: Boolean, content: (Dialog) -> View): Dialog =
        Dialog(this, R.style.KeyboardDark).apply {
            window?.requestFeature(Window.FEATURE_NO_TITLE)
            window?.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window?.setDimAmount(0.8f)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            window?.setGravity(Gravity.CENTER)
            setContentView(content(this))
            setCanceledOnTouchOutside(cancelOnOutside)
            window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

    private fun openLink(url: Int) = startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(getString(url))))

    private fun showAbout() {
        cardDialog(true) { dialog ->
            // Built from the dialog's own context: the settings theme lacks the colours this layout asks for.
            LayoutInflater.from(dialog.context).inflate(R.layout.about_dialog, null).apply {
                findViewById<TextView>(R.id.source_link).setOnClickListener { openLink(R.string.source_link_url) }
                findViewById<TextView>(R.id.license_link).setOnClickListener { openLink(R.string.license_link_url) }
                findViewById<Button>(R.id.dialog_close).setOnClickListener { dialog.dismiss() }
            }
        }.show()
    }

    private fun showHelp(keyboardName: String, rows: List<Pair<String, String>>) {
        cardDialog(false) { dialog ->
            val help = KeyboardHelpDialogBinding.inflate(LayoutInflater.from(dialog.context))
            help.keyboardType.text = keyboardName
            help.list.adapter = HelpListAdapter(dialog.context, rows)
            help.dialogClose.setOnClickListener { dialog.dismiss() }
            help.root
        }.show()
    }

    private class HelpListAdapter(context: Context, rows: List<Pair<String, String>>) :
        ArrayAdapter<Pair<String, String>>(context, R.layout.help_list_item, rows) {
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row = convertView?.let { HelpListItemBinding.bind(it) }
                ?: HelpListItemBinding.inflate(LayoutInflater.from(context))
            row.first.text = getItem(position)?.first
            row.second.text = getItem(position)?.second
            return row.root
        }
    }

    private companion object {
        const val STATE_CATEGORY = "category"
        const val REQUEST_EXPORT = 1
        const val REQUEST_IMPORT = 2
        const val REQUEST_BACKGROUND = 3

        const val MIN_HEIGHT = 70
        const val MAX_HEIGHT = 130
        const val HEIGHT_STEP = 5
        const val MIN_TEXT_SIZE = 10
        const val MAX_TEXT_SIZE = 30

        val ACCENT_COLOURS = listOf(
            R.color.light_2, R.color.accent_blue, R.color.accent_green, R.color.accent_pink,
            R.color.accent_orange, R.color.accent_purple, R.color.accent_yellow
        )
    }
}

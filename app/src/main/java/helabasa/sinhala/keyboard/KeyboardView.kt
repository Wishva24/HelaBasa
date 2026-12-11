/*
 * This file is part of HelaBasa.
 * HelaBasa is based on Sithakuru (Copyright (C) 2021 Kasun) and other GPL-3.0 projects, see README.md.
 *
 * HelaBasa is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3.
 *
 * HelaBasa is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with HelaBasa.  If not, see <https://www.gnu.org/licenses/>.
 *
 */

package helabasa.sinhala.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.core.content.res.ResourcesCompat
import android.text.TextUtils
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.children
import androidx.core.view.isVisible

/** Everything that decides how the keyboard looks and reacts. */
class KeyboardStyle(
    val dark: Boolean,
    val black: Boolean,
    val accent: Int,
    val keyBorders: Boolean,
    val oneHanded: Int,
    val swipeToErase: Boolean,
    val swipeToMoveCursor: Boolean,
    val textSize: Int,
    val toolbar: Boolean,
    val clipboard: Boolean,
    val filledKeys: Boolean,
    val numberRowAlways: Boolean,
    val recentEmojiRow: Boolean,
    val layouts: List<KeyboardLayout>,
    /** Colour / gradient theme; null for the standard look. */
    val gradient: ThemePreset? = null,
    /** Picture drawn behind the keys (it wins over the gradient), with how much to darken it. */
    val image: android.graphics.Bitmap? = null,
    val imageDim: Int = 0,
    /** Gap between keys, 0..4. */
    val keyGap: Int = 2
)

@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class KeyboardView(
    context: Context?,
    private val keyEvents: KeyEvents,
    private val swipeEvents: SwipeEvents,
    private val rowHeight: Int,
    private val style: KeyboardStyle,
    private val clips: ClipStore
) : LinearLayout(context) {

    interface KeyEvents {
        fun onTextKey(tag: String)
        fun onNumberKey(tag: String)
        fun onFunctionKey(type: Function)
        fun onPunctuationKey(tag: String)
        fun onEmojiChosen(emoji: String)
        fun onClipChosen(text: String)
        fun onLayoutChosen(layout: KeyboardLayout)
        fun onOpenSettings()
        fun onEmojiSearchOpen()
        fun onEmojiSearchClose()
        fun latestEmoji(): List<String>
    }

    interface SwipeEvents {
        fun onEraseStep()
        fun onEraseBack()
        fun onEraseEnd()
        fun onCursorRight()
        fun onCursorLeft()
    }

    var keyboardVisible = false

    private val binding: KeyGrid
    private lateinit var themedContext: ContextThemeWrapper

    private var emojiPanel: View? = null
    private var clipPanel: View? = null
    private var clipList: LinearLayout? = null
    private var toolbar: View? = null
    private val langPills = mutableListOf<Pair<TextView, () -> KeyboardLayout?>>()
    private var clipButton: ImageView? = null
    private var emojiButton: ImageView? = null
    private var selectDefaultEmojiTab: (() -> Unit)? = null
    private var recentStrip: HorizontalScrollView? = null
    private var recentStripRow: LinearLayout? = null
    private var emojiTab = 0
    private var topOffset = 0
    private var searchBar: View? = null
    private var searchQueryView: TextView? = null
    private var searchResults: LinearLayout? = null
    private var searchActive = false
    private var activeLayout: KeyboardLayout? = null

    private enum class Panel { NONE, EMOJI, CLIPBOARD }

    private var currentPanel = Panel.NONE
    private val panelVisible: Boolean get() = currentPanel != Panel.NONE

    /** Set by the keyboard service: no key pop-ups while typing in password / e-mail / web-address fields. */

    val spacerLeft: View get() = binding.blank1
    val spacerRight: View get() = binding.blank2
    val semicolonKey: KeyboardButton get() = binding.colonWijesekara
    val shiftKey: ImageView get() = binding.shift

    val commaKey: KeyboardButton get() = binding.comma
    val commaKeyWijesekara: KeyboardButton get() = binding.commaWijesekara
    val actionButton: ImageView get() = binding.action

    private val backspaceRepeater = KeyRepeater { keyEvents.onFunctionKey(Function.BACKSPACE) }

    private val swipes = SwipeGestures(
        resources.displayMetrics.widthPixels / 15,
        style.swipeToErase,
        style.swipeToMoveCursor,
        swipeEvents
    )

    /** Which swipe a touch at height [y] would start: erasing above the bottom row, moving the cursor on it. */
    private fun swipeZone(y: Float): SwipeGestures.Zone {
        if (y < topOffset) return SwipeGestures.Zone.OUTSIDE
        val keysTop = topOffset + (if (recentStrip?.isVisible == true) stripHeight() else 0)
        return if (y < keysTop + rowHeight * rowsAboveSpace()) SwipeGestures.Zone.ERASE_AREA
        else SwipeGestures.Zone.CURSOR_AREA
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (panelVisible || searchActive) return super.onInterceptTouchEvent(ev)
        return swipes.intercept(ev, ::swipeZone) || super.onInterceptTouchEvent(ev)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean = swipes.touch(event)

    override fun onDetachedFromWindow() {
        backspaceRepeater.stop()
        super.onDetachedFromWindow()
    }

    init {
        val gradient = style.gradient
        val palette = when {
            gradient != null -> if (gradient.darkText) R.style.KeyboardLight else R.style.KeyboardDark
            style.black -> R.style.KeyboardBlack
            style.dark -> R.style.KeyboardDark
            else -> R.style.KeyboardLight
        }

        val contextThemeWrapper = ContextThemeWrapper(context, palette)
        if (gradient == null && !style.keyBorders) contextThemeWrapper.theme.applyStyle(R.style.NoKeyBorders, true)
        if (gradient != null) contextThemeWrapper.theme.applyStyle(
            if (gradient.darkText) R.style.GlassLight else R.style.GlassDark, true
        )
        else if (style.filledKeys) contextThemeWrapper.theme.applyStyle(
            when {
                style.black -> R.style.FilledBlack
                style.dark -> R.style.FilledNight
                else -> R.style.FilledLight
            }, true
        )
        contextThemeWrapper.theme.applyStyle(
            when (style.keyGap) {
                0 -> R.style.KeyGap0
                1 -> R.style.KeyGap1
                3 -> R.style.KeyGap3
                4 -> R.style.KeyGap4
                else -> R.style.KeyGap2
            }, true
        )
        when (style.accent) {
            1 -> R.style.AccentBlue
            2 -> R.style.AccentGreen
            3 -> R.style.AccentPink
            4 -> R.style.AccentOrange
            5 -> R.style.AccentPurple
            6 -> R.style.AccentYellow
            else -> null
        }?.let { contextThemeWrapper.theme.applyStyle(it, true) }
        themedContext = contextThemeWrapper
        // The toolbar, keys and panels are stacked top to bottom. (LinearLayout is horizontal by default.)
        orientation = VERTICAL
        binding = KeyGrid(contextThemeWrapper)
        addView(binding.root)
        if (gradient != null)
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(gradient.top, gradient.bottom))
        style.image?.let { background = ImageBackgroundDrawable(it, style.imageDim) }

        listOf(binding.keyRow1, binding.keyRow2, binding.keyRow3, binding.keyRow4, binding.keyRow5)
            .forEach { it.layoutParams.height = rowHeight }
        binding.keyRow1.isVisible = style.numberRowAlways

        for (row in binding.root.children)
            if (row is LinearLayout)
                for (button in row.children)
                    if (button is KeyboardButton)
                        button.textSize = style.textSize.toFloat()

        if (style.oneHanded != Prefs.ONE_HANDED_OFF) {
            // Shrink the keys towards one edge so a thumb can reach every key.
            (binding.root.layoutParams as LinearLayout.LayoutParams).apply {
                width = (resources.displayMetrics.widthPixels * ONE_HANDED_WIDTH).toInt()
                gravity = if (style.oneHanded == Prefs.ONE_HANDED_LEFT) Gravity.START else Gravity.END
            }
            if (gradient == null) setBackgroundColor(themeColor(R.attr.background))
        }

        if (style.toolbar) {
            val bar = buildToolbar()
            toolbar = bar
            addView(bar, 0)
        }
        if (style.recentEmojiRow) {
            val row = LinearLayout(themedContext).apply { orientation = LinearLayout.HORIZONTAL }
            val scroll = HorizontalScrollView(themedContext).apply {
                isHorizontalScrollBarEnabled = false
                isVisible = false
                addView(row)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, stripHeight())
            }
            recentStripRow = row
            recentStrip = scroll
            addView(scroll, if (style.toolbar) 1 else 0)
            updateRecentStrip()
        }



        binding.numberKeys.forEach { key -> key.clickListener = { keyEvents.onNumberKey(it) } }
        binding.letterKeys.values.forEach { key -> key.clickListener = { keyEvents.onTextKey(it) } }
        binding.symbol1.clickListener = { keyEvents.onTextKey(it) }

        listOf(binding.colonWijesekara, binding.comma, binding.commaWijesekara, binding.dot)
            .forEach { key -> key.clickListener = { keyEvents.onPunctuationKey(it) } }

        binding.space.setOnClickListener { keyEvents.onPunctuationKey(it.tag.toString()) }
        binding.space.setOnLongClickListener {
            keyEvents.onFunctionKey(Function.IME)
            true
        }

        binding.lang.setOnClickListener { keyEvents.onFunctionKey(Function.LANG) }
        binding.panel.setOnClickListener { keyEvents.onFunctionKey(Function.PANEL) }
        binding.panel.setOnLongClickListener {
            showEmoji(true)
            true
        }
        binding.shift.setOnClickListener { keyEvents.onFunctionKey(Function.SHIFT) }
        binding.action.setOnClickListener { keyEvents.onFunctionKey(Function.ACTION) }

        binding.backspace.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.background = contextThemeWrapper.getDrawable(R.drawable.key_background_pressed)
                    keyEvents.onFunctionKey(Function.BACKSPACE)
                    v.performClick()
                    backspaceRepeater.start()
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.background = contextThemeWrapper.getDrawable(R.drawable.key_background)
                    backspaceRepeater.stop()
                }
            }
            true
        }
    }

    fun setLetterKeys(keySet: Map<String, String>) {
        binding.letterKeys.forEach { (letter, key) -> key.text = keySet[letter] }
    }

    fun setNumberKeys(keyLabels: Map<String, String>) {
        binding.numberKeys.forEach { key -> key.text = keyLabels[key.tag as String] }
    }

    fun setSpecialKeys(keyLabels: Map<String, String>) {
        keyLabels[";"]?.let { binding.colonWijesekara.text = it }
        keyLabels[","]?.let { binding.commaWijesekara.text = it }
        keyLabels["."]?.let { binding.dot.text = it }
    }

    private fun stripHeight() = (rowHeight * 0.85f).toInt()

    /** Called by the service after the latest-emoji list changed. */
    fun refreshRecents() = updateRecentStrip()

    /** The row of latest emoji under the toolbar: on the letters and on every emoji tab except "recent" itself. */
    private fun updateRecentStrip() {
        val scroll = recentStrip ?: return
        val row = recentStripRow ?: return
        val latest = keyEvents.latestEmoji()
        val show = latest.isNotEmpty() && !searchActive && currentPanel != Panel.CLIPBOARD &&
                !(currentPanel == Panel.EMOJI && emojiTab == 0)
        scroll.isVisible = show
        if (!show) return
        row.removeAllViews()
        for (emoji in latest) row.addView(TextView(themedContext).apply {
            gravity = Gravity.CENTER
            textSize = 21f
            text = emoji
            setOnClickListener {
                keyEvents.onEmojiChosen(emoji)
                updateRecentStrip()
            }
            layoutParams = LinearLayout.LayoutParams(dp(42), stripHeight())
        })
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun rowsAboveSpace() = if (binding.keyRow1.isVisible) 4 else 3

    /** The number row is hidden (when the setting says so) everywhere except the symbols page and the Wijesekara layout. */
    fun updateNumberRow(symbols: Boolean, layout: KeyboardLayout) {
        binding.keyRow1.isVisible = style.numberRowAlways || symbols || layout == KeyboardLayout.WIJESEKARA
    }

    fun setLangIndicator(text: String) {
        binding.lang.text = text
    }

    fun showSymbols(
        symbolsVisibility: Boolean,
        currentLayout: KeyboardLayout,
        keyMap: Map<String, String>? = null
    ) {
        if (currentLayout == KeyboardLayout.WIJESEKARA) {
            binding.blank1.isVisible = symbolsVisibility
            binding.blank2.isVisible = symbolsVisibility
        }
        binding.colonWijesekara.isVisible = !symbolsVisibility && currentLayout == KeyboardLayout.WIJESEKARA
        binding.symbol1.isVisible = symbolsVisibility
        binding.lang.isVisible = !symbolsVisibility

        if (symbolsVisibility && keyMap != null) setLetterKeys(keyMap)
    }

    private fun themeColor(attr: Int): Int {
        val value = TypedValue()
        themedContext.theme.resolveAttribute(attr, value, true)
        return value.data
    }

    fun showEmoji(show: Boolean) = showPanel(if (show) Panel.EMOJI else Panel.NONE)

    private fun showPanel(panel: Panel) {
        if (panel == Panel.EMOJI && emojiPanel == null) emojiPanel = buildEmojiPanel().also { addView(it) }
        if (panel == Panel.CLIPBOARD && clipPanel == null) clipPanel = buildClipPanel().also { addView(it) }
        if (panel == Panel.CLIPBOARD) refreshClipList()
        if (panel == Panel.EMOJI) selectDefaultEmojiTab?.invoke()
        emojiPanel?.isVisible = panel == Panel.EMOJI
        clipPanel?.isVisible = panel == Panel.CLIPBOARD
        binding.root.isVisible = panel == Panel.NONE
        currentPanel = panel
        updateToolbarState()
        updateRecentStrip()
    }

    private fun updateToolbarState() {
        clipButton?.background = circleBackground(currentPanel == Panel.CLIPBOARD)
        emojiButton?.background = circleBackground(currentPanel == Panel.EMOJI)
    }

    private fun circleBackground(active: Boolean): GradientDrawable {
        val face = if (active) themeColor(R.attr.keyPressed) else themeColor(R.attr.keyFill).let {
            if (Color.alpha(it) == 0) (themeColor(R.attr.foreground) and 0x00FFFFFF) or 0x22000000 else it
        }
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(face)
        }
    }

    private fun accentColor(): Int = ResourcesCompat.getColor(
        resources,
        when (style.accent) {
            2 -> R.color.accent_green
            3 -> R.color.accent_pink
            4 -> R.color.accent_orange
            5 -> R.color.accent_purple
            6 -> R.color.accent_yellow
            else -> R.color.accent_blue
        }, null
    )

    /** Called by the keyboard service whenever the typing layout changes. */
    fun setActiveLayout(layout: KeyboardLayout) {
        activeLayout = layout
        updateLangPills()
    }

    private fun updateLangPills() {
        for ((pill, layout) in langPills) {
            val target = layout() ?: continue
            pill.text = target.shortLabel
            pill.background = GradientDrawable().apply {
                cornerRadius = 1000f
                setColor(if (target == activeLayout) accentColor() else circleFace())
            }
            pill.setTextColor(if (target == activeLayout) Color.WHITE else themeColor(R.attr.foreground))
        }
    }

    private fun circleFace(): Int = themeColor(R.attr.keyFill).let {
        if (Color.alpha(it) == 0) (themeColor(R.attr.foreground) and 0x00FFFFFF) or 0x22000000 else it
    }

    private fun buildToolbar(): View {
        val rootParams = binding.root.layoutParams as LinearLayout.LayoutParams
        topOffset = rowHeight
        val buttonSize = (topOffset * 0.78f).toInt()
        val iconPadding = buttonSize / 4

        val bar = LinearLayout(themedContext).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(themeColor(R.attr.background))
            layoutParams = LinearLayout.LayoutParams(rootParams.width, topOffset).also { it.gravity = rootParams.gravity }
        }

        // round icon buttons, spread evenly across the bar
        fun addButton(icon: Int, onClick: () -> Unit): ImageView {
            val button = ImageView(themedContext).apply {
                setImageResource(icon)
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(iconPadding, iconPadding, iconPadding, iconPadding)
                background = circleBackground(false)
                setOnClickListener { onClick() }
                layoutParams = FrameLayout.LayoutParams(buttonSize, buttonSize, Gravity.CENTER)
            }
            bar.addView(FrameLayout(themedContext).apply {
                addView(button)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            })
            return button
        }

        // two language buttons on the left: English, and the Sinhala layout (tap again to change Sinhala layout if two are on)
        val english = style.layouts.firstOrNull { it == KeyboardLayout.ENGLISH }
        val sinhala = style.layouts.filter { it != KeyboardLayout.ENGLISH }
        fun addPill(layout: () -> KeyboardLayout?, onClick: () -> Unit): TextView {
            val pill = TextView(themedContext).apply {
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_PX, buttonSize * 0.42f)
                setTextColor(themeColor(R.attr.foreground))
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setOnClickListener { onClick() }
                layoutParams = LinearLayout.LayoutParams((buttonSize * 1.5f).toInt(), buttonSize).also {
                    it.gravity = Gravity.CENTER_VERTICAL
                    it.marginStart = (buttonSize * 0.15f).toInt()
                }
            }
            langPills.add(Pair(pill, layout))
            bar.addView(pill)
            return pill
        }
        if (english != null) addPill({ english }) {
            if (currentPanel != Panel.NONE) showPanel(Panel.NONE)
            keyEvents.onLayoutChosen(KeyboardLayout.ENGLISH)
        }
        if (sinhala.isNotEmpty()) addPill({
            if (activeLayout in sinhala) activeLayout else sinhala[0]
        }) {
            if (currentPanel != Panel.NONE) showPanel(Panel.NONE)
            val index = sinhala.indexOf(activeLayout)
            keyEvents.onLayoutChosen(if (index >= 0 && sinhala.size > 1) sinhala[(index + 1) % sinhala.size] else sinhala[0])
        }
        bar.addView(View(themedContext).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })

        // emoji, clipboard and the three-dot menu on the right
        fun addRightButton(icon: Int, onClick: (View) -> Unit): ImageView {
            val button = ImageView(themedContext).apply {
                setImageResource(icon)
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(iconPadding, iconPadding, iconPadding, iconPadding)
                background = circleBackground(false)
                setOnClickListener { onClick(it) }
                layoutParams = LinearLayout.LayoutParams(buttonSize, buttonSize).also {
                    it.gravity = Gravity.CENTER_VERTICAL
                    it.marginEnd = (buttonSize * 0.3f).toInt()
                }
            }
            bar.addView(button)
            return button
        }
        emojiButton = addRightButton(R.drawable.ic_tab_smiley) {
            showPanel(if (currentPanel == Panel.EMOJI) Panel.NONE else Panel.EMOJI)
        }
        if (style.clipboard) clipButton = addRightButton(R.drawable.ic_tb_clipboard) {
            showPanel(if (currentPanel == Panel.CLIPBOARD) Panel.NONE else Panel.CLIPBOARD)
        }
        addRightButton(R.drawable.ic_tb_more) { anchor ->
            val menu = android.widget.PopupMenu(menuContext(), anchor)
            menu.menu.add(0, 1, 0, R.string.menu_settings)
            menu.menu.add(0, 2, 1, R.string.menu_switch_keyboard)
            menu.setOnMenuItemClickListener {
                when (it.itemId) {
                    1 -> keyEvents.onOpenSettings()
                    else -> keyEvents.onFunctionKey(Function.IME)
                }
                true
            }
            menu.show()
        }
        updateLangPills()
        return bar
    }

    /** Emoji search: the toolbar turns into a search line with matching emoji; the keys below are used to type the search. */
    fun setEmojiSearch(active: Boolean) {
        if (active && searchBar == null) searchBar = buildSearchBar().also { addView(it, 0) }
        searchActive = active
        updateRecentStrip()
        searchBar?.isVisible = active
        toolbar?.isVisible = !active
        if (active) {
            showPanel(Panel.NONE)
            updateEmojiSearch("")
        }
    }

    fun updateEmojiSearch(query: String) {
        val hint = context.getString(R.string.emoji_search_hint)
        searchQueryView?.text = if (query.isEmpty()) "🔍  $hint" else "🔍  $query"
        searchQueryView?.alpha = if (query.isEmpty()) 0.6f else 1f
        val row = searchResults ?: return
        row.removeAllViews()
        val density = resources.displayMetrics.density
        for (emoji in EmojiData.search(context, query)) {
            row.addView(TextView(themedContext).apply {
                gravity = Gravity.CENTER
                textSize = 26f
                text = emoji
                setPadding((8 * density).toInt(), 0, (8 * density).toInt(), 0)
                setOnClickListener { keyEvents.onEmojiChosen(emoji) }
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT)
            })
        }
    }

    private fun buildSearchBar(): View {
        val rootParams = binding.root.layoutParams as LinearLayout.LayoutParams
        val density = resources.displayMetrics.density
        val lineHeight = (rowHeight * 0.8f).toInt()

        val close = TextView(themedContext).apply {
            gravity = Gravity.CENTER
            textSize = 18f
            text = "✕"
            background = themedContext.getDrawable(R.drawable.key_background_not_pressed)
            setOnClickListener { keyEvents.onEmojiSearchClose() }
            layoutParams = LinearLayout.LayoutParams((lineHeight * 1.25f).toInt(), ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val query = TextView(themedContext).apply {
            gravity = Gravity.CENTER_VERTICAL
            textSize = 17f
            maxLines = 1
            setPadding((10 * density).toInt(), 0, (10 * density).toInt(), 0)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        }
        searchQueryView = query
        val results = LinearLayout(themedContext).apply { orientation = LinearLayout.HORIZONTAL }
        searchResults = results
        val scroll = HorizontalScrollView(themedContext).apply {
            isHorizontalScrollBarEnabled = false
            addView(results)
        }

        return LinearLayout(themedContext).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(themeColor(R.attr.background))
            layoutParams = LinearLayout.LayoutParams(rootParams.width, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.gravity = rootParams.gravity }
            addView(LinearLayout(themedContext).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(close)
                addView(query)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, lineHeight))
            addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, rowHeight))
        }
    }

    private fun buildClipPanel(): View {
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val rootParams = binding.root.layoutParams as LinearLayout.LayoutParams
        val panel = LinearLayout(themedContext).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(8))
            setBackgroundColor(themeColor(R.attr.background))
            layoutParams = LinearLayout.LayoutParams(rootParams.width, rowHeight * 5 + dp(10)).also { it.gravity = rootParams.gravity }
        }

        val list = LinearLayout(themedContext).apply { orientation = LinearLayout.VERTICAL }
        clipList = list
        val scroll = ScrollView(themedContext).apply {
            isVerticalScrollBarEnabled = false
            addView(list)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        val bottom = LinearLayout(themedContext).apply { orientation = LinearLayout.HORIZONTAL }
        bottom.addView(KeyboardButton(themedContext).apply {
            text = "ABC"
            textSize = style.textSize.toFloat()
            setOnClickListener { showPanel(Panel.NONE) }
            layoutParams = LinearLayout.LayoutParams(0, rowHeight, 2f)
        })
        bottom.addView(KeyboardButton(themedContext).apply {
            text = context.getString(R.string.clipboard_clear)
            textSize = 14f
            setOnClickListener {
                clips.clearUnpinned()
                refreshClipList()
            }
            layoutParams = LinearLayout.LayoutParams(0, rowHeight, 5f)
        })
        bottom.addView(ImageView(themedContext).apply {
            setBackgroundResource(R.drawable.key_background)
            setImageResource(R.drawable.ic_backspace)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(14), dp(14), dp(14), dp(14))
            setOnClickListener { keyEvents.onFunctionKey(Function.BACKSPACE) }
            layoutParams = LinearLayout.LayoutParams(0, rowHeight, 2f)
        })

        panel.addView(scroll)
        panel.addView(bottom, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, rowHeight))
        return panel
    }

    /**
     * Popup menus use a plain system theme of their own: the keyboard theme can be see-through or have light letters
     * on a light menu, which made the menu text unreadable.
     */
    private fun menuContext(): Context {
        val menuLight = style.gradient?.darkText ?: !style.dark
        return ContextThemeWrapper(
            context, if (menuLight) android.R.style.Theme_DeviceDefault_Light else android.R.style.Theme_DeviceDefault
        )
    }

    /** Menu that opens when a clip is held down: pin or unpin it, or delete it. */
    private fun showClipMenu(anchor: View, clip: Clip) {
        val menu = android.widget.PopupMenu(menuContext(), anchor)
        menu.menu.add(0, 1, 0, if (clip.pinned) R.string.clip_unpin else R.string.clip_pin)
        menu.menu.add(0, 2, 1, R.string.clip_delete)
        menu.setOnMenuItemClickListener {
            if (it.itemId == 1) clips.togglePin(clip) else clips.delete(clip)
            refreshClipList()
            true
        }
        menu.show()
    }

    private fun refreshClipList() {
        val list = clipList ?: return
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        list.removeAllViews()

        val items = clips.sorted()
        if (items.isEmpty()) {
            val emptyText = context.getString(R.string.clipboard_empty)
            list.addView(TextView(themedContext).apply {
                gravity = Gravity.CENTER
                text = emptyText
                alpha = 0.6f
                setPadding(dp(8), dp(24), dp(8), dp(24))
            })
            return
        }

        for (clip in items) {
            val row = LinearLayout(themedContext).apply {
                orientation = LinearLayout.HORIZONTAL
                setGravity(Gravity.CENTER_VERTICAL)
                setBackgroundResource(R.drawable.key_background)
                minimumHeight = rowHeight
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .also { it.setMargins(dp(2), dp(2), dp(2), dp(2)) }
            }
            // tap the text to insert it
            row.addView(TextView(themedContext).apply {
                text = clip.text.trim()
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                textSize = 15f
                setPadding(dp(10), dp(6), dp(6), dp(6))
                setOnClickListener { keyEvents.onClipChosen(clip.text) }
                setOnLongClickListener { showClipMenu(row, clip); true }
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(ImageView(themedContext).apply {
                if (clip.pinned) {
                    setImageResource(R.drawable.ic_pin_filled)
                    setColorFilter(accentColor())
                } else {
                    setImageResource(R.drawable.ic_pin)
                    alpha = 0.7f
                }
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(11), dp(11), dp(11), dp(11))
                setOnClickListener {
                    clips.togglePin(clip)
                    refreshClipList()
                }
                layoutParams = LinearLayout.LayoutParams(dp(44), rowHeight)
            })
            row.setOnLongClickListener { showClipMenu(row, clip); true }
            list.addView(row)
        }
    }

    private fun buildEmojiPanel(): View {
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val rootParams = binding.root.layoutParams as LinearLayout.LayoutParams
        val panel = LinearLayout(themedContext).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(8))
            setBackgroundColor(themeColor(R.attr.background))
            layoutParams = LinearLayout.LayoutParams(rootParams.width, rowHeight * 5 + dp(10)).also { it.gravity = rootParams.gravity }
        }

        val emojiAdapter = EmojiAdapter()
        val grid = GridView(themedContext).apply {
            numColumns = EMOJI_COLUMNS
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            selector = ColorDrawable(Color.TRANSPARENT)
            isVerticalScrollBarEnabled = false
            adapter = emojiAdapter
            setOnItemClickListener { _, _, position, _ ->
                keyEvents.onEmojiChosen(emojiAdapter.items[position])
                updateRecentStrip()
            }
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val emptyText = context.getString(R.string.emoji_recent_empty)
        val empty = TextView(themedContext).apply {
            gravity = Gravity.CENTER
            text = emptyText
            alpha = 0.6f
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val gridArea = FrameLayout(themedContext).apply {
            addView(grid)
            addView(empty)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        grid.emptyView = empty

        // tab 0 = recently used, tabs 1.. = categories in the order of the list, the last one is flags
        val tabIcons = listOf(
            R.drawable.ic_tab_recent, R.drawable.ic_tab_smiley, R.drawable.ic_tab_nature, R.drawable.ic_tab_food,
            R.drawable.ic_tab_places, R.drawable.ic_tab_activities, R.drawable.ic_tab_objects, R.drawable.ic_tab_symbols,
            R.drawable.ic_tab_flags
        )
        val selectedColor = accentColor()
        val tabViews = mutableListOf<ImageView>()

        fun select(tab: Int) {
            emojiTab = tab
            updateRecentStrip()
            emojiAdapter.items = if (tab == 0) keyEvents.latestEmoji() else EmojiData.inCategory(context, tab - 1)
            emojiAdapter.notifyDataSetChanged()
            grid.setSelection(0)
            tabViews.forEachIndexed { index, view ->
                if (index == tab) view.setColorFilter(selectedColor) else view.clearColorFilter()
            }
        }
        selectDefaultEmojiTab = { select(if (keyEvents.latestEmoji().isEmpty()) 1 else 0) }

        fun tabIcon(icon: Int, onClick: () -> Unit) = ImageView(themedContext).apply {
            setImageResource(icon)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(7), dp(11), dp(7), dp(11))
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(0, rowHeight, 1f)
        }

        val tabs = LinearLayout(themedContext).apply { orientation = LinearLayout.HORIZONTAL }
        tabs.addView(tabIcon(R.drawable.ic_tab_search) { keyEvents.onEmojiSearchOpen() })
        tabs.addView(View(themedContext).apply {
            setBackgroundColor((themeColor(R.attr.foreground) and 0x00FFFFFF) or 0x44000000)
            layoutParams = LinearLayout.LayoutParams(dp(1), (rowHeight * 0.55f).toInt()).also { it.gravity = Gravity.CENTER_VERTICAL }
        })
        tabIcons.forEachIndexed { index, icon ->
            val tab = tabIcon(icon) { select(index) }
            tabViews.add(tab)
            tabs.addView(tab)
        }

        val bottom = LinearLayout(themedContext).apply { orientation = LinearLayout.HORIZONTAL }
        bottom.addView(KeyboardButton(themedContext).apply {
            text = "ABC"
            textSize = style.textSize.toFloat()
            setOnClickListener { showEmoji(false) }
            layoutParams = LinearLayout.LayoutParams(0, rowHeight, 2f)
        })
        bottom.addView(ImageView(themedContext).apply {
            setBackgroundResource(R.drawable.key_background)
            setImageResource(R.drawable.ic_space_bar)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(4), dp(4), dp(4), dp(4))
            setOnClickListener { keyEvents.onPunctuationKey("32") }
            layoutParams = LinearLayout.LayoutParams(0, rowHeight, 5f)
        })
        bottom.addView(ImageView(themedContext).apply {
            setBackgroundResource(R.drawable.key_background)
            setImageResource(R.drawable.ic_backspace)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(14), dp(14), dp(14), dp(14))
            setOnClickListener { keyEvents.onFunctionKey(Function.BACKSPACE) }
            layoutParams = LinearLayout.LayoutParams(0, rowHeight, 2f)
        })

        panel.addView(tabs, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, rowHeight))
        panel.addView(gridArea)
        panel.addView(bottom, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, rowHeight))
        selectDefaultEmojiTab?.invoke()
        return panel
    }

    private inner class EmojiAdapter : BaseAdapter() {
        var items: List<String> = emptyList()
        override fun getCount() = items.size
        override fun getItem(position: Int): String = items[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val cell = (convertView as? TextView) ?: TextView(themedContext).apply {
                gravity = Gravity.CENTER
                textSize = 24f
                layoutParams = AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (rowHeight * 1.0f).toInt())
            }
            cell.text = items[position]
            return cell
        }
    }

    private companion object {
        const val ONE_HANDED_WIDTH = 0.82f
        const val EMOJI_COLUMNS = 8
    }
}

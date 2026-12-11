/*
 * This file is part of HelaBasa.
 * HelaBasa is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3. See <https://www.gnu.org/licenses/>.
 * Written for HelaBasa.
 */

package helabasa.sinhala.keyboard

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat

/**
 * Builds the rows of the settings page in code: cards, switches, sliders, choices and buttons.
 * Colours and corner shapes come from the `ui_*` resources, so the page follows light and dark mode.
 */
class SettingsUi(private val context: Context) {
    private val density = context.resources.displayMetrics.density

    fun dp(value: Int) = (value * density).toInt()

    fun colour(res: Int) = ResourcesCompat.getColor(context.resources, res, null)

    private val match = ViewGroup.LayoutParams.MATCH_PARENT
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT

    fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    private fun label(text: CharSequence, size: Float, colour: Int, bold: Boolean = false) = TextView(context).apply {
        this.text = text
        textSize = size
        setTextColor(colour)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    // ---- text ----

    fun title(text: CharSequence) = label(text, 34f, colour(R.color.ui_text), bold = true).apply {
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.BOLD)
        setPadding(dp(8), dp(12), dp(8), 0)
    }

    fun subtitle(text: CharSequence) = label(text, 14f, colour(R.color.ui_text_2)).apply {
        setPadding(dp(8), dp(2), dp(8), dp(8))
    }

    fun heading(text: CharSequence) = label(text, 18f, colour(R.color.ui_text), bold = true)

    fun body(text: CharSequence) = label(text, 15f, colour(R.color.ui_text)).apply { setPadding(0, dp(6), 0, 0) }

    /** Small grey explanation under a group of settings. */
    fun note(text: CharSequence) = label(text, 13f, colour(R.color.ui_text_2)).apply {
        tag = NOTE_TAG
        setPadding(dp(16), dp(6), dp(16), dp(10))
    }

    // ---- containers ----

    /** A rounded card holding [rows], with a thin line between them. */
    fun card(vararg rows: View): LinearLayout = column().apply {
        background = context.getDrawable(R.drawable.ui_card)
        setPadding(0, dp(4), 0, dp(4))
        layoutParams = LinearLayout.LayoutParams(match, wrap).apply { bottomMargin = dp(12) }
        rows.forEachIndexed { index, row ->
            if (index > 0 && row.tag != NOTE_TAG) addView(divider())
            addView(row)
        }
    }

    /** A card with padding all round, for free-form content. */
    fun panel(vararg views: View): LinearLayout = column().apply {
        background = context.getDrawable(R.drawable.ui_card)
        setPadding(dp(16), dp(16), dp(16), dp(16))
        layoutParams = LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(16) }
        views.forEach { addView(it) }
    }

    private fun divider() = View(context).apply {
        setBackgroundColor(colour(R.color.ui_border))
        layoutParams = LinearLayout.LayoutParams(match, dp(1)).apply { marginStart = dp(16); marginEnd = dp(16) }
    }

    // ---- rows ----

    /** A row that opens a settings page. */
    fun navRow(title: CharSequence, subtitle: CharSequence, onClick: () -> Unit): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(64)
        setPadding(dp(16), dp(10), dp(16), dp(10))
        isClickable = true
        isFocusable = true
        val ripple = android.util.TypedValue()
        context.theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
        setBackgroundResource(ripple.resourceId)
        addView(column().apply {
            layoutParams = LinearLayout.LayoutParams(0, wrap, 1f)
            addView(label(title, 17f, colour(R.color.ui_text), bold = true))
            addView(label(subtitle, 13f, colour(R.color.ui_text_2)))
        })
        addView(label("›", 26f, colour(R.color.ui_text_2)))
        setOnClickListener { onClick() }
    }

    /** An on/off switch. [onChange] gets the new state and the switch itself, so it can put it back. */
    fun switchRow(text: CharSequence, checked: Boolean, onChange: (Boolean, Switch) -> Unit): Switch =
        Switch(context).apply {
            this.text = text
            textSize = 16f
            setTextColor(colour(R.color.ui_text))
            minHeight = dp(56)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            layoutParams = LinearLayout.LayoutParams(match, wrap)
            isChecked = checked
            setOnCheckedChangeListener { view, state -> onChange(state, view as Switch) }
        }

    /** A drop-down list. [options] is a string-array resource. */
    fun choiceRow(text: CharSequence, options: Int, selected: Int, onSelected: (Int) -> Unit): View = column().apply {
        setPadding(dp(16), dp(12), dp(16), dp(4))
        addView(label(text, 16f, colour(R.color.ui_text)))
        addView(Spinner(context).apply {
            adapter = ArrayAdapter.createFromResource(context, options, android.R.layout.simple_spinner_item)
                .also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
            // Set the starting choice before listening, so setting it does not count as a change.
            setSelection(selected, false)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) = onSelected(position)
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
            layoutParams = LinearLayout.LayoutParams(match, dp(48))
        })
    }

    /** A slider from 0 to [max]. [show] turns the position into the text shown on the right. */
    fun sliderRow(text: CharSequence, max: Int, position: Int, show: (Int) -> String, onChange: (Int) -> Unit): View =
        column().apply {
            setPadding(dp(16), dp(14), dp(16), dp(4))
            val value = label(show(position), 16f, colour(R.color.ui_accent), bold = true)
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(label(text, 16f, colour(R.color.ui_text)).apply { layoutParams = LinearLayout.LayoutParams(0, wrap, 1f) })
                addView(value)
            })
            addView(SeekBar(context).apply {
                this.max = max
                progress = position
                layoutParams = LinearLayout.LayoutParams(match, dp(48))
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                    override fun onStopTrackingTouch(seekBar: SeekBar?) {}
                    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                        value.text = show(progress)
                        onChange(progress)
                    }
                })
            })
        }

    /** A button. A filled one stands out; the plain one is outlined. */
    fun button(text: CharSequence, filled: Boolean = false, onClick: () -> Unit): Button = Button(context).apply {
        this.text = text
        isAllCaps = false
        textSize = 16f
        stateListAnimator = null
        setTextColor(colour(if (filled) R.color.ui_on_accent else R.color.ui_text))
        background = context.getDrawable(if (filled) R.drawable.ui_button_filled else R.drawable.ui_button)
        layoutParams = LinearLayout.LayoutParams(match, dp(52)).apply { setMargins(dp(16), dp(6), dp(16), dp(6)) }
        setOnClickListener { onClick() }
    }

    /** A row of round colour choices; the picked one gets a ring. */
    fun swatchRow(colours: List<Int>, selected: () -> Int, onPick: (Int) -> Unit): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        setPadding(dp(16), dp(8), dp(16), dp(14))
        val rings = mutableListOf<GradientDrawable>()
        fun refresh() = rings.forEachIndexed { index, ring ->
            ring.setStroke(if (index == selected()) dp(3) else 0, colour(R.color.ui_text))
        }
        colours.forEachIndexed { index, res ->
            val disc = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(colour(res))
            }
            rings += disc
            addView(View(context).apply {
                background = disc
                layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(10) }
                setOnClickListener {
                    onPick(index)
                    refresh()
                }
            })
        }
        refresh()
    }

    private companion object {
        const val NOTE_TAG = "note"
    }
}

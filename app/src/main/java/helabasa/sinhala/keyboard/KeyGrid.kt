/*
 * This file is part of HelaBasa.
 * HelaBasa is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3. See <https://www.gnu.org/licenses/>.
 * Written for HelaBasa.
 */

package helabasa.sinhala.keyboard

import android.content.Context
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout

/**
 * The five rows of typing keys, built in code.
 *
 * The property names (`n1`, `lA`, `keyRow3`, `space`, ...) are what the keyboard view and
 * the keyboard service use to reach individual keys. Weights decide how wide each key is:
 * ordinary keys 1, shift and backspace 1.5, the space bar 5, the half-width spacers 0.5.
 */
class KeyGrid(private val context: Context) {

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()

    private fun themeColor(attr: Int): Int {
        val value = TypedValue()
        context.theme.resolveAttribute(attr, value, true)
        return value.data
    }

    private fun slot(weight: Float) = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight)

    /** A text key. [tag] is what is sent to the click listener; it defaults to the label. */
    private fun key(label: String, tag: String = label, weight: Float = 1f, hidden: Boolean = false) =
        KeyboardButton(context).also {
            it.text = label
            it.tag = tag
            it.layoutParams = slot(weight)
            if (hidden) it.visibility = View.GONE
        }

    /** A key drawn as an icon. */
    private fun iconKey(icon: Int?, padding: Int, weight: Float, tag: String? = null) =
        ImageView(context).also {
            it.layoutParams = slot(weight)
            it.background = context.getDrawable(R.drawable.key_background)
            it.setPadding(dp(padding), dp(padding), dp(padding), dp(padding))
            it.scaleType = ImageView.ScaleType.CENTER_INSIDE
            if (icon != null) it.setImageResource(icon)
            if (tag != null) it.tag = tag
        }

    private fun spacer(weight: Float) = View(context).also { it.layoutParams = slot(weight) }

    private fun row() = LinearLayout(context).also {
        it.orientation = LinearLayout.HORIZONTAL
        it.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48))
    }

    // number row
    val n1 = key("1")
    val n2 = key("2")
    val n3 = key("3")
    val n4 = key("4")
    val n5 = key("5")
    val n6 = key("6")
    val n7 = key("7")
    val n8 = key("8")
    val n9 = key("9")
    val n0 = key("0")

    // letters
    val lQ = key("q")
    val lW = key("w")
    val lE = key("e")
    val lR = key("r")
    val lT = key("t")
    val lY = key("y")
    val lU = key("u")
    val lI = key("i")
    val lO = key("o")
    val lP = key("p")
    val lA = key("a")
    val lS = key("s")
    val lD = key("d")
    val lF = key("f")
    val lG = key("g")
    val lH = key("h")
    val lJ = key("j")
    val lK = key("k")
    val lL = key("l")
    val lZ = key("z")
    val lX = key("x")
    val lC = key("c")
    val lV = key("v")
    val lB = key("b")
    val lN = key("n")
    val lM = key("m")

    // the other keys
    val blank1 = spacer(0.5f)
    val blank2 = spacer(0.5f)
    val colonWijesekara = key(";", "59", hidden = true)
    val shift = iconKey(R.drawable.ic_shift, 8, 1.5f)
    val backspace = iconKey(R.drawable.ic_backspace, 14, 1.5f)
    val panel = key("#!", "")
    val lang = key("", "").also { it.setTextColor(themeColor(R.attr.foreground_2)) }
    val symbol1 = key("/", "s1", hidden = true)
    val comma = key(",", "44")
    val space = iconKey(R.drawable.ic_space_bar, 4, 5f, tag = "32")
    val commaWijesekara = key(",", "44", hidden = true)
    val dot = key(".", "46")
    val action = iconKey(null, 4, 1f)

    /** The ten digit keys, and the 26 letter keys by their lower-case letter. */
    val numberKeys = listOf(n1, n2, n3, n4, n5, n6, n7, n8, n9, n0)
    val letterKeys: Map<String, KeyboardButton> = mapOf(
        "a" to lA,
        "b" to lB,
        "c" to lC,
        "d" to lD,
        "e" to lE,
        "f" to lF,
        "g" to lG,
        "h" to lH,
        "i" to lI,
        "j" to lJ,
        "k" to lK,
        "l" to lL,
        "m" to lM,
        "n" to lN,
        "o" to lO,
        "p" to lP,
        "q" to lQ,
        "r" to lR,
        "s" to lS,
        "t" to lT,
        "u" to lU,
        "v" to lV,
        "w" to lW,
        "x" to lX,
        "y" to lY,
        "z" to lZ
    )

    private fun rowOf(vararg views: View) = row().also { r -> views.forEach { r.addView(it) } }

    val keyRow1 = rowOf(n1, n2, n3, n4, n5, n6, n7, n8, n9, n0)
    val keyRow2 = rowOf(lQ, lW, lE, lR, lT, lY, lU, lI, lO, lP)
    val keyRow3 = rowOf(blank1, lA, lS, lD, lF, lG, lH, lJ, lK, lL, colonWijesekara, blank2)
    val keyRow4 = rowOf(shift, lZ, lX, lC, lV, lB, lN, lM, backspace)
    val keyRow5 = rowOf(panel, lang, symbol1, comma, space, commaWijesekara, dot, action)

    /** All five rows, stacked. */
    val root = LinearLayout(context).also {
        it.orientation = LinearLayout.VERTICAL
        it.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        it.setBackgroundColor(themeColor(R.attr.background))
        it.setPadding(dp(2), dp(2), dp(2), dp(8))
        listOf(keyRow1, keyRow2, keyRow3, keyRow4, keyRow5).forEach { row -> it.addView(row) }
    }
}

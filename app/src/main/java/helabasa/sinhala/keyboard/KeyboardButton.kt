/*
 * This file is part of HelaBasa.
 * HelaBasa is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3. See <https://www.gnu.org/licenses/>.
 * Written for HelaBasa.
 */

package helabasa.sinhala.keyboard

import android.content.Context
import android.view.Gravity
import android.widget.TextView

/** One text key. Tapping it calls [clickListener] with the key's tag. */
class KeyboardButton(context: Context) : TextView(context) {

    var clickListener: (tag: String) -> Unit = { }

    init {
        gravity = Gravity.CENTER
        isClickable = true
        background = resources.getDrawable(R.drawable.key_background, context.theme)
        setOnClickListener { clickListener(tag.toString()) }
    }
}

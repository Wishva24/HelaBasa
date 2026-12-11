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

enum class Function { ACTION, SHIFT, LANG, IME, BACKSPACE, PANEL }
enum class KeyboardLayout { ENGLISH, WIJESEKARA, SINGLISH }

/** Two letters shown on the language buttons. */
val KeyboardLayout.shortLabel: String
    get() = when (this) {
        KeyboardLayout.ENGLISH -> "EN"
        KeyboardLayout.WIJESEKARA -> "විජ"
        KeyboardLayout.SINGLISH -> "සිං"
    }

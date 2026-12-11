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

/*
 * Key labels and symbol pages for the three layouts.
 * The Sinhala labels of the Wijesekara layout are taken from the typing engine's own table, so what a key shows is
 * always what it types.
 */

private val wijesekara = SinhalaEngine.wijesekaraTable()
private val letters = ('a'..'z').map { it.toString() }

/** Symbol page (the "#!" key). */
val symbolsMap: Map<String, String> = mapOf(
    "q" to "_",
    "w" to "\\",
    "e" to "|",
    "r" to "=",
    "t" to "[",
    "y" to "]",
    "u" to "<",
    "i" to ">",
    "o" to "{",
    "p" to "}",
    "a" to "@",
    "s" to "#",
    "d" to "^",
    "f" to "%",
    "g" to "&",
    "h" to "-",
    "j" to "+",
    "k" to "(",
    "l" to ")",
    "z" to "*",
    "x" to "\"",
    "c" to "'",
    "v" to ":",
    "b" to ";",
    "n" to "!",
    "m" to "?",
    "s1" to "/"
)

/** Symbol page with shift. */
val symbolsMapShifted: Map<String, String> = mapOf(
    "q" to "~",
    "w" to "`",
    "e" to "\u221A",
    "r" to "\u03C0",
    "t" to "\u00F7",
    "y" to "\u00D7",
    "u" to "\u00B6",
    "i" to "\u2206",
    "o" to "\u20AC",
    "p" to "\u00A5",
    "a" to "$",
    "s" to "\u00A3",
    "d" to "\u00A2",
    "f" to "\u00B0",
    "g" to "\u00A9",
    "h" to "\u00AE",
    "j" to "\u2122",
    "k" to "\u2105",
    "l" to "\u00B1",
    "z" to "\u2022",
    "x" to "\u1F16D",
    "c" to "\u1F10D",
    "v" to "\u1F16F",
    "b" to "\u1F10E",
    "n" to "\u1F10F",
    "m" to "\u229C",
    "s1" to "/"
)

val keyLabelsLettersEnglish: Map<String, String> = letters.associateWith { it }
val keyLabelsLettersEnglishShifted: Map<String, String> = letters.associateWith { it.uppercase() }

val keyLabelsLettersWijesekara: Map<String, String> = letters.associateWith { wijesekara[it] ?: it }
val keyLabelsLettersWijesekaraShifted: Map<String, String> = letters.associateWith { wijesekara[it.uppercase()] ?: it.uppercase() }

val keyLabelsNumbers: Map<String, String> = ('0'..'9').map { it.toString() }.associateWith { it }
val keyLabelsNumbersWijesekara: Map<String, String> = ('0'..'9').map { it.toString() }.associateWith { wijesekara[it] ?: it }

val keyLabelsSpecialEnglish: Map<String, String> = mapOf("," to ",", "." to ".")
val keyLabelsSpecialWijesekara: Map<String, String> = mapOf(";" to ";", "," to ",", "." to ".")
val keyLabelsSpecialWijesekaraShifted: Map<String, String> = mapOf(";" to ":", "," to "<", "." to ">")
val keyLabelsSpecialWijesekaraSinhala: Map<String, String> =
    mapOf(";" to wijesekara.getValue(";"), "," to wijesekara.getValue(","), "." to wijesekara.getValue("."))
val keyLabelsSpecialWijesekaraSinhalaShifted: Map<String, String> =
    mapOf(";" to wijesekara.getValue(":"), "," to wijesekara.getValue("<"), "." to wijesekara.getValue(">"))

/** Help list for the Wijesekara layout: the key, then what it types. */
val helpMapWijesekara: List<Pair<String, String>> = wijesekara.entries.map { it.key to it.value }

/** Help list for Singlish: what appears, then what to type. */
val helpMapSinglish: List<Pair<String, String>> = SinhalaEngine.SINGLISH_HELP.map { it[0] to it[1] }

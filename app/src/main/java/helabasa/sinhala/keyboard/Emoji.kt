/*
 * This file is part of HelaBasa.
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

import android.content.Context
import android.graphics.Paint
import androidx.core.graphics.PaintCompat
import java.util.Locale

class EmojiItem(val emoji: String, val category: Int, val searchText: String)

/**
 * Emoji list for the emoji panel and its search.
 *
 * The list (assets/emoji.tsv, made by tools/gen_emoji.py) holds the full Unicode emoji set in the standard order (people with their ZWJ sequences, flags and so on), with names and keywords.
 * Anything the phone's emoji font cannot
 * draw is left out, so newer emoji only appear on phones that can show them.
 *
 * What you search for is never kept. Picked emoji are remembered only in [RecentEmoji], which you can turn off.
 */
object EmojiData {
    /** Categories from the list: smileys and people, nature, food, places, activities, objects, symbols, flags. */
    const val CATEGORY_COUNT = 8

    private var items: List<EmojiItem>? = null

    @Synchronized
    private fun load(context: Context): List<EmojiItem> {
        items?.let { return it }
        val paint = Paint()
        val loaded = ArrayList<EmojiItem>(1700)
        try {
            context.assets.open("emoji.tsv").bufferedReader().useLines { lines ->
                for (line in lines) {
                    val parts = line.split('\t')
                    if (parts.size < 3) continue
                    val emoji = parts[0]
                    if (PaintCompat.hasGlyph(paint, emoji)) loaded.add(EmojiItem(emoji, parts[1].toInt(), parts[2]))
                }
            }
        } catch (e: Exception) {
            // missing or unreadable list: the panel will just be empty
        }
        items = loaded
        return loaded
    }

    fun inCategory(context: Context, category: Int): List<String> =
        load(context).filter { it.category == category }.map { it.emoji }

    /** Every word you type must start a word of the emoji's name or keywords. Best matches first. */
    fun search(context: Context, query: String, limit: Int = 60): List<String> {
        val words = query.lowercase(Locale.ROOT).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return load(context).mapNotNull { item ->
            val itemWords = item.searchText.split(' ')
            var score = 0
            for (word in words) {
                score += when {
                    itemWords.any { it == word } -> 2
                    itemWords.any { it.startsWith(word) } -> 1
                    else -> return@mapNotNull null
                }
            }
            Pair(score, item.emoji)
        }.sortedByDescending { it.first }.take(limit).map { it.second }
    }
}

/**
 * The emoji you used last, newest first, for the "recent" tab.
 * Only the emoji symbols are stored (never anything else you type), in private app storage on the phone.
 * Switching the setting off erases the list.
 */
class RecentEmoji(private val prefs: Prefs) {
    private val list = mutableListOf<String>()

    init {
        try {
            val saved = org.json.JSONArray(prefs.recentEmojiList)
            for (i in 0 until saved.length()) list.add(saved.getString(i))
        } catch (e: Exception) {
            // nothing saved
        }
    }

    fun all(): List<String> = if (prefs.recentEmoji) list.toList() else emptyList()

    fun add(emoji: String) {
        if (!prefs.recentEmoji) return
        list.remove(emoji)
        list.add(0, emoji)
        while (list.size > MAX) list.removeAt(list.lastIndex)
        save()
    }

    fun clear() {
        if (list.isEmpty()) return
        list.clear()
        save()
    }

    private fun save() {
        prefs.recentEmojiList = org.json.JSONArray(list).toString()
    }

    private companion object {
        const val MAX = 32
    }
}

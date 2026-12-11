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

import org.json.JSONArray

class Clip(val text: String, var pinned: Boolean = false)

/**
 * Clipboard history.
 *
 * Copied text lives in memory only and is gone when the keyboard process ends. Only clips the user
 * pins are written to private app storage, so they survive restarts. Used from the main thread only.
 */
class ClipStore(private val prefs: Prefs) {
    private val items = mutableListOf<Clip>() // newest first

    init {
        try {
            val saved = JSONArray(prefs.pinnedClips)
            for (i in 0 until saved.length()) items.add(Clip(saved.getString(i), true))
        } catch (e: Exception) {
            // nothing saved, or unreadable: start empty
        }
    }

    /** Pinned clips first, then the rest, each group newest first. */
    fun sorted(): List<Clip> = items.filter { it.pinned } + items.filter { !it.pinned }

    fun add(text: String) {
        if (text.isBlank() || text.length > MAX_LENGTH) return
        val existing = items.firstOrNull { it.text == text }
        if (existing != null) {
            items.remove(existing)
            items.add(0, existing)
        } else {
            items.add(0, Clip(text))
            trim()
        }
    }

    fun togglePin(clip: Clip) {
        clip.pinned = !clip.pinned
        save()
        trim()
    }

    fun delete(clip: Clip) {
        items.remove(clip)
        if (clip.pinned) save()
    }

    fun clearUnpinned() {
        items.removeAll { !it.pinned }
    }

    private fun trim() {
        while (items.count { !it.pinned } > MAX_UNPINNED) items.remove(items.last { !it.pinned })
    }

    private fun save() {
        prefs.pinnedClips = JSONArray(items.filter { it.pinned }.map { it.text }).toString()
    }

    private companion object {
        const val MAX_UNPINNED = 20
        const val MAX_LENGTH = 5000
    }
}

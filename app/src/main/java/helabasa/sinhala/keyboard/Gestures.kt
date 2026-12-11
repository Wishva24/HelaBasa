/*
 * This file is part of HelaBasa.
 * HelaBasa is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3. See <https://www.gnu.org/licenses/>.
 * Written for HelaBasa.
 */

package helabasa.sinhala.keyboard

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import kotlin.math.abs

/**
 * Sideways swipes on the keys.
 *
 * A swipe on the upper rows erases text (left) or gives it back (right); a swipe on the
 * bottom row moves the cursor. Each time the finger travels [stepPx] a step is reported.
 * A second finger cancels the whole gesture until every finger is lifted.
 */
class SwipeGestures(
    private val stepPx: Int,
    private val eraseEnabled: Boolean,
    private val cursorEnabled: Boolean,
    private val events: KeyboardView.SwipeEvents
) {
    enum class Zone { OUTSIDE, ERASE_AREA, CURSOR_AREA }

    private enum class Mode { NONE, ERASE, CURSOR }

    private var mode = Mode.NONE
    private var downX = 0f
    private var anchorX = 0f
    private var secondFinger = false

    val enabled get() = eraseEnabled || cursorEnabled

    /** Looks at every touch before the keys do. Returns true once a swipe has begun and should take the touch over. */
    fun intercept(event: MotionEvent, zoneAt: (Float) -> Zone): Boolean {
        if (!enabled) return false
        if (event.pointerCount > 1) secondFinger = true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                mode = Mode.NONE
                downX = event.x
                anchorX = event.x
            }

            MotionEvent.ACTION_MOVE -> if (!secondFinger) {
                val moved = downX - event.x
                when (zoneAt(event.y)) {
                    Zone.OUTSIDE -> return false
                    Zone.ERASE_AREA -> if (eraseEnabled && moved > stepPx) mode = Mode.ERASE
                    Zone.CURSOR_AREA -> if (cursorEnabled && abs(moved) > stepPx) mode = Mode.CURSOR
                }
                return mode != Mode.NONE
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (event.pointerCount == 1) secondFinger = false
        }
        return false
    }

    /** Receives the touch after a swipe has taken it over. */
    fun touch(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val travelled = anchorX - event.x
                if (abs(travelled) > stepPx) {
                    val left = travelled > 0
                    when (mode) {
                        Mode.ERASE -> if (left) events.onEraseStep() else events.onEraseBack()
                        Mode.CURSOR -> if (left) events.onCursorLeft() else events.onCursorRight()
                        Mode.NONE -> {}
                    }
                    anchorX = event.x
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                events.onEraseEnd()
                mode = Mode.NONE
                if (event.pointerCount == 1) secondFinger = false
                return false
            }
        }
        return true
    }
}

/**
 * Runs [action] again and again while a key is held, faster the longer it is held.
 * Everything happens on the main thread.
 */
class KeyRepeater(private val action: () -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private var startedAt = 0L
    private var running = false

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            action()
            handler.postDelayed(this, delayFor(SystemClock.uptimeMillis() - startedAt))
        }
    }

    fun start() {
        stop()
        running = true
        startedAt = SystemClock.uptimeMillis()
        handler.postDelayed(tick, delayFor(0))
    }

    fun stop() {
        running = false
        handler.removeCallbacks(tick)
    }

    /** Pause before the next repeat, given how long the key has been held (milliseconds). */
    private fun delayFor(held: Long) = when {
        held > 5000 -> 4L
        held > 4000 -> 8L
        held > 3000 -> 16L
        held > 2000 -> 32L
        held > 1000 -> 64L
        held > 500 -> 128L
        else -> 500L
    }
}

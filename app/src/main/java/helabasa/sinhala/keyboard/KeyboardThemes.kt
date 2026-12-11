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
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import java.io.File

/** A keyboard background that fades from [top] to [bottom]. [darkText] is true when the letters should be dark. */
class ThemePreset(val top: Int, val bottom: Int, val darkText: Boolean)

/**
 * Colour and gradient themes for the whole keyboard. Theme 0 is the standard look (light / dark / black above),
 * 1..N are the presets below and [CUSTOM] uses two colours chosen by the user.
 */
object KeyboardThemes {
    private fun p(top: Long, bottom: Long, darkText: Boolean) = ThemePreset(top.toInt(), bottom.toInt(), darkText)

    private val presets = listOf(
        p(0xFF0F2027, 0xFF2C5364, false), // ocean
        p(0xFFF2994A, 0xFFEB5757, false), // sunset
        p(0xFF134E5E, 0xFF3C8D5A, false), // forest
        p(0xFF41295A, 0xFF2F0743, false), // royal purple
        p(0xFFFFDEE9, 0xFFB5FFFC, true),  // rose
        p(0xFFD4FC79, 0xFF96E6A1, true),  // mint
        p(0xFF0F0C29, 0xFF302B63, false), // midnight
        p(0xFF89F7FE, 0xFF66A6FF, true),  // sky
        p(0xFFFBC2EB, 0xFFA6C1EE, true),  // candy
        p(0xFF8E0E00, 0xFF1F1C18, false), // fire
        p(0xFFE0C3FC, 0xFF8EC5FC, true),  // lavender
        p(0xFF232526, 0xFF414345, false)  // slate
    )

    val PRESET_COUNT = presets.size
    val CUSTOM = presets.size + 1

    const val DEFAULT_CUSTOM_TOP = 0xFF283E51.toInt()
    const val DEFAULT_CUSTOM_BOTTOM = 0xFF4B79A1.toInt()

    /** The theme to draw, or null for the standard look. */
    fun resolve(prefs: Prefs): ThemePreset? {
        val theme = prefs.keyboardTheme
        return when {
            theme <= 0 -> null
            theme <= presets.size -> presets[theme - 1]
            else -> {
                val top = prefs.customColorTop or 0xFF000000.toInt()
                val bottom = prefs.customColorBottom or 0xFF000000.toInt()
                ThemePreset(top, bottom, brightness(top, bottom) > 0.58f)
            }
        }
    }

    /** Average brightness (0..1) of two colours, used to choose between dark and light letters. */
    fun brightness(a: Int, b: Int): Float {
        fun lum(c: Int) = (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f
        return (lum(a) + lum(b)) / 2f
    }
}

/**
 * A picture the user picked as the keyboard background. A reduced copy is kept in the app's private storage, so no
 * storage permission is needed and the picture never leaves the phone. Removing it deletes the copy.
 */
object BackgroundImage {
    private const val MAX_SIDE = 1600

    private fun file(context: Context) = File(context.filesDir, "keyboard_background.jpg")

    fun exists(context: Context) = file(context).exists()

    /** Changes whenever the picture changes, so the keyboard knows to redraw. 0 when there is none. */
    fun stamp(context: Context): Long = file(context).let { if (it.exists()) it.lastModified() else 0L }

    fun load(context: Context): Bitmap? = try {
        if (exists(context)) BitmapFactory.decodeFile(file(context).path) else null
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }

    fun remove(context: Context) {
        file(context).delete()
    }

    /** Reads the picture at [uri], shrinks it, turns it upright and stores it. Returns false if it could not be read. */
    fun save(context: Context, uri: Uri): Boolean = try {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        if (decoded == null) {
            false
        } else {
            val degrees = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N)
                resolver.openInputStream(uri)?.use { readRotation(it) } ?: 0 else 0
            val upright = if (degrees != 0)
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)
            else decoded
            file(context).outputStream().use { upright.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            true
        }
    } catch (e: Exception) {
        false
    } catch (e: OutOfMemoryError) {
        false
    }

    private fun readRotation(input: java.io.InputStream): Int =
        when (android.media.ExifInterface(input).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
}

/** Draws [bitmap] filling the whole area (centre-cropped), darkened by [dimPercent] so the keys stay readable. */
class ImageBackgroundDrawable(private val bitmap: Bitmap, dimPercent: Int) : Drawable() {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dimPaint = Paint().apply { color = Color.argb((dimPercent.coerceIn(0, 100) * 255) / 100, 0, 0, 0) }

    override fun draw(canvas: Canvas) {
        val area = bounds
        if (area.isEmpty || bitmap.width == 0 || bitmap.height == 0) return
        val scale = maxOf(area.width().toFloat() / bitmap.width, area.height().toFloat() / bitmap.height)
        val dx = (area.width() - bitmap.width * scale) / 2f
        val dy = (area.height() - bitmap.height * scale) / 2f
        canvas.save()
        canvas.clipRect(area)
        canvas.translate(area.left + dx, area.top + dy)
        canvas.scale(scale, scale)
        canvas.drawBitmap(bitmap, 0f, 0f, paint)
        canvas.restore()
        canvas.drawRect(area, dimPaint)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity() = PixelFormat.OPAQUE
}

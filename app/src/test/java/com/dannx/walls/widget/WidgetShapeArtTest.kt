package com.dannx.walls.widget

import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.LayoutInflater
import android.widget.ImageView
import com.dannx.walls.R
import com.dannx.walls.data.WidgetShape
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Buen test: detectó la regresión de renderizado/recorte del widget en main
 * (CI run 50693159915). Se conserva completo.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetShapeArtTest {

    @Test
    fun `tall widget bitmap stays under the binder byte budget`() {
        // Widget ~383x282 dp a densidad 1.75: el tamaño que rompía el
        // presupuesto viejo de 850 KB.
        val (w, h) = WidgetShapeArt.sizePx(383f, 282f, 1.75f)
        assertTrue("Expected capped width, got $w", w <= 640)
        assertTrue("Expected capped height, got $h", h <= 640)
        assertTrue("Bitmap too large: ${w.toLong() * h * 4} bytes", w.toLong() * h * 4 <= 600_000L)
    }

    @Test
    fun `render bakes title and respects the budget`() {
        val widthDp = 383f
        val (w, h) = WidgetShapeArt.sizePx(widthDp, 282f, 1.75f)
        val bitmap = WidgetShapeArt.render(
            shape = WidgetShape.ROUNDED,
            widthPx = w,
            heightPx = h,
            base = null,
            title = "Fondo del día",
            density = w / widthDp,
        )
        assertEquals(w, bitmap.width)
        assertEquals(h, bitmap.height)
        assertTrue(bitmap.width.toLong() * bitmap.height * 4 <= 600_000L)
        assertTrue(Color.alpha(bitmap.getPixel(w / 2, h / 2)) > 200)

        var bright = 0
        for (y in (h * 3) / 4 until h) {
            for (x in 0 until (w * 3) / 4) {
                val color = bitmap.getPixel(x, y)
                if (Color.red(color) > 180 && Color.green(color) > 180 && Color.blue(color) > 180) {
                    bright++
                }
            }
        }
        assertTrue("Expected white title pixels, got $bright", bright > 20)
    }

    @Test
    fun `widget size uses the current orientation options`() {
        val options = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 383)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 520)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 200)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 282)
        }
        assertEquals(383 to 282, currentWidgetSizeDp(options, portrait = true))
        assertEquals(520 to 200, currentWidgetSizeDp(options, portrait = false))
    }

    @Test
    fun `widget size falls back when options are missing`() {
        val onlyMin = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
        }
        assertEquals(250 to 110, currentWidgetSizeDp(onlyMin, portrait = true))
        assertEquals(250 to 110, currentWidgetSizeDp(onlyMin, portrait = false))
        assertEquals(180 to 110, currentWidgetSizeDp(Bundle(), portrait = true))
    }

    @Test
    fun `scrim keeps the title readable over a white photo`() {
        val widthDp = 383f
        val (w, h) = WidgetShapeArt.sizePx(widthDp, 282f, 1.75f)
        val white = android.graphics.Bitmap.createBitmap(
            4, 4, android.graphics.Bitmap.Config.ARGB_8888,
        ).apply { eraseColor(Color.WHITE) }
        val bitmap = WidgetShapeArt.render(
            shape = WidgetShape.ROUNDED,
            widthPx = w,
            heightPx = h,
            base = white,
            title = "Fondo del día",
            density = w / widthDp,
        )
        // Lejos del texto, la foto blanca queda oscurecida por el velo.
        val scrimmed = bitmap.getPixel(w * 3 / 4, h - 6)
        assertTrue("Bottom should be darkened, got $scrimmed", Color.red(scrimmed) < 120)
        assertTrue(Color.alpha(bitmap.getPixel(w / 2, h / 2)) > 200)
    }

    @Test
    fun `widget layout never stretches the bitmap`() {
        val root = LayoutInflater.from(RuntimeEnvironment.getApplication())
            .inflate(R.layout.widget_daily, null)
        val image = root.findViewById<ImageView>(R.id.widget_image)
        assertEquals(ImageView.ScaleType.CENTER_CROP, image.scaleType)
    }

    @Test
    fun `sizePx keeps the requested aspect ratio`() {
        val sizes = listOf(383f to 282f, 746f to 124f, 250f to 500f)
        for ((widthDp, heightDp) in sizes) {
            val (w, h) = WidgetShapeArt.sizePx(widthDp, heightDp, 1.75f)
            val expected = widthDp / heightDp
            val actual = w.toFloat() / h.toFloat()
            assertTrue(
                "Aspect drifted for ${widthDp}x$heightDp -> ${w}x$h",
                abs(actual - expected) / expected < 0.02f,
            )
        }
    }

    @Test
    fun `render center crops the photo instead of distorting it`() {
        // Cuadrado rojo de 20x20 en una base 60x60; al recortar a 2:1 y
        // escalar a 200x100 debe seguir siendo cuadrado (~67x67), no 67x33.
        val base = Bitmap.createBitmap(60, 60, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.BLACK)
            val paint = Paint().apply { color = Color.RED }
            Canvas(this).drawRect(20f, 20f, 40f, 40f, paint)
        }
        val bitmap = WidgetShapeArt.render(
            shape = WidgetShape.ROUNDED,
            widthPx = 200,
            heightPx = 100,
            base = base,
            title = "",
            density = 1f,
        )
        assertTrue(Color.red(bitmap.getPixel(100, 25)) > 100)
        assertTrue(Color.red(bitmap.getPixel(100, 75)) > 30)
        assertTrue(Color.red(bitmap.getPixel(100, 93)) < 20)
        assertTrue(Color.red(bitmap.getPixel(50, 50)) < 20)
        assertTrue(Color.red(bitmap.getPixel(150, 50)) < 20)
    }

    @Test
    fun `non rounded shape clips corners`() {
        val (w, h) = WidgetShapeArt.sizePx(250f, 112f, 1.75f)
        val bitmap = WidgetShapeArt.render(
            shape = WidgetShape.CIRCLE,
            widthPx = w,
            heightPx = h,
            base = null,
            title = "Hoy",
            density = w / 250f,
        )
        assertTrue(Color.alpha(bitmap.getPixel(0, 0)) < 32)
        assertTrue(Color.alpha(bitmap.getPixel(w / 2, h / 2)) > 200)
    }
}

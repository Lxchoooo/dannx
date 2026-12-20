@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.dannx.walls.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import com.dannx.walls.data.WidgetShape
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Dibuja el widget como una silueta M3 Expressive con la foto recortada, el
 * velo inferior y el título ya horneados en el bitmap. RemoteViews no recorta
 * por forma ni compone degradados sobre una imagen, así que todo se resuelve
 * acá antes de entregar el bitmap al launcher.
 */
internal object WidgetShapeArt {
    private const val MAX_SIDE_PX = 640
    private const val MAX_BYTES = 600_000

    private fun WidgetShape.polygon(): RoundedPolygon? = when (this) {
        WidgetShape.ROUNDED -> null
        WidgetShape.CIRCLE -> MaterialShapes.Circle
        WidgetShape.COOKIE_4 -> MaterialShapes.Cookie4Sided
        WidgetShape.COOKIE_9 -> MaterialShapes.Cookie9Sided
        WidgetShape.COOKIE_12 -> MaterialShapes.Cookie12Sided
        WidgetShape.CLOVER_4 -> MaterialShapes.Clover4Leaf
        WidgetShape.FLOWER -> MaterialShapes.Flower
        WidgetShape.SUNNY -> MaterialShapes.Sunny
        WidgetShape.GEM -> MaterialShapes.Gem
    }

    /** Contorno de la silueta dentro del rectángulo de [w]×[h] píxeles. */
    fun shapePath(shape: WidgetShape, w: Float, h: Float): Path {
        val polygon = shape.polygon()
        if (polygon == null) {
            val radius = min(w, h) * 0.22f
            return Path().apply {
                addRoundRect(RectF(0f, 0f, w, h), radius, radius, Path.Direction.CW)
            }
        }
        val path = polygon.toPath(Path())
        val bounds = RectF()
        @Suppress("DEPRECATION")
        path.computeBounds(bounds, true)
        if (bounds.width() > 0f && bounds.height() > 0f) {
            val matrix = Matrix()
            matrix.setRectToRect(
                bounds,
                RectF(0f, 0f, w, h),
                Matrix.ScaleToFit.CENTER,
            )
            path.transform(matrix)
        }
        return path
    }

    /**
     * [base] es la foto ya descargada y recortada; si falta se usa un degradado
     * de [gradient]. [density] convierte el margen y el título a píxeles.
     */
    fun render(
        shape: WidgetShape,
        widthPx: Int,
        heightPx: Int,
        base: Bitmap?,
        title: String,
        density: Float,
        gradient: IntArray = intArrayOf(0xFF4A5A68.toInt(), 0xFF1C2229.toInt()),
        titleColor: Int = android.graphics.Color.WHITE,
        titleTypeface: Typeface? = null,
    ): Bitmap {
        val w = widthPx.coerceAtLeast(8)
        val h = heightPx.coerceAtLeast(8)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val path = shapePath(shape, w.toFloat(), h.toFloat())
        canvas.save()
        canvas.clipPath(path)

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        if (base != null && base.width > 0 && base.height > 0) {
            val scale = max(w / base.width.toFloat(), h / base.height.toFloat())
            val dw = base.width * scale
            val dh = base.height * scale
            val dst = RectF((w - dw) / 2f, (h - dh) / 2f, (w + dw) / 2f, (h + dh) / 2f)
            canvas.drawBitmap(
                base,
                Rect(0, 0, base.width, base.height),
                dst,
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
            )
        } else {
            fill.shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                gradient, null, Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), fill)
        }

        // Velo inferior en tres tramos: el título blanco necesita 4.5:1
        // también sobre fotos claras, cosa que un único 60 % no garantizaba
        // a la altura del texto.
        val scrimTop = h * 0.38f
        fill.shader = LinearGradient(
            0f, scrimTop, 0f, h.toFloat(),
            intArrayOf(0x00000000, 0x99000000.toInt(), 0xE6000000.toInt()),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, scrimTop, w.toFloat(), h.toFloat(), fill)

        if (title.isNotBlank()) {
            val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = titleColor
                typeface = titleTypeface ?: Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val rounded = shape == WidgetShape.ROUNDED
            val margin = 14f * density
            val side = min(w, h).toFloat()
            // Las formas que no son rectángulo dejan aire a los costados: el
            // título se centra y se acota al ancho útil de la silueta.
            val maxText = if (rounded) w - margin * 2f else side * 0.62f
            var textSize = 13f * density
            text.textSize = textSize
            val measured = text.measureText(title)
            if (measured > maxText && measured > 0f) {
                textSize = (textSize * maxText / measured).coerceAtLeast(9f * density)
                text.textSize = textSize
            }
            val fitted = TextUtils.ellipsize(title, text, maxText, TextUtils.TruncateAt.END)
            val baseline = if (rounded) {
                h - margin
            } else {
                val shapeBottom = (h + side) / 2f
                shapeBottom - side * 0.20f
            }
            text.textAlign = if (rounded) Paint.Align.LEFT else Paint.Align.CENTER
            val x = if (rounded) margin else w / 2f
            canvas.drawText(fitted.toString(), x, baseline, text)
        }
        canvas.restore()
        return out
    }

    /**
     * Píxeles del bitmap para un widget del tamaño recibido: acota el lado
     * mayor y el total de bytes para no acercarse al límite de transacción de
     * Binder (~1 MB). Si el widget es grande, el bitmap se achica y el texto
     * se dibuja con una densidad acorde (ver [render]).
     */
    fun sizePx(widthDp: Float, heightDp: Float, density: Float): Pair<Int, Int> {
        val rawW = (widthDp * density).roundToInt().coerceAtLeast(8)
        val rawH = (heightDp * density).roundToInt().coerceAtLeast(8)
        val sideScale = MAX_SIDE_PX.toFloat() / max(rawW, rawH)
        val byteScale = sqrt(MAX_BYTES.toDouble() / (rawW.toLong() * rawH * 4)).toFloat()
        val scale = minOf(1f, sideScale, byteScale)
        // floor y no round: redondear para arriba en ambos ejes puede pasarse
        // unos cientos de bytes del presupuesto.
        return floor(rawW * scale).toInt().coerceAtLeast(8) to
            floor(rawH * scale).toInt().coerceAtLeast(8)
    }
}

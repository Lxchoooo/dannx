package com.dannx.walls.ui.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dannx.walls.data.WallpaperColor
import com.dannx.walls.data.placeholderHex
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * El color que se guarda al aplicar sale del bitmap final ya renderizado, no
 * de la preview ni de la miniatura sin filtros.
 */
@RunWith(AndroidJUnit4::class)
class EditorImageColorTest {
    @Test
    fun finalRenderColorComesFromEditedBitmap() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "editor-color-${System.nanoTime()}.png")
        val source = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        Canvas(source).drawColor(Color.rgb(48, 96, 208))
        file.outputStream().use { source.compress(Bitmap.CompressFormat.PNG, 100, it) }
        source.recycle()
        try {
            val original = EditorImage.renderFinal(file, 32, 32, EditorSettings())
            val originalColor = EditorImage.dominantColorHex(original)
            original.recycle()

            val edited = EditorImage.renderFinal(
                file = file,
                targetWidth = 32,
                targetHeight = 32,
                settings = EditorSettings(filterId = "mono", filterIntensity = 1f),
            )
            val editedColor = EditorImage.dominantColorHex(edited)
            edited.recycle()

            assertEquals(WallpaperColor.BLUE.placeholderHex(), originalColor)
            assertEquals(WallpaperColor.GRAY.placeholderHex(), editedColor)
            assertNotEquals(originalColor, editedColor)
        } finally {
            file.delete()
        }
    }
}

package com.dannx.walls.ui.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilExactlyOneExists
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.dannx.walls.R
import com.dannx.walls.data.Wallpaper
import com.dannx.walls.ui.theme.DannXTheme
import com.dannx.walls.util.LoopbackImageServer
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Apertura del editor contra un servidor en loopback: la pantalla carga la
 * imagen, muestra sus controles y el botón de volver cierra sin aplicar.
 * El flujo completo de aplicar desde el editor queda para una pasada
 * posterior con un destino controlado.
 */
@RunWith(AndroidJUnit4::class)
class WallpaperEditorTest {

    @get:Rule
    val rule = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun editorLoadsImageAndBackClosesWithoutApplying() {
        val server = LoopbackImageServer(pngBytes(width = 64, height = 96))
        val closed = AtomicBoolean(false)
        val applied = AtomicReference<String?>(null)
        try {
            rule.setContent {
                DannXTheme(darkTheme = false) {
                    WallpaperEditorScreen(
                        wallpaper = Wallpaper(
                            id = "editor-1",
                            title = "Editor test",
                            category = "Test",
                            imageUrl = server.url(),
                        ),
                        onBack = { closed.set(true) },
                        onApplied = { applied.set(it.name) },
                        onAppliedLive = {},
                    )
                }
            }

            val applyText = context.getString(R.string.action_apply)
            rule.waitUntilExactlyOneExists(hasText(applyText), TIMEOUT_MS)
            rule.onNodeWithText(applyText).assertIsDisplayed()
            rule.onNodeWithContentDescription(context.getString(R.string.action_back))
                .assertIsDisplayed()
                .performClick()

            rule.waitUntil(timeoutMillis = TIMEOUT_MS) { closed.get() }
            assertTrue(closed.get())
            assertFalse(applied.get() != null)
        } finally {
            server.stop()
        }
    }

    private fun pngBytes(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(30, 60, 120))
        canvas.drawRect(
            0f,
            0f,
            width / 2f,
            height.toFloat(),
            Paint().apply { color = Color.rgb(210, 80, 60) },
        )
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        bitmap.recycle()
        return output.toByteArray()
    }

    private companion object {
        const val TIMEOUT_MS = 15_000L
    }
}

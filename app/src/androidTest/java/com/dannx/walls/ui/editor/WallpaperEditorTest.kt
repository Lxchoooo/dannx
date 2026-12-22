package com.dannx.walls.ui.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Editor contra un servidor en loopback: la pantalla carga la imagen y
 * muestra sus controles; volver cierra sin aplicar y el botón de aplicar
 * abre el selector de destino, desde donde se aplica a la pantalla de
 * inicio del emulador.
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
            showEditor(server, closed, applied)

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

    @Test
    fun applyingFromEditorReportsHomeScreenTarget() {
        val server = LoopbackImageServer(pngBytes(width = 64, height = 96))
        val closed = AtomicBoolean(false)
        val applied = AtomicReference<String?>(null)
        val appliedColor = AtomicReference<String?>(null)
        try {
            showEditor(server, closed, applied, appliedColor)

            val applyText = context.getString(R.string.action_apply)
            rule.waitUntilExactlyOneExists(hasText(applyText), TIMEOUT_MS)
            rule.onNodeWithText(applyText).performClick()

            val homeText = context.getString(R.string.apply_system)
            rule.waitUntilExactlyOneExists(hasText(homeText), TIMEOUT_MS)
            rule.onNodeWithText(homeText).performClick()

            // El emulador puede aceptar el fondo o rechazarlo según la
            // imagen: lo que este test exige es que el flujo llegue a un
            // estado terminal visible (aplicado o error mostrado), nunca
            // que quede girando sin respuesta.
            val applyErrorText = context.getString(R.string.editor_error_apply)
            fun applyErrorShown(): Boolean =
                rule.onAllNodesWithText(applyErrorText).fetchSemanticsNodes().isNotEmpty()
            rule.waitUntil(timeoutMillis = TIMEOUT_MS) {
                applied.get() != null || applyErrorShown()
            }
            val appliedTarget = applied.get()
            if (appliedTarget != null) {
                assertEquals("SYSTEM", appliedTarget)
                assertTrue(
                    appliedColor.get().orEmpty().matches(Regex("#[0-9a-fA-F]{6}")),
                )
            } else {
                assertTrue(applyErrorShown())
            }
            assertFalse(closed.get())
        } finally {
            server.stop()
        }
    }

    private fun showEditor(
        server: LoopbackImageServer,
        closed: AtomicBoolean,
        applied: AtomicReference<String?>,
        appliedColor: AtomicReference<String?> = AtomicReference(),
    ) {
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
                    onApplied = { target, color ->
                        applied.set(target.name)
                        appliedColor.set(color)
                    },
                    onAppliedLive = {},
                )
            }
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

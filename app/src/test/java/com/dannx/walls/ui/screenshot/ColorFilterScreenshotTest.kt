package com.dannx.walls.ui.screenshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dannx.walls.data.WallpaperColor
import com.dannx.walls.ui.components.ColorFilterTray
import org.junit.Test
import org.robolectric.annotation.Config

/**
 * La bandeja de colores bajo el buscador: sin selección, con un color activo
 * y con «Colores parecidos» mientras se analizan las miniaturas. Se captura
 * en claro y oscuro, y en español con la etiqueta más larga («Blanco o gris»).
 */
@Config(qualifiers = "en-w411dp-h891dp-420dpi")
class ColorFilterScreenshotTest : ColorFilterScreenshotBase() {
    @Test
    fun `tray without selection`() = tray("color_tray_en")

    @Test
    fun `tray without selection dark`() = tray("color_tray_dark_en", darkTheme = true)

    @Test
    fun `tray with a selected color`() = tray(
        "color_tray_selected_en",
        selected = WallpaperColor.BLUE,
    )

    @Test
    fun `tray with a selected color dark`() = tray(
        "color_tray_selected_dark_en",
        darkTheme = true,
        selected = WallpaperColor.BLUE,
    )

    @Test
    fun `tray with similar colors and analysis`() = tray(
        "color_tray_similar_en",
        selected = WallpaperColor.GREEN,
        similar = true,
        analyzing = true,
    )

    @Test
    fun `tray with the last color selected`() = tray(
        "color_tray_last_selected_en",
        selected = WallpaperColor.GRAY,
    )

    @Test
    fun `tray with similar colors and analysis dark`() = tray(
        "color_tray_similar_dark_en",
        darkTheme = true,
        selected = WallpaperColor.GREEN,
        similar = true,
        analyzing = true,
    )
}

@Config(qualifiers = "es-w411dp-h891dp-420dpi")
class ColorFilterScreenshotEsTest : ColorFilterScreenshotBase() {
    @Test
    fun `tray with the longest Spanish label`() = tray(
        "color_tray_es",
        selected = WallpaperColor.GRAY,
        similar = true,
        analyzing = true,
    )
}

abstract class ColorFilterScreenshotBase : ScreenshotTestBase() {
    protected fun tray(
        name: String,
        darkTheme: Boolean = false,
        selected: WallpaperColor? = null,
        similar: Boolean = false,
        analyzing: Boolean = false,
    ) {
        captureSettled(name, darkTheme = darkTheme, settleMillis = 3_000L) {
            SampleTray(selected, similar, analyzing)
        }
    }

    @Composable
    private fun SampleTray(
        selected: WallpaperColor?,
        similar: Boolean,
        analyzing: Boolean,
    ) {
        Box(
            modifier = Modifier
                .width(411.dp)
                .background(MaterialTheme.colorScheme.background)
                .padding(20.dp),
        ) {
            ColorFilterTray(
                selected = selected,
                similarColors = similar,
                classifyingColors = analyzing,
                onSelect = {},
                onSimilarChange = {},
            )
        }
    }
}

package com.dannx.walls.ui.screenshot

import com.dannx.walls.ui.screens.AboutScreen
import org.junit.Test
import org.robolectric.annotation.Config

/**
 * Capturas de la pantalla estática Sobre. Resuelve todo su texto por
 * recursos, así que cubre los cuatro idiomas.
 */
@Config(sdk = [34], qualifiers = "en-w411dp-h891dp-420dpi")
class AboutScreenshotEn : ScreenshotTestBase() {
    @Test fun `about in English`() = capture("about_en", darkTheme = false) { AboutScreen(onBack = {}) }
}

@Config(sdk = [34], qualifiers = "es-w411dp-h891dp-420dpi")
class AboutScreenshotEs : ScreenshotTestBase() {
    @Test fun `about in Spanish`() = capture("about_es", darkTheme = false) { AboutScreen(onBack = {}) }
}

@Config(sdk = [34], qualifiers = "pt-rBR-w411dp-h891dp-420dpi")
class AboutScreenshotPtBr : ScreenshotTestBase() {
    @Test fun `about in Portuguese`() = capture("about_pt-BR", darkTheme = false) { AboutScreen(onBack = {}) }
}

@Config(sdk = [34], qualifiers = "fr-w411dp-h891dp-420dpi")
class AboutScreenshotFr : ScreenshotTestBase() {
    @Test fun `about in French`() = capture("about_fr", darkTheme = false) { AboutScreen(onBack = {}) }
}

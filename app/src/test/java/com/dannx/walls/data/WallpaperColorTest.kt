package com.dannx.walls.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperColorTest {
    @Test
    fun `clasifica los colores base`() {
        assertEquals(WallpaperColor.RED, colorBucketFor(0xFFE53935.toInt()))
        assertEquals(WallpaperColor.ORANGE, colorBucketFor(0xFFFB8C00.toInt()))
        assertEquals(WallpaperColor.YELLOW, colorBucketFor(0xFFFDD835.toInt()))
        assertEquals(WallpaperColor.GREEN, colorBucketFor(0xFF43A047.toInt()))
        assertEquals(WallpaperColor.BLUE, colorBucketFor(0xFF1E88E5.toInt()))
        assertEquals(WallpaperColor.PURPLE, colorBucketFor(0xFF8E24AA.toInt()))
        assertEquals(WallpaperColor.PINK, colorBucketFor(0xFFEC407A.toInt()))
    }

    @Test
    fun `separa negro de blancos y grises`() {
        assertEquals(WallpaperColor.BLACK, colorBucketFor(0xFF111111.toInt()))
        assertEquals(WallpaperColor.GRAY, colorBucketFor(0xFFFFFFFF.toInt()))
        assertEquals(WallpaperColor.GRAY, colorBucketFor(0xFF9E9E9E.toInt()))
    }

    @Test
    fun `un tag de color gana sobre el analisis de la imagen`() {
        assertEquals(WallpaperColor.RED, colorFromTags(listOf("noche", "ROJO")))
        assertEquals(WallpaperColor.BLUE, colorFromTags(listOf("Azul")))
        assertEquals(WallpaperColor.GRAY, colorFromTags(listOf("blanco")))
        assertEquals(WallpaperColor.PURPLE, colorFromTags(listOf("violeta")))
        assertNull(colorFromTags(listOf("noche", "ciudad")))
    }

    @Test
    fun `un tag compuesto tambien aporta su color`() {
        assertEquals(WallpaperColor.RED, colorFromTags(listOf("#rojo #noche")))
        assertEquals(WallpaperColor.PURPLE, colorFromTags(listOf("#noche #violeta")))
        assertEquals(WallpaperColor.GREEN, colorFromTags(listOf("noche", "#verde #4k")))
        assertNull(colorFromTags(listOf("#noche #ciudad")))
    }

    @Test
    fun `el color dominante ignora los pixeles transparentes`() {
        val pixels = IntArray(100) { index ->
            if (index < 80) 0xFF1E88E5.toInt() else 0x00E53935
        }
        assertEquals(WallpaperColor.BLUE, dominantColorBucket(pixels))
        assertNull(dominantColorBucket(IntArray(0)))
        assertNull(dominantColorBucket(IntArray(10) { 0x00111111 }))
    }

    @Test
    fun `el color dominante promedia solo el cubo ganador`() {
        val pixels = IntArray(20) { index ->
            if (index % 5 != 0) 0xFFF44336.toInt() else 0xFF2196F3.toInt()
        }
        assertEquals(WallpaperColor.RED, dominantColorBucket(pixels))
    }

    @Test
    fun `restaura el color guardado por su clave`() {
        assertEquals(WallpaperColor.PINK, WallpaperColor.fromKey("pink"))
        assertNull(WallpaperColor.fromKey("turquesa"))
        assertNull(WallpaperColor.fromKey(null))
    }

    @Test
    fun `colores parecidos incluyen el propio y sus vecinos`() {
        assertEquals(
            setOf(WallpaperColor.RED, WallpaperColor.ORANGE, WallpaperColor.PINK),
            WallpaperColor.RED.similarColors(),
        )
        assertEquals(
            setOf(WallpaperColor.PURPLE, WallpaperColor.BLUE, WallpaperColor.PINK),
            WallpaperColor.PURPLE.similarColors(),
        )
        assertEquals(
            setOf(WallpaperColor.GRAY, WallpaperColor.BLACK),
            WallpaperColor.GRAY.similarColors(),
        )
    }

    @Test
    fun `placeholder usa el color del servidor y cae al local o a la etiqueta`() {
        val base = Wallpaper(
            id = "1",
            title = "Uno",
            category = "Abstracto",
            imageUrl = "",
            placeholderColor = "#112233",
            tags = listOf("rojo"),
        )
        assertEquals("#112233", base.placeholderColorWith(WallpaperColor.BLUE))
        assertEquals(
            WallpaperColor.BLUE.placeholderHex(),
            base.copy(placeholderColor = "").placeholderColorWith(WallpaperColor.BLUE),
        )
        assertEquals("#7a3b32", base.copy(placeholderColor = "").placeholderColorWith(null))
        assertEquals(
            "",
            base.copy(placeholderColor = "", tags = emptyList()).placeholderColorWith(null),
        )
    }

    @Test
    fun `matchesColor respeta el modo exacto y el parecido`() {
        assertTrue(WallpaperColor.RED.matchesColor(WallpaperColor.RED, similar = false))
        assertFalse(WallpaperColor.RED.matchesColor(WallpaperColor.ORANGE, similar = false))
        assertTrue(WallpaperColor.RED.matchesColor(WallpaperColor.ORANGE, similar = true))
        assertFalse(WallpaperColor.RED.matchesColor(WallpaperColor.GREEN, similar = true))
        assertFalse(WallpaperColor.RED.matchesColor(null, similar = true))
        assertTrue(WallpaperColor.BLACK.matchesColor(WallpaperColor.GRAY, similar = true))
        assertFalse(WallpaperColor.BLUE.matchesColor(WallpaperColor.BLACK, similar = true))
    }
}

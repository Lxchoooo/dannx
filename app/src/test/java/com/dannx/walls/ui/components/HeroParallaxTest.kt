package com.dannx.walls.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HeroParallaxTest {

    private val delta = 0.0001f

    @Test
    fun `la holgura cubre todo el desplazamiento`() {
        val marginPerSide = (HeroParallaxScale - 1f) / 2f
        assertTrue(HeroParallaxShift <= marginPerSide)
    }

    @Test
    fun `una pagina centrada no mueve la foto`() {
        assertEquals(
            0f,
            heroPageOffset(
                pageCenterX = 540f,
                carouselCenterX = 540f,
                carouselWidth = 1080f,
            ),
            delta,
        )
    }

    @Test
    fun `los bordes del carrusel llegan a mas o menos uno`() {
        assertEquals(
            1f,
            heroPageOffset(
                pageCenterX = 1080f,
                carouselCenterX = 540f,
                carouselWidth = 1080f,
            ),
            delta,
        )
        assertEquals(
            -1f,
            heroPageOffset(
                pageCenterX = 0f,
                carouselCenterX = 540f,
                carouselWidth = 1080f,
            ),
            delta,
        )
    }

    @Test
    fun `una posicion fuera del carrusel no pasa del rango`() {
        assertEquals(
            1f,
            heroPageOffset(
                pageCenterX = 2700f,
                carouselCenterX = 540f,
                carouselWidth = 1080f,
            ),
            delta,
        )
        assertEquals(
            -1f,
            heroPageOffset(
                pageCenterX = -900f,
                carouselCenterX = 540f,
                carouselWidth = 1080f,
            ),
            delta,
        )
    }

    @Test
    fun `sin medir todavia la foto arranca quieta`() {
        assertEquals(
            0f,
            heroPageOffset(
                pageCenterX = Float.NaN,
                carouselCenterX = 540f,
                carouselWidth = 1080f,
            ),
            delta,
        )
        assertEquals(
            0f,
            heroPageOffset(
                pageCenterX = 540f,
                carouselCenterX = Float.NaN,
                carouselWidth = 1080f,
            ),
            delta,
        )
        assertEquals(
            0f,
            heroPageOffset(
                pageCenterX = 540f,
                carouselCenterX = 540f,
                carouselWidth = 0f,
            ),
            delta,
        )
    }
}

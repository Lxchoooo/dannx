package com.dannx.walls.ui.editor

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NativeBlurInstrumentedTest {
    private fun noise(width: Int, height: Int): IntArray {
        var state = 0x12345678
        return IntArray(width * height) {
            state = state * 1664525 + 1013904223
            state
        }
    }

    @Test
    fun nativeLibraryLoads() {
        assertTrue("No se pudo cargar libdannx_core.so", NativeBlur.loaded)
    }

    @Test
    fun nativeBlurMatchesKotlinFallback() {
        val cases = listOf(
            Triple(1, 1, 2),
            Triple(64, 48, 5),
            Triple(96, 37, 9),
            Triple(8, 128, 12),
        )
        for ((width, height, radius) in cases) {
            val source = noise(width, height)
            val expected = source.copyOf().also {
                EditorBlur.kotlinBoxBlur(it, width, height, radius, 3)
            }
            val actual = source.copyOf().also {
                EditorBlur.boxBlur(it, width, height, radius, 3)
            }
            assertArrayEquals(
                "width=$width height=$height radius=$radius",
                expected,
                actual,
            )
        }
    }

    @Test
    fun nativeBlurHandlesZeroWorkLikeKotlin() {
        val source = noise(16, 16)
        val expected = source.copyOf().also {
            EditorBlur.kotlinBoxBlur(it, 16, 16, 0, 3)
        }
        val actual = source.copyOf().also {
            EditorBlur.boxBlur(it, 16, 16, 0, 3)
        }
        assertArrayEquals(expected, actual)
    }
}

package com.dannx.walls.widget

import android.content.Intent
import com.dannx.walls.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * El toque del widget debe llevar el id del fondo del día para que
 * `MainActivity` abra su detalle; sin fondo, la app abre en Inicio.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DailyWallpaperIntentTest {

    private val context get() = RuntimeEnvironment.getApplication()

    @Test
    fun `opens the daily wallpaper detail when there is one`() {
        val intent = dailyWallpaperIntent(context, "wall-42")

        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertEquals("wall-42", intent.getStringExtra(MainActivity.EXTRA_WALLPAPER_ID))
        assertTrue(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    @Test
    fun `opens home without extra when there is no daily wallpaper`() {
        val intent = dailyWallpaperIntent(context, null)

        assertEquals(MainActivity::class.java.name, intent.component?.className)
        assertNull(intent.getStringExtra(MainActivity.EXTRA_WALLPAPER_ID))
    }
}

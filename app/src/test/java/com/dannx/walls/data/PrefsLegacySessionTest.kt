package com.dannx.walls.data

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Version 2.0.2 removed the legacy admin session. Opening the app must delete
 * any tokens and account data left by earlier versions in both preference
 * files.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrefsLegacySessionTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val sessionPrefs
        get() = context.getSharedPreferences("dannx_session", Context.MODE_PRIVATE)
    private val legacyPrefs
        get() = context.getSharedPreferences("dannx", Context.MODE_PRIVATE)

    @Before
    fun clearStoredSession() {
        sessionPrefs.edit().clear().commit()
        legacyPrefs.edit().clear().commit()
    }

    @Test
    fun `legacy session keys and file are removed on startup`() {
        legacyPrefs.edit()
            .putString("access_token", "legacy-access")
            .putString("refresh_token", "legacy-refresh")
            .putString("admin_email", "admin@example.com")
            .putString("user_id", "user-1")
            .commit()
        sessionPrefs.edit()
            .putString("access_token", "v1:stored-access")
            .putString("refresh_token", "v1:stored-refresh")
            .putString("admin_email", "v1:stored@example.com")
            .putString("user_id", "v1:stored-user")
            .commit()

        Prefs(context)

        assertNull(legacyPrefs.getString("access_token", null))
        assertNull(legacyPrefs.getString("refresh_token", null))
        assertNull(legacyPrefs.getString("admin_email", null))
        assertNull(legacyPrefs.getString("user_id", null))
        assertNull(sessionPrefs.getString("access_token", null))
        assertNull(sessionPrefs.getString("refresh_token", null))
        assertNull(sessionPrefs.getString("admin_email", null))
        assertNull(sessionPrefs.getString("user_id", null))
    }

    @Test
    fun `rememberDownload deja el fondo re-bajado como el más reciente`() {
        val prefs = Prefs(context)

        prefs.rememberDownload("a", "uri-a")
        prefs.rememberDownload("b", "uri-b")
        prefs.rememberDownload("a", "uri-a2")

        assertEquals(listOf("b", "a"), prefs.downloadedIds().toList())
        assertEquals("uri-a2", prefs.downloadedUri("a"))
    }
}

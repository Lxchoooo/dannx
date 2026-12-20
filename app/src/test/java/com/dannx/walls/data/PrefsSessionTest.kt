package com.dannx.walls.data

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlinx.coroutines.Dispatchers
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Los tokens de sesión nunca quedan en claro en disco: se guardan cifrados,
 * los valores legados se migran al arrancar y un valor cifrado que no se
 * puede abrir equivale a sesión cerrada.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrefsSessionTest {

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
    fun `saveSession guarda los tokens cifrados y los lee de vuelta`() {
        val prefs = Prefs(context, cipher = FakeSessionCipher(), migrationDispatcher = Dispatchers.Unconfined)

        prefs.saveSession(
            email = "admin@example.com",
            access = "access-token-plain",
            refresh = "refresh-token-plain",
            id = "user-1",
        )

        val storedAccess = sessionPrefs.getString("access_token", null)
        val storedRefresh = sessionPrefs.getString("refresh_token", null)
        val storedEmail = sessionPrefs.getString("admin_email", null)
        val storedUserId = sessionPrefs.getString("user_id", null)
        assertTrue(storedAccess!!.startsWith("v1:"))
        assertFalse(storedAccess.contains("access-token-plain"))
        assertTrue(storedRefresh!!.startsWith("v1:"))
        assertFalse(storedRefresh.contains("refresh-token-plain"))
        assertTrue(storedEmail!!.startsWith("v1:"))
        assertFalse(storedEmail.contains("admin@example.com"))
        assertTrue(storedUserId!!.startsWith("v1:"))
        assertFalse(storedUserId.contains("user-1"))

        assertEquals("access-token-plain", prefs.accessToken)
        assertEquals("refresh-token-plain", prefs.refreshToken)
        assertEquals("admin@example.com", prefs.adminEmail)
        assertEquals("user-1", prefs.userId)
        assertEquals(
            AdminSession("admin@example.com", "access-token-plain", "user-1"),
            prefs.session(),
        )
    }

    @Test
    fun `clearSession borra los tokens guardados`() {
        val prefs = Prefs(context, cipher = FakeSessionCipher(), migrationDispatcher = Dispatchers.Unconfined)
        prefs.saveSession("admin@example.com", "access-plain", "refresh-plain", "user-1")

        prefs.clearSession()

        assertNull(sessionPrefs.getString("access_token", null))
        assertNull(sessionPrefs.getString("refresh_token", null))
        assertNull(prefs.session())
    }

    @Test
    fun `los tokens legados en el archivo viejo entran cifrados`() {
        legacyPrefs.edit()
            .putString("access_token", "legacy-access")
            .putString("refresh_token", "legacy-refresh")
            .putString("admin_email", "admin@example.com")
            .putString("user_id", "user-1")
            .commit()

        val prefs = Prefs(context, cipher = FakeSessionCipher(), migrationDispatcher = Dispatchers.Unconfined)

        assertEquals("legacy-access", prefs.accessToken)
        assertEquals("legacy-refresh", prefs.refreshToken)
        assertEquals("admin@example.com", prefs.adminEmail)
        assertTrue(sessionPrefs.getString("access_token", null)!!.startsWith("v1:"))
        assertTrue(sessionPrefs.getString("admin_email", null)!!.startsWith("v1:"))
        assertNull(legacyPrefs.getString("access_token", null))
        assertNull(legacyPrefs.getString("refresh_token", null))
        assertNull(legacyPrefs.getString("admin_email", null))
    }

    @Test
    fun `los tokens en claro ya guardados se cifran al arrancar`() {
        sessionPrefs.edit()
            .putString("access_token", "stored-access")
            .putString("refresh_token", "stored-refresh")
            .putString("admin_email", "stored@example.com")
            .putString("user_id", "stored-user")
            .commit()

        val prefs = Prefs(context, cipher = FakeSessionCipher(), migrationDispatcher = Dispatchers.Unconfined)

        assertTrue(sessionPrefs.getString("access_token", null)!!.startsWith("v1:"))
        assertTrue(sessionPrefs.getString("refresh_token", null)!!.startsWith("v1:"))
        assertTrue(sessionPrefs.getString("admin_email", null)!!.startsWith("v1:"))
        assertTrue(sessionPrefs.getString("user_id", null)!!.startsWith("v1:"))
        assertEquals("stored-access", prefs.accessToken)
        assertEquals("stored-refresh", prefs.refreshToken)
        assertEquals("stored@example.com", prefs.adminEmail)
        assertEquals("stored-user", prefs.userId)
    }

    @Test
    fun `un token cifrado ilegible equivale a sesion cerrada`() {
        sessionPrefs.edit()
            .putString("access_token", "v1:no-es-base64!!!")
            .putString("admin_email", "admin@example.com")
            .commit()

        val prefs = Prefs(context, cipher = FakeSessionCipher(), migrationDispatcher = Dispatchers.Unconfined)

        assertNull(prefs.accessToken)
        assertNull(prefs.session())
    }

    @Test
    fun `rememberDownload deja el fondo re-bajado como el más reciente`() {
        val prefs = Prefs(context, cipher = FakeSessionCipher(), migrationDispatcher = Dispatchers.Unconfined)

        prefs.rememberDownload("a", "uri-a")
        prefs.rememberDownload("b", "uri-b")
        prefs.rememberDownload("a", "uri-a2")

        assertEquals(listOf("b", "a"), prefs.downloadedIds().toList())
        assertEquals("uri-a2", prefs.downloadedUri("a"))
    }
}

/**
 * Sustituto sin Keystore para correr en JVM: mismo formato `v1:` y las
 * mismas reglas de fallo, sin prometer confidencialidad real.
 */
internal class FakeSessionCipher : SessionCipher {

    override fun encrypt(plain: String): String =
        KeystoreSessionCipher.PREFIX +
            java.util.Base64.getEncoder().encodeToString(plain.toByteArray(Charsets.UTF_8))

    override fun decrypt(stored: String): String? {
        if (!KeystoreSessionCipher.isEncrypted(stored)) return null
        return try {
            String(
                java.util.Base64.getDecoder().decode(stored.removePrefix(KeystoreSessionCipher.PREFIX)),
                Charsets.UTF_8,
            )
        } catch (_: Exception) {
            null
        }
    }
}

package com.dannx.walls.data

import android.content.Context
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * El refresh token rota en el servidor y la app tiene varias instancias de
 * WallsApi (UI, rotación, widgets). Dos 401 simultáneos deben compartir una
 * sola rotación y nunca borrar una sesión más nueva.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SessionRefreshConcurrencyTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val sessionPrefs
        get() = context.getSharedPreferences("dannx_session", Context.MODE_PRIVATE)

    @Before
    fun clearSession() {
        sessionPrefs.edit().clear().commit()
        context.getSharedPreferences("dannx", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun `two api instances share one refresh token rotation`() = runBlocking {
        val prefsA = Prefs(context, FakeSessionCipher(), Dispatchers.Unconfined)
        val prefsB = Prefs(context, FakeSessionCipher(), Dispatchers.Unconfined)
        prefsA.saveSession("admin@test", "access-0", "refresh-0", "user-1")

        val initial401s = CountDownLatch(2)
        val authCalls = AtomicInteger()
        val client = client { request ->
            val path = request.url.encodedPath
            val authorization = request.header("Authorization")
            when {
                path == "/auth/v1/token" -> {
                    if (authCalls.incrementAndGet() == 1) {
                        jsonResponse(
                            """{"access_token":"access-1","refresh_token":"refresh-1",""" +
                                """"expires_in":3600,"user":{"id":"user-1","email":"admin@test"}}""",
                        )
                    } else {
                        jsonResponse("{}", code = 401)
                    }
                }
                path == "/rest/v1/collections" && authorization == "Bearer access-0" -> {
                    initial401s.countDown()
                    initial401s.await(5, TimeUnit.SECONDS)
                    jsonResponse("{}", code = 401)
                }
                path == "/rest/v1/collections" && authorization == "Bearer access-1" -> {
                    jsonResponse("[]")
                }
                else -> jsonResponse("{}", code = 401)
            }
        }
        val apiA = WallsApi(context, prefsA, client, baseUrlOverride = TEST_URL, anonKeyOverride = TEST_KEY)
        val apiB = WallsApi(context, prefsB, client, baseUrlOverride = TEST_URL, anonKeyOverride = TEST_KEY)

        val results = listOf(
            async(Dispatchers.IO) { apiA.loadCollections() },
            async(Dispatchers.IO) { apiB.loadCollections() },
        ).awaitAll()

        assertEquals(1, authCalls.get())
        assertTrue(results.all { it.isEmpty() })
        assertEquals("admin@test", prefsA.adminEmail)
        assertEquals("user-1", prefsA.userId)
        assertEquals("access-1", prefsB.accessToken)
        assertEquals("refresh-1", prefsB.refreshToken)
    }

    @Test
    fun `a throttled refresh keeps the stored session`() = runBlocking {
        listOf(408, 429).forEach { code ->
            val prefs = Prefs(context, FakeSessionCipher(), Dispatchers.Unconfined)
            prefs.clearSession()
            prefs.saveSession("admin@test", "access-0", "refresh-0", "user-1")
            val client = client { request ->
                when (request.url.encodedPath) {
                    "/auth/v1/token" -> jsonResponse("{}", code = code)
                    "/rest/v1/collections" -> jsonResponse("{}", code = 401)
                    else -> jsonResponse("{}", code = 404)
                }
            }
            val api = WallsApi(
                context,
                prefs,
                client,
                baseUrlOverride = TEST_URL,
                anonKeyOverride = TEST_KEY,
            )

            val error = runCatching { api.loadCollections() }.exceptionOrNull()

            assertTrue(error is DannXError.Server)
            assertEquals(code, (error as DannXError.Server).code)
            assertEquals("access-0", prefs.accessToken)
            assertEquals("refresh-0", prefs.refreshToken)
            assertNotNull(prefs.session())
        }
    }

    @Test
    fun `a rejected old refresh does not clear a newer session`() = runBlocking {
        val prefs = Prefs(context, FakeSessionCipher(), Dispatchers.Unconfined)
        prefs.saveSession("admin@old", "access-old", "refresh-old", "user-1")
        val authStarted = CountDownLatch(1)
        val releaseAuth = CountDownLatch(1)
        val client = client { request ->
            val path = request.url.encodedPath
            when {
                path == "/auth/v1/token" -> {
                    authStarted.countDown()
                    releaseAuth.await(5, TimeUnit.SECONDS)
                    jsonResponse("{}", code = 401)
                }
                path == "/rest/v1/collections" -> jsonResponse("{}", code = 401)
                else -> jsonResponse("{}", code = 404)
            }
        }
        val api = WallsApi(context, prefs, client, baseUrlOverride = TEST_URL, anonKeyOverride = TEST_KEY)
        val attempt = async(Dispatchers.IO) { runCatching { api.loadCollections() } }

        assertTrue(authStarted.await(5, TimeUnit.SECONDS))
        prefs.saveSession("admin@new", "access-new", "refresh-new", "user-2")
        releaseAuth.countDown()
        val result = attempt.await()

        assertTrue(result.isFailure)
        assertEquals("admin@new", prefs.adminEmail)
        assertEquals("access-new", prefs.accessToken)
        assertEquals("refresh-new", prefs.refreshToken)
        assertEquals("user-2", prefs.userId)
        assertNotNull(prefs.session())
    }

    private fun client(handler: (okhttp3.Request) -> Response): OkHttpClient =
        OkHttpClient.Builder().addInterceptor { chain -> handler(chain.request()) }.build()

    private fun jsonResponse(body: String, code: Int = 200): Response =
        Response.Builder()
            .request(okhttp3.Request.Builder().url("$TEST_URL/").build())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "Unauthorized")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()

    private companion object {
        const val TEST_URL = "https://example.test"
        const val TEST_KEY = "test-anon-key-1234567890"
    }
}

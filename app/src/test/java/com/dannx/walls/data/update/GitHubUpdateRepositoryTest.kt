package com.dannx.walls.data.update

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class GitHubUpdateRepositoryTest {
    @Test
    fun `a newest release without assets does not fall back to an older one`() = runBlocking {
        val body = """
            [
              {"tag_name":"v2.0.0","assets":[]},
              {"tag_name":"v1.9.0","assets":[
                {"name":"DannX.apk","browser_download_url":"https://example.com/DannX.apk"},
                {"name":"DannX.apk.sha256","browser_download_url":"https://example.com/DannX.apk.sha256"}
              ]}
            ]
        """.trimIndent()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        val repository = GitHubUpdateRepository(RuntimeEnvironment.getApplication(), client)

        val error = runCatching { repository.latestRelease() }.exceptionOrNull()

        assertTrue(error is UpdateError.MissingAsset)
        assertEquals("DannX.apk", (error as UpdateError.MissingAsset).name)
    }
}

package com.dannx.walls.ui.update

import com.dannx.walls.data.update.CachedUpdate
import com.dannx.walls.data.update.ReleaseInfo
import com.dannx.walls.data.update.UpdateCheckStore
import com.dannx.walls.data.update.UpdateRepository
import com.dannx.walls.util.StringResolver
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var repository: FakeUpdateRepository
    private lateinit var model: UpdateViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repository = FakeUpdateRepository()
        model = UpdateViewModel(
            repository = repository,
            strings = StringResolver { _, _ -> "mensaje" },
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `offers a newer release`() = runTest(dispatcher) {
        model.check("1.5.0", 1)
        advanceUntilIdle()

        val state = model.state.value
        assertTrue(state is UpdateState.Available)
        assertEquals("1.6.0", (state as UpdateState.Available).release.version)
    }

    @Test
    fun `reports when the current version is already the latest`() = runTest(dispatcher) {
        model.check("1.6.0", 1)
        advanceUntilIdle()

        assertTrue(model.state.value is UpdateState.UpToDate)
    }

    @Test
    fun `offers the release when the name matches and the code is higher`() = runTest(dispatcher) {
        repository.version = "1.9.5"
        repository.versionCode = 528
        model.check("1.9.5", 527)
        advanceUntilIdle()

        val state = model.state.value
        assertTrue(state is UpdateState.Available)
        assertEquals("1.9.5", (state as UpdateState.Available).release.version)
    }

    @Test
    fun `stays up to date when the name and the code match`() = runTest(dispatcher) {
        repository.version = "1.9.5"
        repository.versionCode = 528
        model.check("1.9.5", 528)
        advanceUntilIdle()

        assertTrue(model.state.value is UpdateState.UpToDate)
    }

    @Test
    fun `ignores a lower code on the same name`() = runTest(dispatcher) {
        repository.version = "1.9.5"
        repository.versionCode = 520
        model.check("1.9.5", 527)
        advanceUntilIdle()

        assertTrue(model.state.value is UpdateState.UpToDate)
    }

    @Test
    fun `downloads and exposes a ready file after progress`() = runTest(dispatcher) {
        model.check("1.5.0", 1)
        advanceUntilIdle()

        model.download()
        advanceUntilIdle()

        val state = model.state.value
        assertTrue(state is UpdateState.Ready)
        val ready = state as UpdateState.Ready
        assertTrue(ready.file.exists())
        assertEquals(1, repository.progressCalls)
        ready.file.delete()
    }

    @Test
    fun `a failed check exposes a localized error and can retry`() = runTest(dispatcher) {
        repository.error = IllegalStateException("boom")
        model.check("1.5.0", 1)
        advanceUntilIdle()

        val error = model.state.value as UpdateState.Error
        assertEquals("mensaje", error.message)
        assertEquals(UpdateRetry.CHECK, error.retry)

        repository.error = null
        model.retry()
        advanceUntilIdle()

        assertTrue(model.state.value is UpdateState.Available)
        assertEquals(2, repository.latestCalls)
    }

    @Test
    fun `failed download can retry without reopening settings`() = runTest(dispatcher) {
        model.check("1.5.0", 1)
        advanceUntilIdle()
        repository.downloadError = IllegalStateException("network")

        model.download()
        advanceUntilIdle()

        val error = model.state.value as UpdateState.Error
        assertEquals("1.6.0", error.release?.version)
        assertEquals(UpdateRetry.DOWNLOAD, error.retry)

        repository.downloadError = null
        model.retry()
        advanceUntilIdle()

        val ready = model.state.value as UpdateState.Ready
        assertEquals(2, repository.downloadCalls)
        ready.file.delete()
    }

    @Test
    fun `dismissing a failed download does not dismiss the version`() = runTest(dispatcher) {
        val store = FakeUpdateCheckStore()
        model = UpdateViewModel(
            repository = repository,
            strings = StringResolver { _, _ -> "mensaje" },
            checkStore = store,
        )
        model.check("1.5.0", 1)
        advanceUntilIdle()
        repository.downloadError = IllegalStateException("network")

        model.download()
        advanceUntilIdle()
        assertTrue(model.state.value is UpdateState.Error)

        model.dismiss()

        assertTrue(model.state.value is UpdateState.Idle)
        assertNull(store.dismissed)
    }

    @Test
    fun `launch check refreshes GitHub even with a fresh cached release`() = runTest(dispatcher) {
        val store = FakeUpdateCheckStore()
        var now = 1_000_000L
        store.cached = CachedUpdate(
            release = releaseOf("1.5.0"),
            checkedAt = now,
        )
        model = UpdateViewModel(
            repository = repository,
            strings = StringResolver { _, _ -> "mensaje" },
            checkStore = store,
            now = { now },
        )

        model.checkOnLaunch("1.5.0", 1)
        advanceUntilIdle()

        assertEquals(1, repository.latestCalls)
        val state = model.state.value as UpdateState.Available
        assertEquals("1.6.0", state.release.version)
    }

    @Test
    fun `launch check runs again on a later resume after the throttle`() = runTest(dispatcher) {
        var now = 1_000_000L
        model = UpdateViewModel(
            repository = repository,
            strings = StringResolver { _, _ -> "mensaje" },
            now = { now },
        )

        model.checkOnLaunch("1.6.0", 1)
        advanceUntilIdle()
        assertTrue(model.state.value is UpdateState.Idle)
        assertEquals(1, repository.latestCalls)

        repository.version = "1.7.0"
        now += 30_000L
        model.checkOnLaunch("1.6.0", 1)
        advanceUntilIdle()
        assertEquals(1, repository.latestCalls)

        now += 31_000L
        model.checkOnLaunch("1.6.0", 1)
        advanceUntilIdle()
        assertEquals(2, repository.latestCalls)
        assertEquals(
            "1.7.0",
            (model.state.value as UpdateState.Available).release.version,
        )
    }

    @Test
    fun `launch check falls back to the cached release when offline`() = runTest(dispatcher) {
        val store = FakeUpdateCheckStore()
        store.cached = CachedUpdate(releaseOf("1.6.0"), checkedAt = 1_000_000L)
        repository.error = IllegalStateException("offline")
        model = UpdateViewModel(
            repository = repository,
            strings = StringResolver { _, _ -> "mensaje" },
            checkStore = store,
            now = { 2_000_000L },
        )

        model.checkOnLaunch("1.5.0", 1)
        advanceUntilIdle()

        val state = model.state.value as UpdateState.Available
        assertEquals("1.6.0", state.release.version)
    }

    @Test
    fun `dismissing the launch dialog postpones three days without dismissing the version`() =
        runTest(dispatcher) {
            val store = FakeUpdateCheckStore()
            var now = 1_000_000L
            model = UpdateViewModel(
                repository = repository,
                strings = StringResolver { _, _ -> "mensaje" },
                checkStore = store,
                now = { now },
            )

            model.checkOnLaunch("1.5.0", 1)
            advanceUntilIdle()
            assertTrue(model.state.value is UpdateState.Available)

            model.dismiss()

            assertTrue(model.state.value is UpdateState.Idle)
            assertEquals("1.6.0", store.postponed)
            assertEquals(now + 3L * 24L * 60L * 60L * 1000L, store.postponedUntil)
            assertNull(store.dismissed)
        }

    @Test
    fun `a postponed release stays silent on launch until the date passes`() = runTest(dispatcher) {
        val store = FakeUpdateCheckStore()
        var now = 1_000_000L
        model = UpdateViewModel(
            repository = repository,
            strings = StringResolver { _, _ -> "mensaje" },
            checkStore = store,
            now = { now },
        )
        model.checkOnLaunch("1.5.0", 1)
        advanceUntilIdle()
        model.dismiss()

        now += 24L * 60L * 60L * 1000L
        model = UpdateViewModel(
            repository = repository,
            strings = StringResolver { _, _ -> "mensaje" },
            checkStore = store,
            now = { now },
        )
        model.checkOnLaunch("1.5.0", 1)
        advanceUntilIdle()
        assertTrue(model.state.value is UpdateState.Idle)

        now += 3L * 24L * 60L * 60L * 1000L
        model = UpdateViewModel(
            repository = repository,
            strings = StringResolver { _, _ -> "mensaje" },
            checkStore = store,
            now = { now },
        )
        model.checkOnLaunch("1.5.0", 1)
        advanceUntilIdle()
        assertTrue(model.state.value is UpdateState.Available)
    }

    @Test
    fun `background check respects the postpone window`() = runTest(dispatcher) {
        val store = FakeUpdateCheckStore()
        store.postponed = "1.6.0"
        store.postponedUntil = 9_000_000L
        model = UpdateViewModel(
            repository = repository,
            strings = StringResolver { _, _ -> "mensaje" },
            checkStore = store,
            now = { 1_000_000L },
        )

        model.checkInBackground("1.5.0", 1)
        advanceUntilIdle()

        assertTrue(model.state.value is UpdateState.Idle)
    }

    @Test
    fun `launch check stays silent on network errors without cache`() = runTest(dispatcher) {
        repository.error = IllegalStateException("offline")

        model.checkOnLaunch("1.5.0", 1)
        advanceUntilIdle()

        assertTrue(model.state.value is UpdateState.Idle)
    }

    @Test
    fun `background check only surfaces a newer release`() = runTest(dispatcher) {
        model.checkInBackground("1.5.0", 1)
        advanceUntilIdle()

        assertTrue(model.state.value is UpdateState.Available)
    }

    @Test
    fun `background check stays silent on network errors`() = runTest(dispatcher) {
        repository.error = IllegalStateException("boom")
        model.checkInBackground("1.5.0", 1)
        advanceUntilIdle()

        assertTrue(model.state.value is UpdateState.Idle)
    }

    @Test
    fun `reuses a fresh cached check without querying GitHub`() = runTest(dispatcher) {
        val store = FakeUpdateCheckStore()
        var now = 1_000_000L
        model = UpdateViewModel(
            repository = repository,
            strings = StringResolver { _, _ -> "mensaje" },
            checkStore = store,
            now = { now },
        )
        store.cached = CachedUpdate(repository.release, checkedAt = now)

        model.check("1.5.0", 1)
        advanceUntilIdle()

        assertEquals(0, repository.latestCalls)
        assertTrue(model.state.value is UpdateState.Available)
    }

    @Test
    fun `force checks GitHub even if the cache is fresh`() = runTest(dispatcher) {
        val store = FakeUpdateCheckStore()
        var now = 1_000_000L
        model = UpdateViewModel(
            repository = repository,
            strings = StringResolver { _, _ -> "mensaje" },
            checkStore = store,
            now = { now },
        )
        store.cached = CachedUpdate(repository.release, checkedAt = now)

        model.check("1.5.0", 1, force = true)
        advanceUntilIdle()

        assertEquals(1, repository.latestCalls)
        assertEquals(1, store.writes)
    }

    @Test
    fun `queries GitHub again after the cache expires`() = runTest(dispatcher) {
        val store = FakeUpdateCheckStore()
        var now = 1_000_000L
        model = UpdateViewModel(
            repository = repository,
            strings = StringResolver { _, _ -> "mensaje" },
            checkStore = store,
            now = { now },
        )
        store.cached = CachedUpdate(repository.release, checkedAt = now)
        now += 24L * 60L * 60L * 1000L

        model.check("1.5.0", 1)
        advanceUntilIdle()

        assertEquals(1, repository.latestCalls)
        assertEquals(1, store.writes)
    }

    @Test
    fun `a dismissed release is not announced again in the background`() = runTest(dispatcher) {
        val store = FakeUpdateCheckStore()
        model = UpdateViewModel(
            repository = repository,
            strings = StringResolver { _, _ -> "mensaje" },
            checkStore = store,
        )

        model.check("1.5.0", 1)
        advanceUntilIdle()
        model.dismiss()
        model.checkInBackground("1.5.0", 1)
        advanceUntilIdle()

        assertTrue(model.state.value is UpdateState.Idle)
        assertEquals("1.6.0", store.dismissed)
    }

    @Test
    fun `notifications setting is exposed and persisted`() = runTest(dispatcher) {
        val store = FakeUpdateCheckStore()
        model = UpdateViewModel(
            repository = repository,
            strings = StringResolver { _, _ -> "mensaje" },
            checkStore = store,
        )

        assertTrue(model.notificationsEnabled.value)
        model.setNotificationsEnabled(false)

        assertTrue(!model.notificationsEnabled.value)
        assertTrue(!store.notificationsAllowed)
    }

    @Test
    fun `notification permission is requested at most once`() = runTest(dispatcher) {
        val store = FakeUpdateCheckStore()
        model = UpdateViewModel(
            repository = repository,
            strings = StringResolver { _, _ -> "mensaje" },
            checkStore = store,
        )

        assertTrue(!model.notificationPermissionAsked())
        model.markNotificationPermissionAsked()
        assertTrue(model.notificationPermissionAsked())
        assertTrue(store.permissionAsked)
    }

    private fun releaseOf(version: String): ReleaseInfo = ReleaseInfo(
        version = version,
        tagName = "v$version",
        notes = "Changes",
        apkUrl = "https://example.com/DannX.apk",
        checksumUrl = "https://example.com/DannX.apk.sha256",
        htmlUrl = "https://example.com/release",
        publishedAt = "",
    )

    private class FakeUpdateCheckStore : UpdateCheckStore {
        var cached: CachedUpdate? = null
        var writes = 0
        var dismissed: String? = null
        var postponed: String? = null
        var postponedUntil: Long = 0L
        var enabled = true
        var notificationsAllowed = true
        var notifiedVersion: String? = null
        var permissionAsked = false

        override fun read(): CachedUpdate? = cached

        override fun write(release: ReleaseInfo, checkedAt: Long) {
            writes += 1
            cached = CachedUpdate(release = release, checkedAt = checkedAt)
        }

        override fun dismissedVersion(): String? = dismissed

        override fun markDismissed(version: String) {
            dismissed = version
        }

        override fun postponeLaunchUntil(untilMs: Long, version: String) {
            postponedUntil = untilMs
            postponed = version
        }

        override fun postponedUntilMs(): Long = postponedUntil

        override fun postponedVersion(): String? = postponed

        override fun launchPromptEnabled(): Boolean = enabled

        override fun setLaunchPromptEnabled(enabled: Boolean) {
            this.enabled = enabled
        }

        override fun notificationsEnabled(): Boolean = notificationsAllowed

        override fun setNotificationsEnabled(enabled: Boolean) {
            notificationsAllowed = enabled
        }

        override fun lastNotifiedVersion(): String? = notifiedVersion

        override fun markNotified(version: String) {
            notifiedVersion = version
        }

        override fun notificationPermissionAsked(): Boolean = permissionAsked

        override fun markNotificationPermissionAsked() {
            permissionAsked = true
        }
    }

    private class FakeUpdateRepository : UpdateRepository {
        var error: Throwable? = null
        var downloadError: Throwable? = null
        var progressCalls = 0
        var latestCalls = 0
        var downloadCalls = 0
        var version: String = "1.6.0"
        var versionCode: Int? = null
        val release: ReleaseInfo
            get() = ReleaseInfo(
                version = version,
                versionCode = versionCode,
                tagName = "v$version",
                notes = "Changes",
                apkUrl = "https://example.com/DannX.apk",
                checksumUrl = "https://example.com/DannX.apk.sha256",
                htmlUrl = "https://example.com/release",
                publishedAt = "",
            )

        override suspend fun latestRelease(): ReleaseInfo {
            latestCalls += 1
            error?.let { throw it }
            return release
        }

        override suspend fun downloadVerified(
            release: ReleaseInfo,
            onProgress: (downloaded: Long, total: Long) -> Unit,
        ): File {
            downloadCalls += 1
            downloadError?.let { throw it }
            progressCalls += 1
            onProgress(50, 100)
            return File.createTempFile("dannx-update", ".apk")
        }
    }
}

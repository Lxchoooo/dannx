package com.dannx.walls.update

import com.dannx.walls.data.update.ReleaseInfo
import com.dannx.walls.data.update.UpdateCheckStore
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateNotificationPolicyTest {
    @Test
    fun `notifies a newer release once`() {
        val store = FakeNotificationStore()

        assertTrue(shouldNotify(store, release("1.6.0"), now = 1_000L))
        store.markNotified("1.6.0")
        assertFalse(shouldNotify(store, release("1.6.0"), now = 2_000L))
    }

    @Test
    fun `notifies again for an even newer version`() {
        val store = FakeNotificationStore().apply { markNotified("1.6.0") }

        assertTrue(shouldNotify(store, release("1.7.0"), now = 2_000L))
    }

    @Test
    fun `stays silent for the current version and older ones`() {
        val store = FakeNotificationStore()

        assertFalse(shouldNotify(store, release("1.5.0"), now = 1_000L, current = "1.5.0"))
        assertFalse(shouldNotify(store, release("1.4.0"), now = 1_000L, current = "1.5.0"))
    }

    @Test
    fun `respects the notifications switch`() {
        val store = FakeNotificationStore().apply { notificationsAllowed = false }

        assertFalse(shouldNotify(store, release("1.6.0"), now = 1_000L))
    }

    @Test
    fun `does not notify a dismissed release`() {
        val store = FakeNotificationStore().apply { dismissedVersion = "1.6.0" }

        assertFalse(shouldNotify(store, release("1.6.0"), now = 1_000L))
    }

    @Test
    fun `respects the postpone action until it expires`() {
        val store = FakeNotificationStore().apply {
            postponedVersion = "1.6.0"
            postponedUntilMs = 5_000L
        }

        assertFalse(shouldNotify(store, release("1.6.0"), now = 4_999L))
        assertTrue(shouldNotify(store, release("1.6.0"), now = 5_000L))
    }

    @Test
    fun `re-notifies an expired postpone even if the version was already notified`() {
        val store = FakeNotificationStore().apply {
            notifiedVersion = "1.6.0"
            postponedVersion = "1.6.0"
            postponedUntilMs = 5_000L
        }

        assertFalse(shouldNotify(store, release("1.6.0"), now = 4_999L))
        assertTrue(shouldNotify(store, release("1.6.0"), now = 5_000L))

        // El worker marca la versión y consume el aplazamiento al publicar.
        store.markNotified("1.6.0")
        store.clearPostponed()
        assertFalse(shouldNotify(store, release("1.6.0"), now = 6_000L))
    }

    private fun shouldNotify(
        store: UpdateCheckStore,
        release: ReleaseInfo,
        now: Long,
        current: String = "1.5.0",
    ): Boolean = shouldNotifyUpdate(release, current, currentCode = 1, store = store, now = now)

    private fun release(version: String) = ReleaseInfo(
        version = version,
        versionCode = null,
        tagName = "v$version",
        notes = "",
        apkUrl = "https://example.com/DannX.apk",
        checksumUrl = "https://example.com/DannX.apk.sha256",
        htmlUrl = "https://example.com/release",
        publishedAt = "",
    )

    private class FakeNotificationStore : UpdateCheckStore {
        var notificationsAllowed = true
        var dismissedVersion: String? = null
        var postponedVersion: String? = null
        var postponedUntilMs = 0L
        var notifiedVersion: String? = null

        override fun read() = null
        override fun write(release: ReleaseInfo, checkedAt: Long) = Unit
        override fun notificationsEnabled(): Boolean = notificationsAllowed
        override fun dismissedVersion(): String? = dismissedVersion
        override fun postponedVersion(): String? = postponedVersion
        override fun postponedUntilMs(): Long = postponedUntilMs
        override fun lastNotifiedVersion(): String? = notifiedVersion
        override fun markNotified(version: String) {
            notifiedVersion = version
        }

        override fun clearPostponed() {
            postponedVersion = null
            postponedUntilMs = 0L
        }
    }
}

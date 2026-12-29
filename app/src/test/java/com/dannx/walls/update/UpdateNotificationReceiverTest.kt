package com.dannx.walls.update

import android.content.Intent
import com.dannx.walls.data.update.UpdateCheckPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateNotificationReceiverTest {

    @Test
    fun `postponing from the notification clears the notified version`() {
        val context = RuntimeEnvironment.getApplication()
        val store = UpdateCheckPrefs(context)
        store.markNotified("1.6.0")
        val intent = Intent(context, UpdateNotificationReceiver::class.java).apply {
            action = UpdateNotificationReceiver.ACTION_POSTPONE
            putExtra(UpdateNotificationReceiver.EXTRA_VERSION, "1.6.0")
        }

        UpdateNotificationReceiver().onReceive(context, intent)

        assertNull(store.lastNotifiedVersion())
        assertEquals("1.6.0", store.postponedVersion())
        assertTrue(store.postponedUntilMs() > System.currentTimeMillis())
    }

    @Test
    fun `clearing the postponed version forgets both keys`() {
        val store = UpdateCheckPrefs(RuntimeEnvironment.getApplication())
        store.postponeLaunchUntil(123L, "1.6.0")

        store.clearPostponed()

        assertNull(store.postponedVersion())
        assertEquals(0L, store.postponedUntilMs())
    }
}

package com.dannx.walls.data.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateDecisionTest {
    @Test
    fun `a newer name wins even when the release code is lower`() {
        assertTrue(
            isUpdateAvailable(
                latest = AppVersion.parse("1.10.0")!!,
                latestCode = 10,
                current = AppVersion.parse("1.9.9")!!,
                currentCode = 500,
            ),
        )
    }

    @Test
    fun `an older name loses even when the release code is higher`() {
        assertFalse(
            isUpdateAvailable(
                latest = AppVersion.parse("1.9.5")!!,
                latestCode = 999,
                current = AppVersion.parse("1.9.6")!!,
                currentCode = 1,
            ),
        )
    }

    @Test
    fun `the same name needs a higher code`() {
        val current = AppVersion.parse("1.9.5")!!
        val latest = AppVersion.parse("v1.9.5")!!

        assertTrue(isUpdateAvailable(latest, 528, current, 527))
        assertFalse(isUpdateAvailable(latest, 527, current, 527))
        assertFalse(isUpdateAvailable(latest, 526, current, 527))
    }

    @Test
    fun `a release without a code is only compared by name`() {
        val version = AppVersion.parse("1.9.5")!!

        assertFalse(isUpdateAvailable(version, null, version, 1))
    }
}

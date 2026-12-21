package com.dannx.walls.update

import com.dannx.walls.data.update.AppVersion
import com.dannx.walls.data.update.ReleaseInfo
import com.dannx.walls.data.update.UpdateCheckStore
import com.dannx.walls.data.update.isUpdateAvailable

internal const val UPDATE_POSTPONE_MS = 3L * 24L * 60L * 60L * 1000L

/**
 * Decide si una release debe anunciarse con una notificación. Solo avisa una
 * vez por versión y respeta el interruptor, el descarte y el “más tarde”.
 */
internal fun shouldNotifyUpdate(
    release: ReleaseInfo,
    currentVersion: String,
    currentCode: Int,
    store: UpdateCheckStore,
    now: Long,
): Boolean {
    if (!store.notificationsEnabled()) return false
    if (store.lastNotifiedVersion() == release.version) return false
    if (store.dismissedVersion() == release.version) return false
    if (store.postponedVersion() == release.version && now < store.postponedUntilMs()) {
        return false
    }
    val latest = AppVersion.parse(release.version) ?: return false
    val current = AppVersion.parse(currentVersion) ?: return false
    return isUpdateAvailable(latest, release.versionCode, current, currentCode)
}

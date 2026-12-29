package com.dannx.walls.update

import com.dannx.walls.data.update.AppVersion
import com.dannx.walls.data.update.ReleaseInfo
import com.dannx.walls.data.update.UpdateCheckStore
import com.dannx.walls.data.update.isUpdateAvailable

internal const val UPDATE_POSTPONE_MS = 3L * 24L * 60L * 60L * 1000L

/**
 * Decide si una release debe anunciarse con una notificación. Avisa una vez
 * por versión, salvo que se haya pospuesto y el plazo ya venció; respeta el
 * interruptor y el descarte.
 */
internal fun shouldNotifyUpdate(
    release: ReleaseInfo,
    currentVersion: String,
    currentCode: Int,
    store: UpdateCheckStore,
    now: Long,
): Boolean {
    if (!store.notificationsEnabled()) return false
    if (store.dismissedVersion() == release.version) return false
    val postponed = store.postponedVersion() == release.version
    if (postponed && now < store.postponedUntilMs()) return false
    // Un “más tarde” vencido se vuelve a avisar aunque la versión figure como
    // notificada (estado guardado por versiones anteriores a clearNotified).
    // El worker limpia el aplazamiento tras publicar el aviso nuevo.
    if (!postponed && store.lastNotifiedVersion() == release.version) return false
    val latest = AppVersion.parse(release.version) ?: return false
    val current = AppVersion.parse(currentVersion) ?: return false
    return isUpdateAvailable(latest, release.versionCode, current, currentCode)
}

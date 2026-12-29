package com.dannx.walls.data.update

import android.content.Context
import androidx.core.content.edit
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Último resultado guardado de la consulta de actualizaciones. */
@Serializable
data class CachedUpdate(
    val release: ReleaseInfo,
    val checkedAt: Long,
)

/**
 * Guarda la última release consultada para no repetir la petición a GitHub
 * dentro del mismo día. La persona puede forzar una consulta desde Ajustes.
 */
interface UpdateCheckStore {
    fun read(): CachedUpdate?
    fun write(release: ReleaseInfo, checkedAt: Long)

    /** Versión que la persona descartó; no se vuelve a anunciar en segundo plano. */
    fun dismissedVersion(): String? = null

    fun markDismissed(version: String) = Unit

    /** Oculta el aviso de arranque hasta ese momento. */
    fun postponeLaunchUntil(untilMs: Long, version: String) = Unit

    fun postponedUntilMs(): Long = 0L

    fun postponedVersion(): String? = null

    /** Olvida el “más tarde” ya vencido una vez enviado el aviso. */
    fun clearPostponed() = Unit

    /** Aviso de versión nueva al abrir la app; activo por defecto. */
    fun launchPromptEnabled(): Boolean = true

    fun setLaunchPromptEnabled(enabled: Boolean) = Unit

    /** Aviso en la barra de notificaciones aunque la app esté cerrada. */
    fun notificationsEnabled(): Boolean = true

    fun setNotificationsEnabled(enabled: Boolean) = Unit

    /** Última versión ya anunciada por notificación. */
    fun lastNotifiedVersion(): String? = null

    fun markNotified(version: String) = Unit

    /** Olvida el último aviso para que “Más tarde” pueda volver a mostrarlo. */
    fun clearNotified() = Unit

    /** Si ya se pidió el permiso de notificaciones a la persona. */
    fun notificationPermissionAsked(): Boolean = false

    fun markNotificationPermissionAsked() = Unit
}

object NoUpdateCheckStore : UpdateCheckStore {
    override fun read(): CachedUpdate? = null

    override fun write(release: ReleaseInfo, checkedAt: Long) = Unit
}

class UpdateCheckPrefs(context: Context) : UpdateCheckStore {
    private val prefs = context.getSharedPreferences("dannx_updates", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    override fun read(): CachedUpdate? {
        val raw = prefs.getString(KEY_CACHED_UPDATE, null) ?: return null
        return runCatching { json.decodeFromString<CachedUpdate>(raw) }.getOrNull()
    }

    override fun write(release: ReleaseInfo, checkedAt: Long) {
        prefs.edit {
            putString(
                KEY_CACHED_UPDATE,
                json.encodeToString(CachedUpdate(release = release, checkedAt = checkedAt)),
            )
        }
    }

    override fun dismissedVersion(): String? = prefs.getString(KEY_DISMISSED_VERSION, null)

    override fun markDismissed(version: String) {
        prefs.edit { putString(KEY_DISMISSED_VERSION, version) }
    }

    override fun postponeLaunchUntil(untilMs: Long, version: String) {
        prefs.edit {
            putLong(KEY_POSTPONE_UNTIL, untilMs)
            putString(KEY_POSTPONE_VERSION, version)
        }
    }

    override fun postponedUntilMs(): Long = prefs.getLong(KEY_POSTPONE_UNTIL, 0L)

    override fun postponedVersion(): String? = prefs.getString(KEY_POSTPONE_VERSION, null)

    override fun clearPostponed() {
        prefs.edit {
            remove(KEY_POSTPONE_UNTIL)
            remove(KEY_POSTPONE_VERSION)
        }
    }

    override fun launchPromptEnabled(): Boolean =
        prefs.getBoolean(KEY_LAUNCH_PROMPT_ENABLED, true)

    override fun setLaunchPromptEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_LAUNCH_PROMPT_ENABLED, enabled) }
    }

    override fun notificationsEnabled(): Boolean =
        prefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, true)

    override fun setNotificationsEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_NOTIFICATIONS_ENABLED, enabled) }
    }

    override fun lastNotifiedVersion(): String? =
        prefs.getString(KEY_LAST_NOTIFIED_VERSION, null)

    override fun markNotified(version: String) {
        prefs.edit { putString(KEY_LAST_NOTIFIED_VERSION, version) }
    }

    override fun clearNotified() {
        prefs.edit { remove(KEY_LAST_NOTIFIED_VERSION) }
    }

    override fun notificationPermissionAsked(): Boolean =
        prefs.getBoolean(KEY_NOTIFICATION_PERMISSION_ASKED, false)

    override fun markNotificationPermissionAsked() {
        prefs.edit { putBoolean(KEY_NOTIFICATION_PERMISSION_ASKED, true) }
    }

    private companion object {
        const val KEY_CACHED_UPDATE = "cached_update"
        const val KEY_DISMISSED_VERSION = "dismissed_version"
        const val KEY_POSTPONE_UNTIL = "postpone_launch_until"
        const val KEY_POSTPONE_VERSION = "postpone_launch_version"
        const val KEY_LAUNCH_PROMPT_ENABLED = "launch_prompt_enabled"
        const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
        const val KEY_LAST_NOTIFIED_VERSION = "last_notified_version"
        const val KEY_NOTIFICATION_PERMISSION_ASKED = "notification_permission_asked"
    }
}

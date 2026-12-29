package com.dannx.walls.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dannx.walls.data.update.UpdateCheckPrefs

/** La acción “Más tarde” de la notificación pospone el aviso tres días. */
class UpdateNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_POSTPONE) return
        val version = intent.getStringExtra(EXTRA_VERSION) ?: return
        val prefs = UpdateCheckPrefs(context.applicationContext)
        prefs.postponeLaunchUntil(System.currentTimeMillis() + UPDATE_POSTPONE_MS, version)
        // Sin esto, la versión ya figuraba como avisada y el “más tarde”
        // quedaba bloqueado para siempre en lugar de repetirse a los 3 días.
        prefs.clearNotified()
        UpdateNotifier.clear(context)
    }

    companion object {
        const val ACTION_POSTPONE = "com.dannx.walls.update.POSTPONE"
        const val EXTRA_VERSION = "version"
    }
}

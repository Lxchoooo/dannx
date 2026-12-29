package com.dannx.walls.update

import android.app.ActivityManager
import android.content.Context
import android.os.Process
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.dannx.walls.BuildConfig
import com.dannx.walls.data.update.GitHubUpdateRepository
import com.dannx.walls.data.update.UpdateCheckPrefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Comprueba GitHub aunque la app esté cerrada. Si hay una versión más nueva,
 * publica una notificación que abre la app para instalar la actualización.
 */
class UpdateNotificationWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val context = applicationContext
        val store = UpdateCheckPrefs(context)
        if (!store.notificationsEnabled()) return@withContext Result.success()
        if (!UpdateNotifier.canPostNotifications(context)) return@withContext Result.success()
        // La app abierta ya consulta y muestra su propio diálogo.
        if (isAppInForeground(context)) return@withContext Result.success()

        val now = System.currentTimeMillis()
        val release = try {
            GitHubUpdateRepository(context).latestRelease().also { loaded ->
                store.write(loaded, now)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            val cached = store.read()?.release
            if (cached == null) {
                Log.w(TAG, "Update check failed", error)
                return@withContext Result.retry()
            }
            cached
        }
        if (!shouldNotifyUpdate(release, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, store, now)) {
            return@withContext Result.success()
        }
        if (UpdateNotifier.showAvailable(context, release)) {
            store.markNotified(release.version)
            store.clearPostponed()
        }
        Result.success()
    }

    private fun isAppInForeground(context: Context): Boolean {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return false
        return manager.runningAppProcesses.orEmpty().any { process ->
            process.pid == Process.myPid() &&
                process.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
        }
    }

    private companion object {
        const val TAG = "UpdateNotificationWorker"
    }
}

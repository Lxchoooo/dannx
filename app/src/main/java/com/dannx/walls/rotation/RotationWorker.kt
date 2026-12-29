package com.dannx.walls.rotation

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.dannx.walls.data.AppearancePrefs
import com.dannx.walls.data.FeedCache
import com.dannx.walls.data.LocalStore
import com.dannx.walls.data.Prefs
import com.dannx.walls.data.RotationPicker
import com.dannx.walls.data.RotationPrefs
import com.dannx.walls.data.RotationSettings
import com.dannx.walls.data.RotationSource
import com.dannx.walls.data.Wallpaper
import com.dannx.walls.data.WallpaperFilter
import com.dannx.walls.data.WallsApi
import com.dannx.walls.data.currentSystemWallpaperId
import com.dannx.walls.data.placeholderColorWith
import com.dannx.walls.util.WallpaperFiles
import com.dannx.walls.util.WallpaperTarget
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Periodic rotation: downloads the chosen wallpaper and applies it.
 * Scheduling is idempotent via [schedule]; the worker reads its settings
 * from [RotationPrefs] on every run so changes apply without rescheduling.
 */
class RotationWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val context = applicationContext
        val store = RotationPrefs(context)
        val settings = store.rotationSettings()
        if (!settings.enabled) return@withContext Result.success()
        if (settings.wifiOnly && !isOnWifi(context)) {
            // Defer to the next period instead of burning a run offline.
            return@withContext Result.retry()
        }
        try {
            applyNext(context, store, settings)
            Result.success()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "Rotation failed", error)
            Result.retry()
        }
    }

    private suspend fun applyNext(
        context: Context,
        store: RotationPrefs,
        settings: RotationSettings,
    ) {
        val prefs: LocalStore = Prefs(context)
        val api = WallsApi(context, prefs as Prefs)
        val cache = FeedCache(context)

        var feedPage: List<Wallpaper> = emptyList()
        val candidates = when (settings.source) {
            RotationSource.FAVORITES -> prefs.favorites().toList()
            RotationSource.COLLECTION -> {
                val collectionId = settings.collectionId
                if (collectionId.isBlank()) emptyList()
                else {
                    val local = prefs.localCollections()
                        .firstOrNull { it.id == collectionId }
                    val remote = if (local == null) {
                        try {
                            api.loadCollection(collectionId)?.wallpaperIds
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Exception) {
                            null
                        }
                    } else {
                        null
                    }
                    local?.wallpaperIds
                        ?: remote
                        ?: cache.readCollections()
                            .firstOrNull { it.id == collectionId }?.wallpaperIds
                        ?: emptyList()
                }
            }
            RotationSource.FEED -> {
                val cached = cache.readWallpapers().map { it.id }
                if (cached.isNotEmpty()) {
                    cached
                } else {
                    // Sin caché del feed (primer uso), se pide una página a la
                    // red en vez de dejar la rotación vacía para siempre.
                    try {
                        val page = api.loadWallpapersPage(WallpaperFilter(limit = 100))
                        feedPage = page.items
                            .filterNot { it.isArchived || it.isDeleted }
                        feedPage.map { it.id }
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        Log.w(TAG, "Could not load the feed for rotation", error)
                        emptyList()
                    }
                }
            }
        }
        if (candidates.isEmpty()) {
            Log.w(TAG, EMPTY_POOL_MESSAGE)
            return
        }

        val pickedId = RotationPicker.pick(candidates, settings.lastWallpaperId)
            ?: return
        val wallpaper: Wallpaper? =
            cache.readWallpapers().firstOrNull { it.id == pickedId }
                ?: feedPage.firstOrNull { it.id == pickedId }
                ?: api.loadWallpapersByIds(listOf(pickedId)).firstOrNull()
        if (wallpaper == null) return

        val applied = WallpaperFiles(context).setAsWallpaper(wallpaper, settings.target)
        if (applied != WallpaperTarget.LOCK) {
            AppearancePrefs(context).saveActiveWallpaper(
                wallpaper.placeholderColorWith(),
                currentSystemWallpaperId(context),
            )
        }
        val latest = store.rotationSettings()
        store.saveRotationSettings(
            latest.copy(lastWallpaperId = wallpaper.id),
        )
        store.recordRotation(wallpaper.id)
    }

    private fun isOnWifi(context: Context): Boolean {
        val manager = context.getSystemService(
            Context.CONNECTIVITY_SERVICE,
        ) as? ConnectivityManager ?: return false
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    companion object {
        const val WORK_NAME = "dannx_auto_rotation"
        private const val TAG = "RotationWorker"

        /** Lines the worker logs when the source pool is empty. */
        const val EMPTY_POOL_MESSAGE = "Rotation pool is empty"

        fun schedule(context: Context, settings: RotationSettings) {
            val workManager = WorkManager.getInstance(context.applicationContext)
            if (!settings.enabled) {
                workManager.cancelUniqueWork(WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(
                    if (settings.wifiOnly) NetworkType.UNMETERED
                    else NetworkType.CONNECTED,
                )
                .setRequiresBatteryNotLow(true)
                .build()
            val request = PeriodicWorkRequestBuilder<RotationWorker>(
                settings.interval.minutes,
                TimeUnit.MINUTES,
            )
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .addTag(WORK_NAME)
                .build()
            workManager.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext)
                .cancelUniqueWork(WORK_NAME)
        }
    }
}

/** Convenience used by the ViewModel and backup import. */
object RotationScheduler {
    fun apply(context: Context, settings: RotationSettings) =
        RotationWorker.schedule(context, settings)

    fun cancel(context: Context) = RotationWorker.cancel(context)

    fun isOnWifi(context: Context): Boolean {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE)
            as? android.net.ConnectivityManager ?: return false
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)
    }
}

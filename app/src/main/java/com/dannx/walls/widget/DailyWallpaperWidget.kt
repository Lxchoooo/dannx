package com.dannx.walls.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.dannx.walls.MainActivity
import com.dannx.walls.R
import com.dannx.walls.data.Prefs
import com.dannx.walls.data.Wallpaper
import com.dannx.walls.data.WallsApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Widget de pantalla de inicio con el fondo del día: el mismo que muestra la
 * tarjeta en la app. Reutiliza la elección guardada en el teléfono y, si no
 * está, la pide al catálogo con la misma semilla por fecha del ViewModel, así
 * la app y el widget coinciden sin pisarse la caché.
 *
 * La imagen se baja con el `ImageLoader` de la app (misma caché de disco) y
 * se entrega como bitmap de software, que es lo que RemoteViews exige.
 */
class DailyWallpaperWidget : AppWidgetProvider() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val pending = goAsync()
        scope.launch {
            try {
                val bitmap = loadDailyBitmap(context)
                val launch = PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                appWidgetIds.forEach { widgetId ->
                    val views = RemoteViews(context.packageName, R.layout.widget_daily)
                    if (bitmap != null) {
                        views.setImageViewBitmap(R.id.widget_image, bitmap)
                    }
                    views.setTextViewText(
                        R.id.widget_title,
                        context.getString(R.string.widget_daily_title),
                    )
                    views.setOnClickPendingIntent(R.id.widget_root, launch)
                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // Sin red ni fondo disponible el widget queda con su fondo
                // neutro; la próxima actualización del sistema lo reintenta.
            } finally {
                pending.finish()
            }
        }
    }

    /** Misma elección diaria que el ViewModel: caché del teléfono o semilla por fecha. */
    private suspend fun loadDaily(context: Context): Wallpaper? {
        val prefs = Prefs(context)
        val today = LocalDate.now().toString()
        prefs.dailyWallpaper(today)?.let { return it }
        val picked = WallsApi(context, prefs).loadDailyWallpaper(LocalDate.now().toEpochDay())
            ?: return null
        prefs.rememberDailyWallpaper(today, picked)
        return picked
    }

    private suspend fun loadDailyBitmap(context: Context) =
        loadDaily(context)?.let { wallpaper ->
            val url = wallpaper.thumbUrl.ifBlank { wallpaper.imageUrl }
            if (url.isBlank()) {
                null
            } else {
                val result = Coil.imageLoader(context).execute(
                    ImageRequest.Builder(context)
                        .data(url)
                        .size(800)
                        .allowHardware(false)
                        .build(),
                )
                // Bitmap de software: RemoteViews no acepta hardware.
                (result as? SuccessResult)?.drawable?.toBitmap()
            }
        }
}

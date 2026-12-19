package com.dannx.walls.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.util.Log
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import coil3.SingletonImageLoader
import coil3.asDrawable
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.SuccessResult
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
 * Intent del widget: abre la app en el detalle del fondo del día. Sin fondo
 * disponible (primer uso sin red) abre Inicio, como antes.
 */
internal fun dailyWallpaperIntent(context: Context, wallpaperId: String?): Intent =
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
        if (!wallpaperId.isNullOrBlank()) {
            putExtra(MainActivity.EXTRA_WALLPAPER_ID, wallpaperId)
        }
    }

/**
 * Widget de pantalla de inicio con el fondo del día: el mismo que muestra la
 * tarjeta en la app. Reutiliza la elección guardada en el teléfono y, si no
 * está, la pide al catálogo con la misma semilla por fecha del ViewModel, así
 * la app y el widget coinciden sin pisarse la caché.
 *
 * La imagen se baja con el `ImageLoader` de la app (misma caché de disco) y
 * se entrega como bitmap de software, que es lo que RemoteViews exige. El
 * bitmap se achica a un presupuesto de bytes seguro para Binder (~1 MB):
 * un bitmap grande hace que `updateAppWidget` descarte la vista entera y el
 * widget quede en su fondo neutro.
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
                val wallpaper = loadDaily(context)
                if (wallpaper == null) {
                    Log.w(TAG, "Sin fondo diario disponible (¿sin red en el primer uso?)")
                }
                val bitmap = wallpaper?.let { loadDailyBitmap(context, it) }
                val launch = PendingIntent.getActivity(
                    context,
                    0,
                    dailyWallpaperIntent(context, wallpaper?.id),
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
            } catch (error: Exception) {
                // Sin red ni fondo disponible el widget queda con su fondo
                // neutro; la próxima actualización del sistema lo reintenta.
                // Se registra para poder diagnosticar desde logcat.
                Log.w(TAG, "No se pudo actualizar el widget", error)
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

    private suspend fun loadDailyBitmap(context: Context, wallpaper: Wallpaper): Bitmap? {
        val url = wallpaper.thumbUrl.ifBlank { wallpaper.imageUrl }
        if (url.isBlank()) return null
        val result = SingletonImageLoader.get(context).execute(
            ImageRequest.Builder(context)
                .data(url)
                .size(480)
                .allowHardware(false)
                .build(),
        )
        return when (result) {
            is SuccessResult -> result.image.asDrawable(context.resources).toBitmap().fitWidgetBudget()
            is ErrorResult -> {
                Log.w(TAG, "Coil no pudo bajar el fondo del widget", result.throwable)
                null
            }
        }
    }

    /**
     * Achica el bitmap para que entre en un parcel de Binder: el límite de
     * transacción es ~1 MB y un ARGB de 800 px lo supera varias veces.
     */
    private fun Bitmap.fitWidgetBudget(maxBytes: Int = 850_000): Bitmap {
        val pixels = width.toLong() * height
        val bytes = pixels * 4
        if (bytes <= maxBytes) return this
        val scale = kotlin.math.sqrt(maxBytes.toDouble() / bytes).toFloat()
        return Bitmap.createScaledBitmap(
            this,
            (width * scale).toInt().coerceAtLeast(1),
            (height * scale).toInt().coerceAtLeast(1),
            true,
        )
    }

    private companion object {
        const val TAG = "DailyWidget"
    }
}

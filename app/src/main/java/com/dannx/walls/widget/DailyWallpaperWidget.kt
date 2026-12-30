package com.dannx.walls.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Bundle
import android.os.TransactionTooLargeException
import android.util.Log
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import androidx.core.content.res.ResourcesCompat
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
import com.dannx.walls.data.WallpaperFilter
import com.dannx.walls.data.WallsApi
import com.dannx.walls.data.FeedCache
import com.dannx.walls.data.RotationPicker
import com.dannx.walls.data.WidgetConfigPrefs
import com.dannx.walls.data.WidgetSettings
import com.dannx.walls.data.WidgetShape
import com.dannx.walls.data.WidgetSource
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.joinAll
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


internal const val ACTION_CONFIGURE_WIDGET = "com.dannx.walls.widget.CONFIGURE"

/** Static title per source; the widget label is chosen at update time. */
internal fun widgetTitleRes(source: WidgetSource): Int = when (source) {
    WidgetSource.DAILY -> R.string.widget_daily_title
    WidgetSource.RANDOM -> R.string.widget_random_title
    WidgetSource.COLLECTION -> R.string.widget_collection_title
}

/** Etiqueta corta para las siluetas: el título largo no entra en una forma. */
internal fun widgetShapeTitleRes(source: WidgetSource): Int = when (source) {
    WidgetSource.DAILY -> R.string.widget_shape_title_daily
    WidgetSource.RANDOM -> R.string.widget_shape_title_random
    WidgetSource.COLLECTION -> R.string.widget_shape_title_collection
}

/**
 * Tamaño actual del widget en dp a partir de las opciones del host. En
 * retrato el tamaño vigente es MIN_WIDTH × MAX_HEIGHT; en paisaje,
 * MAX_WIDTH × MIN_HEIGHT (los MIN/MAX de cada eje son el mínimo y el máximo
 * entre orientaciones). Si el launcher no informa algún extremo se usa el
 * MIN correspondiente y, en última instancia, el tamaño por defecto del
 * provider (180 × 110 dp).
 */
internal fun currentWidgetSizeDp(options: Bundle, portrait: Boolean): Pair<Int, Int> {
    fun option(key: String): Int = options.getInt(key, 0).takeIf { it > 0 } ?: 0
    val minWidth = option(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
    val maxWidth = option(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
    val minHeight = option(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
    val maxHeight = option(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
    val width = (if (portrait) minWidth else maxWidth).takeIf { it > 0 } ?: minWidth
    val height = (if (portrait) maxHeight else minHeight).takeIf { it > 0 } ?: minHeight
    return (width.takeIf { it > 0 } ?: 180) to (height.takeIf { it > 0 } ?: 110)
}

/**
 * Picks the wallpaper for one widget instance. Pure selection logic is in
 * [RotationPicker]; this function only fetches data.
 */
internal suspend fun loadWidgetWallpaper(
    context: Context,
    settings: WidgetSettings,
    seed: Int = 0,
): Wallpaper? {
    val prefs = Prefs(context)
    val api = WallsApi(context, prefs)
    val cache = FeedCache(context)
    return when (settings.source) {
        WidgetSource.DAILY -> {
            val now = LocalDate.now()
            val today = now.toString()
            prefs.dailyWallpaper(today) ?: api
                .loadDailyWallpaper(now.toEpochDay())
                ?.also { wallpaper ->
                    // Guardar la elección es una optimización para que la app
                    // y el widget coincidan; si fallara, el fondo igual se
                    // muestra en vez de dejar el widget vacío.
                    runCatching { prefs.rememberDailyWallpaper(today, wallpaper) }
                }
        }
        WidgetSource.RANDOM -> {
            val feed = cache.readWallpapers().ifEmpty {
                val page = try {
                    api.loadWallpapersPage(WallpaperFilter(limit = 100))
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    null
                }
                page?.items.orEmpty()
            }
            val pickedId = RotationPicker.pick(feed.map { it.id }, "")
                ?: return null
            feed.firstOrNull { it.id == pickedId }
                ?: api.loadWallpapersByIds(listOf(pickedId)).firstOrNull()
        }
        WidgetSource.COLLECTION -> {
            val collectionId = settings.collectionId
            if (collectionId.isBlank()) return null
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
            val ids = local?.wallpaperIds
                ?: remote
                ?: cache.readCollections()
                    .firstOrNull { it.id == collectionId }?.wallpaperIds
                ?: emptyList()
            if (ids.isEmpty()) return null
            // Cada widget muestra una foto distinta de la colección y la
            // conserva durante el día aunque se redimensione o reconfigure.
            val resolved = RotationPicker.pickSeeded(
                ids,
                seed.toLong() + LocalDate.now().toEpochDay(),
            ) ?: return null
            cache.readWallpapers().firstOrNull { it.id == resolved }
                ?: api.loadWallpapersByIds(listOf(resolved)).firstOrNull()
        }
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

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val ownedIds = appWidgetIds.filter { id ->
            isOwnWidget(context, appWidgetManager, id)
        }
        if (ownedIds.isEmpty()) return
        updateWidgets(context, appWidgetManager, ownedIds.toIntArray(), optionsOverride = null)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        if (!isOwnWidget(context, appWidgetManager, appWidgetId)) return
        // Al cambiar el tamaño o la orientación se recalcula la silueta y el
        // título para el nuevo rectángulo. Se usan las opciones nuevas tal
        // como llegan para no esperar a que el host las persista.
        updateWidgets(
            context,
            appWidgetManager,
            intArrayOf(appWidgetId),
            optionsOverride = newOptions,
        )
    }

    private fun updateWidgets(
        context: Context,
        appWidgetManager: AppWidgetManager,
        widgetIds: IntArray,
        optionsOverride: Bundle?,
    ) {
        val pending = goAsync()
        val pendingJobs = widgetIds.map { widgetId ->
            // Si llega otra actualización para este widget, la anterior se
            // cancela y no puede pisar el resultado con una fuente vieja.
            updateJobs.remove(widgetId)?.cancel()
            val job = scope.launch {
                try {
                    updateWidget(context, appWidgetManager, widgetId, optionsOverride)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Log.w(TAG, "No se pudo actualizar el widget $widgetId", error)
                }
            }
            updateJobs[widgetId] = job
            job.invokeOnCompletion { updateJobs.remove(widgetId, job) }
            job
        }
        scope.launch {
            try {
                pendingJobs.joinAll()
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun updateWidget(
        context: Context,
        manager: AppWidgetManager,
        widgetId: Int,
        optionsOverride: Bundle?,
    ) {
        val store = WidgetConfigPrefs(context)
        val settings = store.widgetSettings(widgetId)
        // Un fallo de red o de la imagen no debe dejar la vista anterior ni el
        // placeholder: se dibuja la silueta con el degradado y el título.
        val wallpaper = try {
            loadWidgetWallpaper(context, settings, widgetId)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "No se pudo resolver el fondo del widget $widgetId", error)
            null
        }
        val bitmap = wallpaper?.let { picked ->
            try {
                loadWidgetBitmap(context, picked)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w(TAG, "No se pudo cargar la imagen del widget $widgetId", error)
                null
            }
        }
        val launch = PendingIntent.getActivity(
            context,
            widgetId,
            dailyWallpaperIntent(context, wallpaper?.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val options = optionsOverride
            ?.takeIf { !it.isEmpty }
            ?: manager.getAppWidgetOptions(widgetId)
        val portrait = context.resources.configuration.orientation !=
            Configuration.ORIENTATION_LANDSCAPE
        val (widthDp, heightDp) = currentWidgetSizeDp(options, portrait)
        val density = context.resources.displayMetrics.density
        val (widthPx, heightPx) = WidgetShapeArt.sizePx(
            widthDp = widthDp.toFloat(),
            heightDp = heightDp.toFloat(),
            density = density,
        )
        val fullTitle = context.getString(widgetTitleRes(settings.source))
        val title = if (settings.shape == WidgetShape.ROUNDED) {
            fullTitle
        } else {
            context.getString(widgetShapeTitleRes(settings.source))
        }
        val art = WidgetShapeArt.render(
            shape = settings.shape,
            widthPx = widthPx,
            heightPx = heightPx,
            base = bitmap,
            title = title,
            // El bitmap puede quedar más chico que el widget (límite de
            // Binder); escalar la densidad mantiene el texto del mismo
            // tamaño visual al estirarlo en el launcher.
            density = widthPx.toFloat() / widthDp.toFloat(),
            titleTypeface = ResourcesCompat.getFont(context, R.font.google_sans_flex_body_bold),
        )
        val views = buildWidgetViews(context, art.fitWidgetBudget(), fullTitle, launch)
        // Si mientras se descargaba cambió la configuración, la actualización
        // que corresponde ya está en curso: esta no debe sobrescribirla.
        currentCoroutineContext().ensureActive()
        if (store.widgetSettings(widgetId) != settings) return
        try {
            manager.updateAppWidget(widgetId, views)
        } catch (error: TransactionTooLargeException) {
            // Si el launcher rechaza el parcel, último intento con un bitmap
            // bastante más chico: es preferible un widget algo blando a que
            // quede en el placeholder.
            Log.w(TAG, "Widget bitmap too large, retrying smaller", error)
            manager.updateAppWidget(
                widgetId,
                buildWidgetViews(context, art.fitWidgetBudget(250_000), fullTitle, launch),
            )
        }
    }

    private fun buildWidgetViews(
        context: Context,
        bitmap: Bitmap,
        contentDescription: String,
        launch: PendingIntent,
    ): RemoteViews = RemoteViews(context.packageName, R.layout.widget_daily).apply {
        setImageViewBitmap(R.id.widget_image, bitmap)
        setContentDescription(R.id.widget_image, contentDescription)
        setOnClickPendingIntent(R.id.widget_root, launch)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val manager = AppWidgetManager.getInstance(context)
        val store = WidgetConfigPrefs(context)
        appWidgetIds.forEach { id ->
            // Tras el borrado real el id ya no está asociado a ningún
            // proveedor (AOSP desvincula antes de emitir el broadcast). Si
            // el id sigue apuntando a un widget —propio o ajeno—, el
            // broadcast no vino del sistema y no se toca su configuración.
            if (manager.getAppWidgetInfo(id) == null) {
                updateJobs.remove(id)?.cancel()
                store.removeWidgetSettings(id)
            }
        }
        super.onDeleted(context, appWidgetIds)
    }

    private companion object {
        const val TAG = "DailyWidget"
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val updateJobs = ConcurrentHashMap<Int, Job>()
    }
}

internal fun isOwnWidget(
    context: Context,
    manager: AppWidgetManager,
    widgetId: Int,
): Boolean {
    val provider = manager.getAppWidgetInfo(widgetId)?.provider ?: return false
    return provider.packageName == context.packageName &&
        provider.className == DailyWallpaperWidget::class.java.name
}

/**
 * Descarga la miniatura del fondo con el ImageLoader de la app y la devuelve
 * como bitmap de software ya acotado para un RemoteViews. También la usa la
 * pantalla de configuración para previsualizar el widget real.
 */
internal suspend fun loadWidgetBitmap(context: Context, wallpaper: Wallpaper): Bitmap? {
    val url = wallpaper.thumbnailUrl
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
            Log.w("DailyWidget", "Coil no pudo bajar el fondo del widget", result.throwable)
            null
        }
    }
}

/**
 * Achica el bitmap para que entre en un parcel de Binder: el límite de
 * transacción es ~1 MB y un ARGB de 800 px lo supera varias veces.
 */
private fun Bitmap.fitWidgetBudget(maxBytes: Int = 600_000): Bitmap {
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

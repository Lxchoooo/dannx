package com.dannx.walls.util

import android.app.Activity
import android.app.WallpaperManager
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.content.FileProvider
import androidx.core.graphics.scale
import androidx.core.net.toUri
import com.dannx.walls.BuildConfig
import com.dannx.walls.R
import com.dannx.walls.data.EDITOR_CACHE_FOLDER
import com.dannx.walls.data.SHARED_CACHE_FOLDER
import com.dannx.walls.data.WALLPAPER_TMP_FOLDER
import com.dannx.walls.data.Wallpaper
import com.dannx.walls.data.WallsApi
import com.dannx.walls.data.WallpaperActions
import com.dannx.walls.wallpaper.LiveWallpaperStore
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.Locale
import kotlinx.coroutines.withContext
import okhttp3.Request

enum class WallpaperTarget {
    SYSTEM,
    LOCK,
    BOTH,
}

/** Los ids vienen del catálogo remoto: nunca se usan tal cual en un nombre de archivo. */
private fun safeFileId(id: String): String =
    id.replace(Regex("[^A-Za-z0-9._-]"), "_").take(96)

/**
 * Aplica un bitmap al sistema. Es una interfaz para que las pruebas puedan
 * recorrer el flujo completo (descarga, recorte y destino) sin cambiar el fondo
 * real del dispositivo ni depender de permisos especiales.
 */
interface WallpaperApplier {
    /**
     * [cropHint] marca la porción visible del bitmap cuando este es más ancho
     * que la pantalla; el resto queda como margen para que el launcher lo
     * desplace.
     */
    fun apply(
        bitmap: Bitmap,
        target: WallpaperTarget,
        cropHint: Rect? = null,
    ): WallpaperTarget
}

/**
 * Implementación real sobre [WallpaperManager]. Si el bloqueo no se puede
 * modificar en este teléfono, cae a la pantalla de inicio.
 */
class AndroidWallpaperApplier(private val context: Context) : WallpaperApplier {
    override fun apply(
        bitmap: Bitmap,
        target: WallpaperTarget,
        cropHint: Rect?,
    ): WallpaperTarget {
        val manager = WallpaperManager.getInstance(context)
        return when (target) {
            WallpaperTarget.SYSTEM -> {
                manager.setBitmap(bitmap, cropHint, true, WallpaperManager.FLAG_SYSTEM)
                WallpaperTarget.SYSTEM
            }

            WallpaperTarget.LOCK -> {
                try {
                    manager.setBitmap(bitmap, cropHint, true, WallpaperManager.FLAG_LOCK)
                    WallpaperTarget.LOCK
                } catch (error: Exception) {
                    manager.setBitmap(bitmap, cropHint, true, WallpaperManager.FLAG_SYSTEM)
                    WallpaperTarget.SYSTEM
                }
            }

            WallpaperTarget.BOTH -> {
                try {
                    manager.setBitmap(
                        bitmap,
                        cropHint,
                        true,
                        WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK,
                    )
                    WallpaperTarget.BOTH
                } catch (error: Exception) {
                    manager.setBitmap(bitmap, cropHint, true, WallpaperManager.FLAG_SYSTEM)
                    try {
                        manager.setBitmap(bitmap, cropHint, true, WallpaperManager.FLAG_LOCK)
                        WallpaperTarget.BOTH
                    } catch (lockError: Exception) {
                        WallpaperTarget.SYSTEM
                    }
                }
            }
        }
    }
}

class WallpaperFiles(
    private val context: Context,
    private val applier: WallpaperApplier = AndroidWallpaperApplier(context),
) : WallpaperActions {
    private val defaultBufferSize = 64 * 1024

    /** Tope por imagen descargada o copiada (el bucket limita objetos a 25 MiB). */
    private val maxImageBytes = 32L * 1024 * 1024
    private val maxSharedFiles = 8
    private val sharedMaxAgeMs = 6 * 60 * 60 * 1000L
    private val prefixSize = 16

    private val client = WallsApi.defaultClient()
        .newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    /**
     * Descarga la imagen a disco escribiendo de a chunks, para no cargar el
     * archivo entero en memoria. Es cancelable: al cancelar el coroutine se
     * corta la escritura.
     */
    suspend fun downloadToFile(
        wallpaper: Wallpaper,
        destination: File,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> },
    ): File = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(wallpaper.imageUrl)
            .header("User-Agent", "DannX/${BuildConfig.VERSION_NAME}")
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body
            if (!response.isSuccessful || body == null) {
                throw IOException("No se pudo descargar la imagen (${response.code}).")
            }
            val contentType = response.header("Content-Type").orEmpty()
            if (contentType.isNotBlank() && !contentType.startsWith("image/")) {
                throw IOException("La respuesta no es una imagen.")
            }
            destination.parentFile?.mkdirs()
            val total = body.contentLength()
            var downloaded = 0L
            try {
                body.byteStream().use { input ->
                    destination.outputStream().use { output ->
                        val buffer = ByteArray(defaultBufferSize)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            downloaded += read
                            if (downloaded > maxImageBytes) {
                                throw IOException("La imagen supera el tamaño máximo permitido.")
                            }
                            output.write(buffer, 0, read)
                            onProgress(downloaded, total)
                        }
                        output.flush()
                    }
                }
            } catch (error: Exception) {
                destination.delete()
                throw error
            }
            destination
        }
    }

    /**
     * Guarda la imagen en la galería escribiendo el archivo directo sobre la
     * fila de MediaStore, sin cargar el archivo entero en memoria.
     */
    override suspend fun saveToGallery(
        wallpaper: Wallpaper,
        onProgress: (downloaded: Long, total: Long) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(wallpaper.imageUrl)
            .header("User-Agent", "DannX/${BuildConfig.VERSION_NAME}")
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body
            if (!response.isSuccessful || body == null) {
                throw IOException("No se pudo descargar la imagen (${response.code}).")
            }
            val contentType = response.header("Content-Type").orEmpty()
            if (contentType.isNotBlank() && !contentType.startsWith("image/")) {
                throw IOException("La respuesta no es una imagen.")
            }
            val total = body.contentLength()
            body.byteStream().use { input ->
                val prefix = ByteArray(prefixSize)
                var read = 0
                while (read < prefixSize) {
                    val step = input.read(prefix, read, prefixSize - read)
                    if (step < 0) break
                    read += step
                }
                val format = detectImageFormat(prefix.copyOf(read))
                    ?: mimeFromContentType(contentType)
                        .let { ImageFormat(it, extensionForMime(it)) }
                val values = ContentValues().apply {
                    put(
                        MediaStore.Images.Media.DISPLAY_NAME,
                        galleryFileName(wallpaper, format.extension),
                    )
                    put(MediaStore.Images.Media.MIME_TYPE, format.mime)
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/DannX",
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IOException("No se pudo crear el archivo en Galería.")
                try {
                    var downloaded = 0L
                    resolver.openOutputStream(uri)?.use { output ->
                        output.write(prefix, 0, read)
                        downloaded += read
                        onProgress(downloaded, total)
                        val buffer = ByteArray(defaultBufferSize)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val chunk = input.read(buffer)
                            if (chunk < 0) break
                            downloaded += chunk
                            if (downloaded > maxImageBytes) {
                                throw IOException("La imagen supera el tamaño máximo permitido.")
                            }
                            output.write(buffer, 0, chunk)
                            onProgress(downloaded, total)
                        }
                        currentCoroutineContext().ensureActive()
                        output.flush()
                    } ?: throw IOException("No se pudo escribir el archivo.")
                    currentCoroutineContext().ensureActive()
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    uri.toString()
                } catch (error: Exception) {
                    resolver.delete(uri, null, null)
                    throw error
                }
            }
        }
    }

    /**
     * Abre un archivo guardado en la galería con la app de imágenes del sistema.
     */
    fun open(uri: String): Boolean = runCatching {
        val parsed = uri.toUri()
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(parsed, context.contentResolver.getType(parsed) ?: "image/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (context !is Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    /**
     * Indica si el archivo guardado sigue existiendo en el dispositivo.
     */
    override fun exists(uri: String): Boolean = runCatching {
        context.contentResolver.openFileDescriptor(uri.toUri(), "r")?.use { true } ?: false
    }.getOrDefault(false)

    private fun galleryFileName(wallpaper: Wallpaper, extension: String): String {
        val slug = wallpaper.id
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(40)
            .ifBlank { "dannx" }
        return "dannx-$slug-${System.currentTimeMillis()}.$extension"
    }

    private fun mimeFromContentType(contentType: String): String = when {
        contentType.contains("png", ignoreCase = true) -> "image/png"
        contentType.contains("webp", ignoreCase = true) -> "image/webp"
        contentType.contains("gif", ignoreCase = true) -> "image/gif"
        contentType.contains("heic", ignoreCase = true) -> "image/heic"
        contentType.contains("heif", ignoreCase = true) -> "image/heif"
        contentType.contains("jpeg", ignoreCase = true) ||
            contentType.contains("jpg", ignoreCase = true) -> "image/jpeg"
        else -> "image/jpeg"
    }

    /**
     * Aplica el fondo de pantalla en la pantalla de inicio, en el bloqueo o en
     * ambas. Devuelve qué destino quedó aplicado realmente (algunos teléfonos no
     * permiten modificar el bloqueo).
     */
    override suspend fun setAsWallpaper(
        wallpaper: Wallpaper,
        target: WallpaperTarget,
    ): WallpaperTarget = withContext(Dispatchers.IO) {
        val screen = wallpaperTargetSize(context)
        val layout = staticWallpaperLayout(screen.x, screen.y)
        val folder = File(context.cacheDir, WALLPAPER_TMP_FOLDER).apply { mkdirs() }
        val temp = File(folder, "${safeFileId(wallpaper.id)}-${System.currentTimeMillis()}.img")
        try {
            downloadToFile(wallpaper, temp)
            val bitmap = decodeCroppedBitmap(temp, layout.width, layout.height)
            try {
                applier.apply(bitmap, target, layout.cropHint())
            } finally {
                bitmap.recycle()
            }
        } finally {
            temp.delete()
        }
    }

    /** Deja la foto recortada en el almacén que dibuja el fondo animado. */
    override suspend fun prepareLiveWallpaper(wallpaper: Wallpaper) =
        withContext(Dispatchers.IO) {
            val size = wallpaperTargetSize(context)
            val folder = File(context.cacheDir, WALLPAPER_TMP_FOLDER).apply { mkdirs() }
            val temp = File(
                folder,
                "${safeFileId(wallpaper.id)}-live-${System.currentTimeMillis()}.img",
            )
            try {
                downloadToFile(wallpaper, temp)
                val bitmap = decodeCroppedBitmap(temp, size.x, size.y)
                try {
                    LiveWallpaperStore(context).save(bitmap)
                } finally {
                    bitmap.recycle()
                }
            } finally {
                temp.delete()
            }
        }

    /**
     * Aplica una imagen que llegó desde otra app. Se copia a un temporal para
     * poder recortarla por regiones sin cargar la foto completa en memoria.
     */
    suspend fun setAsWallpaper(uri: Uri, target: WallpaperTarget): WallpaperTarget =
        withContext(Dispatchers.IO) {
            val screen = wallpaperTargetSize(context)
            val layout = staticWallpaperLayout(screen.x, screen.y)
            val folder = File(context.cacheDir, WALLPAPER_TMP_FOLDER).apply { mkdirs() }
            val temp = File(folder, "shared-${System.currentTimeMillis()}.img")
            try {
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw IOException("No se pudo abrir la imagen compartida.")
                input.use { source ->
                    temp.outputStream().use { output ->
                        val buffer = ByteArray(defaultBufferSize)
                        var copied = 0L
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = source.read(buffer)
                            if (read < 0) break
                            copied += read
                            if (copied > maxImageBytes) {
                                throw IOException("La imagen supera el tamaño máximo permitido.")
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                }
                val bitmap = decodeCroppedBitmap(temp, layout.width, layout.height)
                try {
                    applier.apply(bitmap, target, layout.cropHint())
                } finally {
                    bitmap.recycle()
                }
            } finally {
                temp.delete()
            }
        }

    /**
     * Copia una imagen compartida externa a un archivo propio en la caché
     * del editor, para editarla antes de aplicar. Acepta content:// (se lee
     * con el ContentResolver) y https:// (se descarga con el cliente de la
     * app, con el mismo tope de tamaño que el resto de las descargas). El
     * archivo lo borra quien lo pidió al cerrar el editor.
     */
    suspend fun copySharedImage(source: Uri): File = withContext(Dispatchers.IO) {
        val folder = File(context.cacheDir, EDITOR_CACHE_FOLDER).apply { mkdirs() }
        val destination = File(folder, "shared-${System.currentTimeMillis()}.img")
        try {
            if (source.scheme == "https") {
                downloadToFile(
                    Wallpaper(
                        id = "shared",
                        title = "",
                        category = "",
                        imageUrl = source.toString(),
                    ),
                    destination,
                )
            } else {
                val input = context.contentResolver.openInputStream(source)
                    ?: throw IOException("No se pudo abrir la imagen compartida.")
                input.use { stream ->
                    destination.outputStream().use { output ->
                        val buffer = ByteArray(defaultBufferSize)
                        var copied = 0L
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = stream.read(buffer)
                            if (read < 0) break
                            copied += read
                            if (copied > maxImageBytes) {
                                throw IOException("La imagen supera el tamaño máximo permitido.")
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                }
            }
            destination
        } catch (error: Exception) {
            destination.delete()
            throw error
        }
    }

    /**
     * Aplica varias imágenes compartidas en orden. Devuelve cuántas se
     * aplicaron; si ninguna se pudo aplicar, propaga el primer error.
     */
    suspend fun setAsWallpaper(uris: List<Uri>, target: WallpaperTarget): Int =
        withContext(Dispatchers.IO) {
            if (uris.isEmpty()) throw IOException("No hay imágenes para aplicar.")
            var applied = 0
            var failure: Throwable? = null
            uris.forEach { uri ->
                try {
                    setAsWallpaper(uri, target)
                    applied += 1
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    if (failure == null) failure = error
                }
            }
            if (applied == 0) {
                throw failure ?: IOException("No se pudo aplicar la imagen.")
            }
            applied
        }

    /**
     * Aplica un bitmap ya editado, sin volver a descargarlo ni recortarlo.
     * El editor genera la imagen final en segundo plano y la entrega acá.
     */
    suspend fun applyEditedWallpaper(
        bitmap: Bitmap,
        target: WallpaperTarget,
        cropHint: Rect? = null,
    ): WallpaperTarget = withContext(Dispatchers.IO) {
        applier.apply(bitmap, target, cropHint)
    }

    /**
     * Prepara la imagen para compartirla: la copia en la carpeta de caché con la
     * extensión real, borra las copias viejas y devuelve la uri con permisos
     * temporales. No deja copias en la galería.
     */
    override suspend fun prepareShare(wallpaper: Wallpaper): SharedImage {
        val folder = sharedFolder()
        pruneSharedCache(folder)
        return prepareShareFile(wallpaper, folder)
    }

    /**
     * Prepara un lote para compartir. La poda se hace una sola vez al empezar:
     * si cada archivo podara por su cuenta, una selección de más de
     * [maxSharedFiles] borraría los primeros del mismo lote antes de abrir el
     * selector.
     */
    override suspend fun prepareShareMany(wallpapers: List<Wallpaper>): List<SharedImage> {
        if (wallpapers.isEmpty()) return emptyList()
        val folder = sharedFolder()
        pruneSharedCache(folder)
        return wallpapers.map { prepareShareFile(it, folder) }
    }

    private fun sharedFolder(): File =
        File(context.cacheDir, SHARED_CACHE_FOLDER).apply { mkdirs() }

    private suspend fun prepareShareFile(wallpaper: Wallpaper, folder: File): SharedImage {
        val baseName = "dannx-${safeFileId(wallpaper.id)}-${System.currentTimeMillis()}"
        val temp = File(folder, "$baseName.part")
        var finalFile: File? = null
        try {
            downloadToFile(wallpaper, temp)
            val format = detectImageFormat(temp.readHeader(prefixSize))
                ?: ImageFormat("image/jpeg", "jpg")
            val file = File(folder, "$baseName.${format.extension}")
            finalFile = file
            if (!temp.renameTo(file)) {
                temp.copyTo(file, overwrite = true)
                temp.delete()
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            return SharedImage(uri = uri.toString(), mime = format.mime)
        } catch (error: Exception) {
            temp.delete()
            finalFile?.delete()
            throw error
        }
    }

    private fun File.readHeader(size: Int): ByteArray {
        val header = ByteArray(size)
        var read = 0
        inputStream().use { input ->
            while (read < size) {
                val step = input.read(header, read, size - read)
                if (step < 0) break
                read += step
            }
        }
        return header.copyOf(read)
    }

    private fun pruneSharedCache(folder: File) {
        val files = folder.listFiles()?.toList() ?: return
        sharedFilesToDelete(
            files = files,
            keep = maxSharedFiles,
            now = System.currentTimeMillis(),
            maxAgeMs = sharedMaxAgeMs,
        ).forEach { it.delete() }
    }

    override fun share(image: SharedImage, title: String) {
        val uri = image.uri.toUri()
        val send = Intent(Intent.ACTION_SEND).apply {
            type = image.mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, title)
            clipData = ClipData.newRawUri("DannX", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, context.getString(R.string.share_chooser_title)).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooser)
    }

    override fun shareMany(images: List<SharedImage>, title: String) {
        if (images.isEmpty()) return
        val uris = images.map { it.uri.toUri() }
        val clip = ClipData.newRawUri("DannX", uris.first()).apply {
            uris.drop(1).forEach { addItem(ClipData.Item(it)) }
        }
        val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            putExtra(Intent.EXTRA_TITLE, title)
            clipData = clip
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, context.getString(R.string.share_chooser_title)).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooser)
    }

}

/**
 * Archivos de la carpeta de compartir que hay que borrar: los que sobran del
 * tope (se conservan los más recientes) y los que pasaron la edad máxima.
 */
internal fun sharedFilesToDelete(
    files: List<File>,
    keep: Int,
    now: Long,
    maxAgeMs: Long,
): Set<File> {
    val newest = files.sortedBy { it.lastModified() }
        .takeLast(keep.coerceAtLeast(0))
        .toSet()
    val deadline = now - maxAgeMs
    return files.filterTo(mutableSetOf()) { it !in newest || it.lastModified() < deadline }
}

/**
 * Decodifica solo la región central necesaria y con muestreo, para que una
 * imagen enorme no se cargue completa en memoria.
 */
internal fun decodeCroppedBitmap(
    file: File,
    targetWidth: Int,
    targetHeight: Int,
): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    val sourceWidth = bounds.outWidth
    val sourceHeight = bounds.outHeight
    if (sourceWidth <= 0 || sourceHeight <= 0) {
        throw IOException("La imagen no se pudo decodificar.")
    }
    val crop = centerCropRect(sourceWidth, sourceHeight, targetWidth, targetHeight)
    val sampleSize = calculateInSampleSize(crop.width, crop.height, targetWidth, targetHeight)
    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val region = runCatching {
        val decoder = BitmapRegionDecoder.newInstance(file.absolutePath, false)
        try {
            decoder.decodeRegion(Rect(crop.left, crop.top, crop.right, crop.bottom), options)
        } finally {
            @Suppress("DEPRECATION")
            runCatching { decoder.recycle() }
        }
    }.getOrNull()
    val fullSample = maxOf(sampleSize, fullDecodeSampleSize(sourceWidth, sourceHeight))
    val fullOptions = BitmapFactory.Options().apply {
        inSampleSize = fullSample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val cropped = region ?: decodeAndCropWholeFile(
        file = file,
        crop = crop,
        sourceWidth = sourceWidth,
        sourceHeight = sourceHeight,
        options = fullOptions,
    )
    if (cropped.width == targetWidth && cropped.height == targetHeight) {
        return cropped
    }
    val scaled = cropped.scale(targetWidth, targetHeight, true)
    if (scaled != cropped) {
        cropped.recycle()
    }
    return scaled
}

private fun decodeAndCropWholeFile(
    file: File,
    crop: CropRect,
    sourceWidth: Int,
    sourceHeight: Int,
    options: BitmapFactory.Options,
): Bitmap {
    val full = BitmapFactory.decodeFile(file.absolutePath, options)
        ?: throw IOException("La imagen no se pudo decodificar.")
    val x = ((crop.left.toLong() * full.width) / sourceWidth).toInt()
        .coerceIn(0, (full.width - 1).coerceAtLeast(0))
    val y = ((crop.top.toLong() * full.height) / sourceHeight).toInt()
        .coerceIn(0, (full.height - 1).coerceAtLeast(0))
    val right = ((crop.right.toLong() * full.width) / sourceWidth).toInt()
        .coerceIn(x + 1, full.width)
    val bottom = ((crop.bottom.toLong() * full.height) / sourceHeight).toInt()
        .coerceIn(y + 1, full.height)
    val cropped = Bitmap.createBitmap(full, x, y, right - x, bottom - y)
    if (cropped != full) {
        full.recycle()
    }
    return cropped
}

/**
 * Tamaño real de la pantalla en píxeles, con los valores de WallpaperManager
 * como respaldo.
 */
internal fun wallpaperTargetSize(context: Context): android.graphics.Point {
    val metrics = DisplayMetrics()
    runCatching {
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
    }
    val manager = WallpaperManager.getInstance(context)
    val width = if (metrics.widthPixels > 0) metrics.widthPixels else manager.desiredMinimumWidth
    val height = if (metrics.heightPixels > 0) metrics.heightPixels else manager.desiredMinimumHeight
    return android.graphics.Point(width.coerceAtLeast(1), height.coerceAtLeast(1))
}

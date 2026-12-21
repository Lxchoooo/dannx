package com.dannx.walls.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.core.graphics.scale
import com.dannx.walls.util.extensionForMime
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max

/**
 * Imagen lista para subir: archivo local, tipo, extensión y medidas reales.
 *
 * El almacenamiento del catálogo solo acepta JPG, PNG y WebP, y las fotos de
 * algunos teléfonos llegan en HEIC/HEIF. Por eso todo lo que no entra en esos
 * formatos (o supera el límite de peso) se convierte a JPEG antes de subirlo.
 */
internal data class PreparedImage(
    val file: File,
    val mime: String,
    val extension: String,
    val width: Int,
    val height: Int,
)

private val ALLOWED_MIME = setOf("image/jpeg", "image/png", "image/webp")

/** Lado máximo al convertir: se mantiene la calidad de pantalla alta. */
private const val MAX_DIMENSION = 4320

/** Ancho máximo de la copia de pantalla que usan hero y detalle. */
private const val DISPLAY_MAX_WIDTH = 1440
private const val DISPLAY_QUALITY = 80
private const val THUMB_QUALITY = 70

/** Archivos temporales de una subida con sus variantes WebP ya generadas. */
internal data class WallpaperVariants(
    val thumb: PreparedImage,
    val display: PreparedImage,
) {
    fun delete() {
        thumb.file.delete()
        display.file.delete()
    }
}

/**
 * Genera las dos variantes propias del catálogo, sin depender de Supabase Pro:
 * una miniatura 540×960 con recorte cover (igual que la grilla) y una copia de
 * pantalla de hasta 1440 px de ancho (hero/detalle). El original se conserva
 * para aplicar/descargar. Si no se puede decodificar devuelve null: publicar
 * sigue funcionando y la app cae al original.
 */
internal fun prepareWallpaperVariants(
    context: Context,
    source: File,
): WallpaperVariants? {
    val decoded = decodeVariantSource(source) ?: return null
    val display = scaleToMaxWidth(decoded, DISPLAY_MAX_WIDTH)
    val thumb = centerCrop(display, WallpaperThumbWidth, WallpaperThumbHeight)
    try {
        val dir = File(context.cacheDir, UPLOADS_CACHE_FOLDER).apply { mkdirs() }
        val stamp = System.nanoTime()
        val thumbFile = File(dir, "thumb-$stamp.$WallpaperVariantExtension")
        val displayFile = File(dir, "display-$stamp.$WallpaperVariantExtension")
        if (!compressWebp(thumb, thumbFile, THUMB_QUALITY) ||
            !compressWebp(display, displayFile, DISPLAY_QUALITY)
        ) {
            thumbFile.delete()
            displayFile.delete()
            return null
        }
        return WallpaperVariants(
            thumb = PreparedImage(
                file = thumbFile,
                mime = "image/webp",
                extension = WallpaperVariantExtension,
                width = thumb.width,
                height = thumb.height,
            ),
            display = PreparedImage(
                file = displayFile,
                mime = "image/webp",
                extension = WallpaperVariantExtension,
                width = display.width,
                height = display.height,
            ),
        )
    } finally {
        if (thumb !== display && thumb !== decoded) thumb.recycle()
        if (display !== decoded) display.recycle()
        decoded.recycle()
    }
}

private fun decodeVariantSource(file: File): Bitmap? {
    val decoded = runCatching {
        val source = ImageDecoder.createSource(file)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val width = info.size.width
            val height = info.size.height
            if (width > DISPLAY_MAX_WIDTH && height > 0) {
                val targetHeight = (height.toLong() * DISPLAY_MAX_WIDTH / width)
                    .toInt()
                    .coerceAtLeast(1)
                decoder.setTargetSize(DISPLAY_MAX_WIDTH, targetHeight)
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = false
        }
    }.getOrNull()
    if (decoded != null) return decoded
    return runCatching {
        BitmapFactory.decodeFile(file.absolutePath)
    }.getOrNull()
}

private fun scaleToMaxWidth(source: Bitmap, maxWidth: Int): Bitmap {
    if (source.width <= maxWidth) return source
    val height = ceil(source.height.toDouble() * maxWidth / source.width)
        .toInt()
        .coerceAtLeast(1)
    return Bitmap.createScaledBitmap(source, maxWidth, height, true)
}

private fun centerCrop(source: Bitmap, targetWidth: Int, targetHeight: Int): Bitmap {
    if (source.width == targetWidth && source.height == targetHeight) return source
    val scale = max(
        targetWidth.toFloat() / source.width,
        targetHeight.toFloat() / source.height,
    )
    val scaledWidth = ceil(source.width * scale.toDouble())
        .toInt()
        .coerceAtLeast(targetWidth)
    val scaledHeight = ceil(source.height * scale.toDouble())
        .toInt()
        .coerceAtLeast(targetHeight)
    val scaled = Bitmap.createScaledBitmap(source, scaledWidth, scaledHeight, true)
    val x = (scaledWidth - targetWidth) / 2
    val y = (scaledHeight - targetHeight) / 2
    val cropped = Bitmap.createBitmap(scaled, x, y, targetWidth, targetHeight)
    // `createScaledBitmap` puede devolver el mismo bitmap si mide igual: no
    // hay que reciclar la fuente, que sigue viva para comprimir el display.
    if (cropped !== scaled && scaled !== source) scaled.recycle()
    return cropped
}

@Suppress("DEPRECATION")
private fun compressWebp(bitmap: Bitmap, file: File, quality: Int): Boolean {
    val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Bitmap.CompressFormat.WEBP_LOSSY
    } else {
        Bitmap.CompressFormat.WEBP
    }
    val ok = runCatching {
        file.outputStream().use { out -> bitmap.compress(format, quality, out) }
    }.getOrDefault(false)
    return ok && file.length() > 0
}

internal fun prepareUploadImage(
    context: Context,
    uri: Uri,
    maxBytes: Long,
): PreparedImage {
    val resolver = context.contentResolver
    val declared = normalizeMime(resolver.getType(uri))
    val dir = File(context.cacheDir, UPLOADS_CACHE_FOLDER).apply { mkdirs() }
    val knownSize = runCatching {
        resolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
    }.getOrNull()?.takeIf { it > 0 }

    if (declared in ALLOWED_MIME && (knownSize == null || knownSize <= maxBytes)) {
        val file = File(dir, "upload-${System.nanoTime()}.${extensionForMime(declared)}")
        if (copyToFile(context, uri, file, maxBytes) != null && stripImageMetadata(file)) {
            val (width, height) = readBounds(context, uri)
            return PreparedImage(file, declared, extensionForMime(declared), width, height)
        }
        file.delete()
    }
    return convertToJpeg(context, uri, dir, maxBytes)
}

private fun stripImageMetadata(file: File): Boolean {
    if (!NativeMetadata.loaded) return false
    val clean = File(file.parentFile, "${file.name}.clean")
    clean.delete()
    return try {
        if (!NativeMetadata.sanitizeFile(file.absolutePath, clean.absolutePath)) {
            clean.delete()
            return false
        }
        if (!clean.isFile || clean.length() <= 0L) {
            clean.delete()
            return false
        }
        Files.move(clean.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        true
    } catch (_: Exception) {
        clean.delete()
        false
    }
}

/** SHA-256 del archivo preparado, en hexadecimal minúscula. */
internal fun sha256Hex(file: File): String {
    val digest = java.security.MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    val bytes = digest.digest()
    return buildString(bytes.size * 2) {
        bytes.forEach { byte ->
            val value = byte.toInt() and 0xFF
            append("0123456789abcdef"[value ushr 4])
            append("0123456789abcdef"[value and 0x0F])
        }
    }
}

private fun normalizeMime(raw: String?): String {
    val mime = raw?.trim()?.lowercase(Locale.ROOT).orEmpty()
    return when (mime) {
        "image/jpg", "image/pjpeg" -> "image/jpeg"
        "image/x-png" -> "image/png"
        "" -> "image/jpeg"
        else -> mime
    }
}

/**
 * Copia el archivo elegido a la caché para que la subida tenga un tamaño
 * exacto. Devuelve null si supera el límite (así se convierte y comprime).
 */
private fun copyToFile(
    context: Context,
    uri: Uri,
    file: File,
    maxBytes: Long,
): Long? {
    val input = context.contentResolver.openInputStream(uri) ?: return null
    var total = 0L
    input.use { stream ->
        file.outputStream().use { out ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) return null
                out.write(buffer, 0, read)
            }
        }
    }
    return total.takeIf { it > 0 }
}

private fun convertToJpeg(
    context: Context,
    uri: Uri,
    dir: File,
    maxBytes: Long,
): PreparedImage {
    val (sourceWidth, sourceHeight) = readBounds(context, uri)
    val longest = max(sourceWidth, sourceHeight)
    val initialScale = if (longest > MAX_DIMENSION) {
        MAX_DIMENSION.toFloat() / longest
    } else {
        1f
    }
    var current: Bitmap = decodeScaled(context, uri, initialScale)
        ?: throw DannXError.Unexpected(
            "No se pudo leer la imagen. Probá con un JPG, PNG o WebP.",
        )
    var quality = 92
    var attempts = 0
    try {
        while (attempts < 10) {
            attempts++
            val file = File(dir, "upload-${System.nanoTime()}.jpg")
            file.outputStream().use { out ->
                current.compress(Bitmap.CompressFormat.JPEG, quality, out)
            }
            if (file.length() > 0 && file.length() <= maxBytes) {
                return PreparedImage(file, "image/jpeg", "jpg", current.width, current.height)
            }
            file.delete()
            if (quality > 60) {
                quality -= 12
            } else {
                val next = current.scale(
                    (current.width * 0.8f).toInt().coerceAtLeast(1),
                    (current.height * 0.8f).toInt().coerceAtLeast(1),
                    true,
                )
                if (next !== current) {
                    current.recycle()
                    current = next
                }
            }
        }
        throw DannXError.Unexpected(
            "La imagen sigue siendo muy pesada después de optimizarla. Probá con otra.",
        )
    } finally {
        if (!current.isRecycled) current.recycle()
    }
}

private fun decodeScaled(context: Context, uri: Uri, scale: Float): Bitmap? {
    return runCatching {
        if (scale <= 0f) return@runCatching null
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val width = (info.size.width * scale).toInt().coerceAtLeast(1)
            val height = (info.size.height * scale).toInt().coerceAtLeast(1)
            decoder.setTargetSize(width, height)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = false
        }
    }.getOrNull() ?: runCatching {
        val options = BitmapFactory.Options().apply { inSampleSize = sampleFor(scale) }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        }
    }.getOrNull()
}

private fun sampleFor(scale: Float): Int {
    if (scale >= 1f) return 1
    var sample = 1
    while (sample * 2 <= 1f / scale) sample *= 2
    return sample
}

private fun readBounds(context: Context, uri: Uri): Pair<Int, Int> {
    runCatching {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        var width = 0
        var height = 0
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            width = info.size.width
            height = info.size.height
            decoder.setTargetSize(1, 1)
        }
        if (width > 0 && height > 0) return width to height
    }
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        }
    }
    return options.outWidth.coerceAtLeast(0) to options.outHeight.coerceAtLeast(0)
}

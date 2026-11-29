package com.dannx.walls.util

import java.util.Locale
import kotlin.math.round

/** Formatea un tamaño en bytes con la unidad más legible. */
fun formatFileSize(bytes: Long, locale: Locale = Locale.getDefault()): String {
    val safe = bytes.coerceAtLeast(0L)
    if (safe < 1024L) return "$safe B"

    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = safe.toDouble()
    var index = -1
    while (value >= 1024.0 && index < units.lastIndex) {
        value /= 1024.0
        index++
    }
    // Se redondea antes de elegir los decimales: 1023.9 KB tiene que mostrarse
    // como 1 MB, no como 1024 KB.
    var rounded = if (value >= 100.0) round(value) else round(value * 10.0) / 10.0
    if (rounded >= 1024.0 && index < units.lastIndex) {
        rounded /= 1024.0
        index++
    }
    val pattern = if (rounded >= 100.0 || rounded % 1.0 == 0.0) "%.0f %s" else "%.1f %s"
    return String.format(locale, pattern, rounded, units[index])
}

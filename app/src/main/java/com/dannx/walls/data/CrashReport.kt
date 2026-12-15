package com.dannx.walls.data

import java.time.Instant
import java.util.IdentityHashMap

/**
 * Arma el texto del informe del último cierre inesperado.
 *
 * Deliberadamente no incluye el mensaje de la excepción: los mensajes
 * suelen traer rutas, URLs o datos de la operación que falló. Quedan la
 * versión, la versión de Android, el modelo, la hora, el tipo de excepción
 * y la pila, que alcanza para ubicar el fallo junto con el mapping de la
 * build (ver `docs/crash-reports.md`).
 */
object CrashReports {

    fun build(
        threadName: String,
        error: Throwable,
        versionName: String,
        versionCode: Int,
        sdkInt: Int,
        deviceModel: String,
        timestampMillis: Long,
    ): String {
        val report = StringBuilder()
        report.append("DannX crash report\n")
        report.append("version: ").append(versionName).append(" (").append(versionCode).append(")\n")
        report.append("android: ").append(sdkInt).append('\n')
        report.append("device: ").append(singleLine(deviceModel)).append('\n')
        report.append("thread: ").append(singleLine(threadName)).append('\n')
        report.append("time: ").append(Instant.ofEpochMilli(timestampMillis)).append('\n')

        val visited = IdentityHashMap<Throwable, Boolean>()
        var current: Throwable? = error
        var first = true
        while (current != null && !visited.containsKey(current)) {
            visited[current] = true
            if (first) {
                report.append("exception: ").append(current.javaClass.name).append('\n')
                first = false
            } else {
                report.append("caused by: ").append(current.javaClass.name).append('\n')
            }
            report.append("stack:\n")
            for (frame in current.stackTrace) {
                report.append(" at ").append(frame).append('\n')
            }
            current = current.cause
        }
        return report.toString()
    }

    private fun singleLine(value: String): String =
        value.replace('\n', ' ').replace('\r', ' ').trim().take(MAX_FIELD_LENGTH)

    private const val MAX_FIELD_LENGTH = 80
}

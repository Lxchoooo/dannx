package com.dannx.walls.data

import android.content.Context
import java.io.File

/**
 * Guarda solo el informe más reciente, en el almacenamiento privado de la
 * app. Nada de esto sale del dispositivo por sí solo: el usuario lo ve y lo
 * comparte a mano desde Ajustes si quiere.
 */
class LastCrashStore(
    private val directory: File,
) {
    private val reportFile = File(directory, FILE_NAME)

    fun save(report: String): Boolean = runCatching {
        directory.mkdirs()
        val temp = File(directory, "$FILE_NAME.tmp")
        temp.writeText(report)
        if (!temp.renameTo(reportFile)) {
            temp.copyTo(reportFile, overwrite = true)
            temp.delete()
        }
        true
    }.getOrDefault(false)

    fun load(): String? = runCatching {
        if (reportFile.isFile) reportFile.readText() else null
    }.getOrNull()

    companion object {
        private const val FILE_NAME = "last.txt"

        fun create(context: Context): LastCrashStore =
            LastCrashStore(File(context.filesDir, "crash-reports"))
    }
}

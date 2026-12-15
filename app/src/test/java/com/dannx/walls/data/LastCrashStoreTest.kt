package com.dannx.walls.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Solo el último informe queda guardado: cada cierre reemplaza al anterior
 * y nada se acumula en el dispositivo.
 */
class LastCrashStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `sin informe guardado la lectura es nula`() {
        val store = LastCrashStore(File(tempFolder.root, "crash-reports"))

        assertNull(store.load())
    }

    @Test
    fun `guardar y leer conserva el informe`() {
        val store = LastCrashStore(File(tempFolder.root, "crash-reports"))

        assertTrue(store.save("primer informe"))
        assertEquals("primer informe", store.load())
    }

    @Test
    fun `un informe nuevo reemplaza al anterior`() {
        val directory = File(tempFolder.root, "crash-reports")
        val store = LastCrashStore(directory)

        store.save("primer informe")
        store.save("segundo informe")

        assertEquals("segundo informe", store.load())
        assertEquals(listOf("last.txt"), directory.listFiles()?.map { it.name })
    }
}

package com.dannx.walls.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * El informe del último cierre guarda lo necesario para ubicar el fallo y
 * nada de lo que traía el mensaje de la excepción.
 */
class CrashReportTest {

    @Test
    fun `el informe incluye versión, excepción y pila, sin el mensaje`() {
        val error = sampleError("fallo con token-secreto-123 y correo@example.com")

        val report = CrashReports.build(
            threadName = "main",
            error = error,
            versionName = "1.9.5",
            versionCode = 42,
            sdkInt = 34,
            deviceModel = "Pixel 8",
            timestampMillis = 0L,
        )

        assertTrue(report.contains("version: 1.9.5 (42)"))
        assertTrue(report.contains("android: 34"))
        assertTrue(report.contains("device: Pixel 8"))
        assertTrue(report.contains("thread: main"))
        assertTrue(report.contains("exception: java.lang.IllegalStateException"))
        assertTrue(report.contains("at com.dannx.walls.Fake.run(Fake.kt:42)"))
        assertFalse(report.contains("token-secreto-123"))
        assertFalse(report.contains("correo@example.com"))
    }

    @Test
    fun `la cadena de causas conserva cada tipo sin sus mensajes`() {
        val cause = IllegalArgumentException("mensaje interno secreto").apply {
            stackTrace = arrayOf(StackTraceElement("com.dannx.walls.Cause", "fail", "Cause.kt", 7))
        }
        val error = sampleError("mensaje externo secreto").apply { initCause(cause) }

        val report = CrashReports.build(
            threadName = "main",
            error = error,
            versionName = "1.9.5",
            versionCode = 42,
            sdkInt = 34,
            deviceModel = "Pixel 8",
            timestampMillis = 0L,
        )

        assertTrue(report.contains("caused by: java.lang.IllegalArgumentException"))
        assertTrue(report.contains("at com.dannx.walls.Cause.fail(Cause.kt:7)"))
        assertFalse(report.contains("mensaje interno secreto"))
        assertFalse(report.contains("mensaje externo secreto"))
    }

    @Test
    fun `los campos de texto no pueden inyectar líneas nuevas`() {
        val report = CrashReports.build(
            threadName = "main\nfake-line: injected",
            error = sampleError("boom"),
            versionName = "1.9.5",
            versionCode = 42,
            sdkInt = 34,
            deviceModel = "Pixel\rinjected2",
            timestampMillis = 0L,
        )

        assertFalse(report.contains("\nfake-line:"))
        assertFalse(report.lines().any { it.startsWith("injected2") })
        assertEquals(1, report.lines().count { it.startsWith("device:") })
        assertTrue(report.lines().contains("device: Pixel injected2"))
    }

    private fun sampleError(message: String): IllegalStateException =
        IllegalStateException(message).apply {
            stackTrace = arrayOf(
                StackTraceElement("com.dannx.walls.Fake", "run", "Fake.kt", 42),
            )
        }
}

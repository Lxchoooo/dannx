package com.dannx.walls.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * Reintentos con espera exponencial para fallos transitorios.
 * La espera es inyectable para poder probarla sin dormir de verdad.
 */
class RetryPolicy(
    val maxAttempts: Int = 3,
    val initialDelayMillis: Long = 400,
    private val sleeper: suspend (Long) -> Unit = { delay(it) },
) {
    /**
     * Ejecuta [block] reintentando solo cuando [shouldRetry] lo indica.
     */
    suspend fun <T> run(
        shouldRetry: (Throwable) -> Boolean = { it.isTransient() },
        block: suspend (attempt: Int) -> T,
    ): T {
        var attempt = 0
        var lastError: Throwable? = null
        while (attempt < maxAttempts) {
            try {
                return block(attempt)
            } catch (error: CancellationException) {
                // La cancelación nunca se reintenta, aunque quien llama pase
                // un [shouldRetry] que acepte cualquier error.
                throw error
            } catch (error: Throwable) {
                lastError = error
                if (!shouldRetry(error) || attempt == maxAttempts - 1) {
                    throw error
                }
                sleeper(delayFor(attempt))
                attempt += 1
            }
        }
        throw lastError ?: IllegalStateException("Reintento sin error")
    }

    /**
     * Espera para el intento [attempt] (0 based): 400 ms, 800 ms, 1600 ms…
     */
    fun delayFor(attempt: Int): Long = initialDelayMillis shl attempt.coerceAtLeast(0)
}

/**
 * Un error se puede reintentar si la red puede mejorar. Los errores tipados
 * delegan en [isRetryable] para que la decisión viva en un solo lugar.
 */
fun Throwable.isTransient(): Boolean = when (this) {
    is DannXError -> isRetryable()
    is java.io.IOException -> true
    else -> false
}

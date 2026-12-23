package com.dannx.walls.data

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import java.io.ByteArrayOutputStream

/** Respuesta HTTP ya leída, para decidir errores fuera del cliente. */
internal data class HttpResult(val code: Int, val body: String)

internal fun errorFor(code: Int, body: String): DannXError = when (code) {
    401 -> DannXError.SessionExpired
    403 -> DannXError.Forbidden
    408 -> DannXError.Server(code)
    429 -> DannXError.Server(code)
    in 500..599 -> DannXError.Server(code)
    else -> DannXError.Unexpected(
        "El servidor respondió $code${if (body.isBlank()) "" else ": ${body.take(120)}"}",
    )
}

/** Tope para cuerpos de respuesta completos en memoria (JSON de la API). */
internal const val MAX_HTTP_BODY_BYTES = 8 * 1024 * 1024

/**
 * Lee el cuerpo completo con un tope de bytes: un servidor comprometido no
 * debe poder agotar la memoria con una sola respuesta sin límite.
 */
internal fun ResponseBody.readCappedString(
    maxBytes: Int = MAX_HTTP_BODY_BYTES,
): String {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    var total = 0
    byteStream().use { input ->
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) {
                throw DannXError.Unexpected("La respuesta supera el tamaño máximo permitido.")
            }
            out.write(buffer, 0, read)
        }
    }
    return out.toString("UTF-8")
}

internal fun OkHttpClient.runRequest(request: Request): HttpResult =
    newCall(request).execute().use { response ->
        HttpResult(response.code, response.body?.readCappedString().orEmpty())
    }

internal fun HttpResult.readBody(allowConflict: Boolean = false): String {
    if (code == 401) {
        throw DannXError.SessionExpired
    }
    if (code == 409 && allowConflict) {
        return body
    }
    if (code !in 200..299) {
        throw errorFor(code, body)
    }
    return body
}

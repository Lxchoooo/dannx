package com.dannx.walls.data

/**
 * Literal de arreglo para los filtros de PostgREST. Cada valor va entre
 * comillas para que las etiquetas con comas, llaves o comillas no rompan el
 * parámetro.
 */
internal fun postgrestArray(values: Collection<String>): String =
    values.joinToString(separator = ",", prefix = "{", postfix = "}") { value ->
        "\"" + value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"") + "\""
    }

/**
 * Literal de lista para el operador `in` de PostgREST. Cada valor va entre
 * comillas para que comas, paréntesis o comillas no separen la lista, y el
 * resultado entero se codifica como un solo parámetro de consulta.
 */
internal fun postgrestInList(values: Collection<String>): String =
    values.joinToString(separator = ",", prefix = "(", postfix = ")") { value ->
        "\"" + value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"") + "\""
    }

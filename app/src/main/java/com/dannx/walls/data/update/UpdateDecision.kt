package com.dannx.walls.data.update

/**
 * Decide si la release publicada es más nueva que la build instalada.
 *
 * El nombre de versión manda: `1.10.0` siempre gana a `1.9.9`. El
 * `versionCode` solo desempata cuando los nombres son iguales, que es lo que
 * pasa entre una build de `main` y la release de esa misma versión. Las
 * releases que no publican su código se siguen comparando solo por nombre.
 */
internal fun isUpdateAvailable(
    latest: AppVersion,
    latestCode: Int?,
    current: AppVersion,
    currentCode: Int,
): Boolean {
    val byName = latest.compareTo(current)
    if (byName != 0) return byName > 0
    return latestCode != null && latestCode > currentCode
}

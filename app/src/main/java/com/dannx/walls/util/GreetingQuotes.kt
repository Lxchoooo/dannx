package com.dannx.walls.util

import java.util.Calendar
import kotlin.random.Random

/** Franja del día para el saludo rotativo de Inicio, estilo Morphe. */
enum class GreetingBucket {
    MORNING,
    AFTERNOON,
    EVENING,
    LATE,
    SUPER_LATE,
}

/**
 * Lógica pura del saludo bajo el título: franja horaria y bolsa barajada.
 * Los índices apuntan al pool `onboarding_quotes`, alineado entre idiomas
 * por construcción: las primeras cinco son generales y el resto tiene
 * franja propia.
 */
object GreetingQuotes {
    private val GENERAL = listOf(0, 1, 2, 3, 4)

    private val SPECIFIC: Map<GreetingBucket, List<Int>> = mapOf(
        GreetingBucket.MORNING to listOf(5, 12, 15),
        GreetingBucket.AFTERNOON to listOf(6, 9, 16),
        GreetingBucket.EVENING to listOf(7, 13, 17),
        GreetingBucket.LATE to listOf(8, 11, 14),
        GreetingBucket.SUPER_LATE to listOf(10, 18, 19),
    )

    fun bucketForHour(hour: Int): GreetingBucket = when (hour) {
        in 5..11 -> GreetingBucket.MORNING
        in 12..16 -> GreetingBucket.AFTERNOON
        in 17..21 -> GreetingBucket.EVENING
        in 22..23 -> GreetingBucket.LATE
        else -> GreetingBucket.SUPER_LATE
    }

    fun currentBucket(): GreetingBucket =
        bucketForHour(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))

    fun indicesFor(bucket: GreetingBucket, poolSize: Int): List<Int> =
        (GENERAL + SPECIFIC.getValue(bucket)).filter { it in 0 until poolSize }

    fun shuffledBag(poolIndices: List<Int>, seed: Long): List<Int> =
        poolIndices.shuffled(Random(seed))
}

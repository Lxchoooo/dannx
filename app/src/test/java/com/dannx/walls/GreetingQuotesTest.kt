package com.dannx.walls

import com.dannx.walls.util.GreetingBucket
import com.dannx.walls.util.GreetingQuotes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GreetingQuotesTest {
    @Test
    fun `hour buckets follow the Morphe-style ranges`() {
        assertEquals(GreetingBucket.SUPER_LATE, GreetingQuotes.bucketForHour(0))
        assertEquals(GreetingBucket.SUPER_LATE, GreetingQuotes.bucketForHour(4))
        assertEquals(GreetingBucket.MORNING, GreetingQuotes.bucketForHour(5))
        assertEquals(GreetingBucket.MORNING, GreetingQuotes.bucketForHour(11))
        assertEquals(GreetingBucket.AFTERNOON, GreetingQuotes.bucketForHour(12))
        assertEquals(GreetingBucket.AFTERNOON, GreetingQuotes.bucketForHour(16))
        assertEquals(GreetingBucket.EVENING, GreetingQuotes.bucketForHour(17))
        assertEquals(GreetingBucket.EVENING, GreetingQuotes.bucketForHour(21))
        assertEquals(GreetingBucket.LATE, GreetingQuotes.bucketForHour(22))
        assertEquals(GreetingBucket.LATE, GreetingQuotes.bucketForHour(23))
    }

    @Test
    fun `every bucket has the general quotes plus its own`() {
        for (bucket in GreetingBucket.entries) {
            val indices = GreetingQuotes.indicesFor(bucket, poolSize = 20)
            assertTrue(bucket.name, indices.containsAll(listOf(0, 1, 2, 3, 4)))
            assertEquals(bucket.name, 8, indices.size)
        }
    }

    @Test
    fun `indices are filtered to the pool size`() {
        val indices = GreetingQuotes.indicesFor(GreetingBucket.SUPER_LATE, poolSize = 6)
        assertTrue(indices.all { it in 0 until 6 })
    }

    @Test
    fun `shuffled bag is deterministic and complete`() {
        val pool = GreetingQuotes.indicesFor(GreetingBucket.MORNING, poolSize = 20)
        val first = GreetingQuotes.shuffledBag(pool, seed = 42L)
        val again = GreetingQuotes.shuffledBag(pool, seed = 42L)
        assertEquals(first, again)
        assertEquals(pool.toSet(), first.toSet())
        assertEquals(pool.size, first.distinct().size)
    }
}

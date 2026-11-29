package com.dannx.walls.util

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SharedCachePruneTest {
    private lateinit var folder: File

    @Before
    fun setUp() {
        folder = Files.createTempDirectory("dannx-shared-cache").toFile()
    }

    @After
    fun tearDown() {
        folder.deleteRecursively()
    }

    @Test
    fun keepsTheNewestFilesUpToTheLimit() {
        val files = (0 until 10).map { index -> file("file-$index", modifiedAt = 1_000L + index) }

        val toDelete = sharedFilesToDelete(files, keep = 8, now = 100_000L, maxAgeMs = 60_000L)

        assertEquals(files.take(2).toSet(), toDelete)
    }

    @Test
    fun removesExpiredFilesEvenWhenTheyAreNewest() {
        val fresh = file("fresh", modifiedAt = 9_000L)
        val expired = file("expired", modifiedAt = 1_000L)

        val toDelete = sharedFilesToDelete(
            listOf(fresh, expired),
            keep = 8,
            now = 10_000L,
            maxAgeMs = 5_000L,
        )

        assertEquals(setOf(expired), toDelete)
        assertFalse(fresh in toDelete)
    }

    @Test
    fun aZeroLimitDeletesEverything() {
        val files = listOf(file("a", modifiedAt = 1L), file("b", modifiedAt = 2L))

        val toDelete = sharedFilesToDelete(files, keep = 0, now = 10L, maxAgeMs = 60_000L)

        assertEquals(files.toSet(), toDelete)
        assertTrue(toDelete.all { it.exists() })
    }

    private fun file(name: String, modifiedAt: Long): File =
        File(folder, name).apply {
            writeText(name)
            assertTrue(setLastModified(modifiedAt))
        }
}

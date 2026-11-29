package com.dannx.walls.data

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AppCacheTest {
    private lateinit var folder: File

    @Before
    fun setUp() {
        folder = Files.createTempDirectory("dannx-app-cache").toFile()
    }

    @After
    fun tearDown() {
        folder.deleteRecursively()
    }

    @Test
    fun folderCacheCountsEveryFileRecursively() = runTest {
        val cache = FolderCache(folder)
        File(folder, "a.bin").writeBytes(ByteArray(10))
        File(folder, "sub").mkdirs()
        File(folder, "sub/b.bin").writeBytes(ByteArray(25))

        assertEquals(35L, cache.sizeBytes())
    }

    @Test
    fun folderCacheIsZeroWhenTheFolderDoesNotExist() = runTest {
        val missing = File(folder, "missing")

        assertEquals(0L, FolderCache(missing).sizeBytes())
    }

    @Test
    fun folderCacheClearRemovesTheWholeFolder() = runTest {
        val cache = FolderCache(folder)
        File(folder, "a.bin").writeBytes(ByteArray(10))
        File(folder, "sub").mkdirs()
        File(folder, "sub/b.bin").writeBytes(ByteArray(25))

        cache.clear()

        assertFalse(folder.exists())
        assertEquals(0L, cache.sizeBytes())
    }

    @Test
    fun appCacheAddsAndClearsEveryCache() = runTest {
        val feed = FakeFeedCache(100L)
        val images = FakeSizeCache(200L)
        val editor = FakeSizeCache(30L)
        val shared = FakeSizeCache(40L)
        val cache = AppCache(feed, images, listOf(editor, shared))

        assertEquals(370L, cache.sizeBytes())

        cache.clear()

        assertTrue(feed.cleared && images.cleared && editor.cleared && shared.cleared)
        assertEquals(0L, cache.sizeBytes())
    }

    private class FakeFeedCache(private var bytes: Long) : FeedCacheStore {
        var cleared = false

        override suspend fun readWallpapers(): List<Wallpaper> = emptyList()

        override suspend fun writeWallpapers(items: List<Wallpaper>) = Unit

        override suspend fun readCollections(): List<WallpaperCollection> = emptyList()

        override suspend fun writeCollections(items: List<WallpaperCollection>) = Unit

        override suspend fun sizeBytes(): Long = bytes

        override suspend fun clear() {
            cleared = true
            bytes = 0L
        }
    }

    private class FakeSizeCache(private var bytes: Long) : ImageCacheStore {
        var cleared = false

        override suspend fun sizeBytes(): Long = bytes

        override suspend fun clear() {
            cleared = true
            bytes = 0L
        }
    }
}

package com.dannx.walls.widget

import com.dannx.walls.data.FeedCache
import com.dannx.walls.data.LOCAL_COLLECTION_OWNER
import com.dannx.walls.data.Prefs
import com.dannx.walls.data.WallpaperCollection
import com.dannx.walls.data.FakeSessionCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetCollectionsTest {

    private val context get() = RuntimeEnvironment.getApplication()

    @Test
    fun `loads local collections together with cached remote ones`() = runBlocking {
        val local = WallpaperCollection(
            id = "local-1",
            name = "Local",
            ownerId = LOCAL_COLLECTION_OWNER,
        )
        val remote = WallpaperCollection(id = "remote-1", name = "Remota", isPublic = true)
        Prefs(
            context,
            cipher = FakeSessionCipher(),
            migrationDispatcher = Dispatchers.Unconfined,
        ).saveLocalCollections(listOf(local))
        FeedCache(context).writeCollections(listOf(remote))

        val loaded = loadWidgetCollections(context)

        assertEquals(listOf("local-1", "remote-1"), loaded?.map { it.id })
    }

    @Test
    fun `a local collection wins over the same id in the cache`() = runBlocking {
        val local = WallpaperCollection(
            id = "local-dup",
            name = "Actual",
            ownerId = LOCAL_COLLECTION_OWNER,
        )
        val cached = WallpaperCollection(id = "local-dup", name = "Vieja")
        Prefs(
            context,
            cipher = FakeSessionCipher(),
            migrationDispatcher = Dispatchers.Unconfined,
        ).saveLocalCollections(listOf(local))
        FeedCache(context).writeCollections(listOf(cached))

        val loaded = loadWidgetCollections(context)

        assertEquals(1, loaded?.size)
        assertEquals("Actual", loaded?.single()?.name)
    }
}

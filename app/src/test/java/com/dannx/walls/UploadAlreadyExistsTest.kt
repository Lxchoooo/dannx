package com.dannx.walls

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import com.dannx.walls.data.InMemoryAppearanceStore
import com.dannx.walls.data.UploadOutcome
import com.dannx.walls.data.Wallpaper
import com.dannx.walls.util.StringResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UploadAlreadyExistsTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var repository: FakeRepository
    private lateinit var store: FakeStore
    private lateinit var cache: FakeCache
    private lateinit var actions: FakeActions
    private val strings = StringResolver { id, _ ->
        when (id) {
            R.string.msg_wallpaper_exists -> "Esa imagen ya está publicada."
            R.string.msg_wallpaper_published -> "Fondo publicado."
            else -> "string"
        }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repository = FakeRepository()
        store = FakeStore()
        cache = FakeCache()
        actions = FakeActions()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(): MainViewModel = MainViewModel(
        savedState = SavedStateHandle(),
        prefs = store,
        api = repository,
        cache = cache,
        actions = actions,
        appearance = InMemoryAppearanceStore(),
        strings = strings,
        ioDispatcher = dispatcher,
    )

    @Test
    fun `an already published image does not duplicate the wallpaper`() =
        runTest(dispatcher) {
            val existing = wallpaper("existing")
            repository.wallpapers = listOf(existing)
            repository.uploadOutcome = UploadOutcome(
                wallpaper = existing,
                warning = "El fondo ya estaba publicado.",
                alreadyExists = true,
            )
            val model = viewModel()
            advanceUntilIdle()

            model.uploadWallpaper(
                uri = Uri.parse("content://test/image"),
                title = "Otro título",
                category = "Otra",
                categoryId = null,
                tags = listOf("nuevo"),
                collectionId = null,
            )
            advanceUntilIdle()

            val state = model.state.value
            assertFalse(state.uploading)
            assertEquals("Esa imagen ya está publicada.", state.message)
            assertNull(state.messageAction)
            assertEquals(0, state.uploadSuccessCount)
            assertEquals(listOf("existing"), state.wallpapers.map { it.id })
            assertTrue(state.adminWallpapers.isEmpty())
        }

    @Test
    fun `a new image still appears in the feed and increments the upload count`() =
        runTest(dispatcher) {
            repository.wallpapers = listOf(wallpaper("old"))
            val created = wallpaper("new")
            repository.uploadOutcome = UploadOutcome(wallpaper = created)
            val model = viewModel()
            advanceUntilIdle()

            model.uploadWallpaper(
                uri = Uri.parse("content://test/image"),
                title = "Nuevo",
                category = "Abstracto",
                categoryId = null,
                tags = emptyList(),
                collectionId = null,
            )
            advanceUntilIdle()

            val state = model.state.value
            assertFalse(state.uploading)
            assertEquals(1, state.uploadSuccessCount)
            assertEquals("Fondo publicado.", state.message)
            assertEquals(listOf("new", "old"), state.wallpapers.map { it.id })
        }

    private fun wallpaper(id: String) = Wallpaper(
        id = id,
        title = "Fondo $id",
        category = "Abstracto",
        imageUrl = "https://example.com/$id.jpg",
    )
}

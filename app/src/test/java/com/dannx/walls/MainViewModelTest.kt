package com.dannx.walls

import androidx.lifecycle.SavedStateHandle
import com.dannx.walls.data.AdminSession
import com.dannx.walls.data.AppearanceStore
import com.dannx.walls.data.ColorCacheStore
import com.dannx.walls.data.DannXError
import com.dannx.walls.data.InMemoryAppearanceStore
import com.dannx.walls.data.LiveMotion
import com.dannx.walls.data.NoColorCacheStore
import com.dannx.walls.data.Wallpaper
import com.dannx.walls.data.WallpaperColor
import com.dannx.walls.data.WallpaperColorResolver
import com.dannx.walls.data.WallpaperCollection
import com.dannx.walls.data.isLocal
import com.dannx.walls.util.StringResolver
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var repository: FakeRepository
    private lateinit var store: FakeStore
    private lateinit var cache: FakeCache
    private lateinit var actions: FakeActions
    private val strings = StringResolver { id, _ ->
        when (id) {
            R.string.error_offline -> "Sin conexión. Revisa tu internet y prueba de nuevo."
            R.string.msg_name_reserved -> "Ese nombre está reservado. Elige otro."
            R.string.msg_wallpaper_updated -> "Fondo actualizado."
            R.string.msg_wallpapers_updated -> "Fondos actualizados."
            R.string.msg_category_delete_blocked ->
                "La categoría tiene fondos. Reasignalos antes de borrarla."
            R.string.msg_download_cancelled -> "Descarga cancelada."
            R.string.msg_trash_emptied -> "Papelera vaciada."
            R.string.msg_image_delete_failed ->
                "El fondo ya no se ve en la app, pero no se pudo borrar el archivo de imagen."
            R.string.msg_image_delete_failed_many ->
                "Los fondos ya no se ven en la app, pero hubo archivos de imagen que no se pudieron borrar."
            R.string.msg_wallpaper_exists -> "Esa imagen ya está publicada."
            else -> "string"
        }
    }

    private fun viewModel(
        online: Boolean = true,
        onlineCheck: (() -> Boolean)? = null,
        now: () -> Long = System::currentTimeMillis,
        appearance: AppearanceStore = InMemoryAppearanceStore(),
        colorResolver: WallpaperColorResolver? = null,
        today: () -> LocalDate = LocalDate::now,
        colorCacheStore: ColorCacheStore = NoColorCacheStore,
    ): MainViewModel = MainViewModel(
        savedState = SavedStateHandle(),
        prefs = store,
        api = repository,
        cache = cache,
        actions = actions,
        isOnline = onlineCheck ?: { online },
        appearance = appearance,
        strings = strings,
        now = now,
        today = today,
        colorResolver = colorResolver,
        colorCacheStore = colorCacheStore,
        ioDispatcher = dispatcher,
    )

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

    @Test
    fun `refresh loads the feed and fills the state`() = runTest(dispatcher) {
        repository.wallpapers = listOf(wallpaper("1"))
        val model = viewModel()

        model.refresh()
        advanceUntilIdle()

        val state = model.state.value
        assertTrue(state.feed is LoadState.Content)
        assertEquals(1, state.wallpapers.size)
    }

    @Test
    fun `la intensidad del fondo animado se guarda y llega al estado`() = runTest(dispatcher) {
        val appearance = InMemoryAppearanceStore()
        val model = viewModel(appearance = appearance)

        assertEquals(LiveMotion.NORMAL, model.state.value.liveMotion)

        model.setLiveMotion(LiveMotion.SUBTLE)
        assertEquals(LiveMotion.SUBTLE, model.state.value.liveMotion)
        assertEquals(LiveMotion.SUBTLE, appearance.liveMotion())
    }

    @Test
    fun `the app starts from the cache when there is no network`() = runTest(dispatcher) {
        cache.writeWallpapers(listOf(wallpaper("cached")))
        val model = viewModel(online = false)

        advanceUntilIdle()

        val state = model.state.value
        assertTrue(state.feed is LoadState.Content)
        assertTrue(state.offline)
        assertEquals(1, state.wallpapers.size)
    }

    @Test
    fun `a stale session does not hydrate private collections from the cache`() =
        runTest(dispatcher) {
            store.saveSession("admin@test", "token", null, "u1")
            cache.writeCollections(
                listOf(
                    WallpaperCollection(id = "private", name = "Privada", isPublic = false),
                    WallpaperCollection(id = "public", name = "Pública", isPublic = true),
                ),
            )
            // repository.session stays null: refreshSession rejects the token.
            val model = viewModel(online = false)

            advanceUntilIdle()

            val state = model.state.value
            assertEquals(listOf("public"), state.collectionItems.map { it.id })
            assertFalse(state.sessionValidated)
        }

    @Test
    fun `refresh cancels the previous call instead of stacking them`() = runTest(dispatcher) {
        repository.wallpapers = listOf(wallpaper("1"))
        val model = viewModel()

        model.refresh()
        model.refresh()
        advanceUntilIdle()

        assertEquals(1, model.state.value.wallpapers.size)
    }

    @Test
    fun `a transient failure keeps the cached feed and marks the app as offline`() =
        runTest(dispatcher) {
            repository.wallpapers = listOf(wallpaper("1"))
            val model = viewModel()
            model.refresh()
            advanceUntilIdle()

            repository.failWith = DannXError.Offline("sin red")
            repository.failTimes = 5
            model.refresh()
            advanceUntilIdle()

            val state = model.state.value
            assertTrue(state.feed is LoadState.Content)
            assertTrue(state.offline)
            assertEquals(1, state.wallpapers.size)
        }

    @Test
    fun `a failure without cache shows the error state with a message`() = runTest(dispatcher) {
        repository.failWith = DannXError.Offline("sin red")
        repository.failTimes = 5
        val model = viewModel()

        model.refresh()
        advanceUntilIdle()

        val feed = model.state.value.feed
        assertTrue(feed is LoadState.Error)
        assertEquals(ErrorKind.OFFLINE, (feed as LoadState.Error).kind)
        assertTrue(feed.message.contains("conexión"))
    }

    @Test
    fun `an empty feed is reported as empty and not as content`() = runTest(dispatcher) {
        repository.wallpapers = emptyList()
        val model = viewModel()

        model.refresh()
        advanceUntilIdle()

        assertTrue(model.state.value.feed is LoadState.Empty)
    }

    @Test
    fun `the first page has 30 items and load more appends the next page`() =
        runTest(dispatcher) {
            repository.wallpapers = (1..45).map { wallpaper("$it") }
            val model = viewModel()
            advanceUntilIdle()

            assertEquals(30, model.state.value.wallpapers.size)
            assertTrue(model.state.value.hasMore)

            model.loadMore()
            advanceUntilIdle()

            val state = model.state.value
            assertEquals(45, state.wallpapers.size)
            assertEquals(45, state.wallpapers.map { it.id }.distinct().size)
            assertFalse(state.hasMore)
            assertEquals(30, repository.pageFilters.last().offset)
        }

    @Test
    fun `load more still fetches pages while a color filter is active`() =
        runTest(dispatcher) {
            repository.wallpapers = (1..45).map { wallpaper("$it") }
            val model = viewModel()
            advanceUntilIdle()
            model.setColor(WallpaperColor.BLUE)

            model.loadMore()
            advanceUntilIdle()

            assertEquals(45, model.state.value.wallpapers.size)
            assertEquals(30, repository.pageFilters.last().offset)
        }

    @Test
    fun `load more advances the offset by the rows the server returned`() =
        runTest(dispatcher) {
            repository.wallpapers = (1..60).map { wallpaper("$it") }
            // El API entrega la fila y el cliente la descarta (sin storagePath,
            // archivada o en la papelera): la fila igual se consumió.
            repository.droppedIds = setOf("30")
            val model = viewModel()
            advanceUntilIdle()

            assertEquals(29, model.state.value.wallpapers.size)

            model.loadMore()
            advanceUntilIdle()

            val state = model.state.value
            assertEquals(30, repository.pageFilters.last().offset)
            assertEquals(
                (1..60).map { "$it" }.filterNot { it == "30" },
                state.wallpapers.map { it.id },
            )
            assertFalse(state.hasMore)
        }

    @Test
    fun `changing the tag selection starts the feed from the first page again`() =
        runTest(dispatcher) {
            repository.wallpapers =
                (1..45).map { wallpaper("$it").copy(tags = listOf("dia")) } +
                    (46..50).map { wallpaper("$it").copy(tags = listOf("noche")) }
            val model = viewModel()
            advanceUntilIdle()
            model.loadMore()
            advanceUntilIdle()
            assertEquals(50, model.state.value.wallpapers.size)

            model.toggleTag("noche")
            advanceUntilIdle()

            assertEquals(0, repository.pageFilters.last().offset)
            assertEquals(listOf("noche"), repository.pageFilters.last().tags)
            assertEquals(
                (46..50).map { "$it" },
                model.state.value.wallpapers.map { it.id },
            )
        }

    @Test
    fun `load more keeps the current feed when the request fails`() = runTest(dispatcher) {
        repository.wallpapers = (1..45).map { wallpaper("$it") }
        val model = viewModel()
        advanceUntilIdle()

        repository.failWith = DannXError.Offline("sin red")
        repository.failTimes = 5
        model.loadMore()
        advanceUntilIdle()

        val state = model.state.value
        assertEquals(30, state.wallpapers.size)
        assertTrue(state.loadMoreError.orEmpty().contains("conexión"))
        assertFalse(state.loadingMore)
    }

    @Test
    fun `a failed refresh keeps pagination at the loaded page`() = runTest(dispatcher) {
        repository.wallpapers = (1..75).map { wallpaper("$it") }
        val model = viewModel()
        advanceUntilIdle()
        model.loadMore()
        advanceUntilIdle()
        assertEquals(60, model.state.value.wallpapers.size)
        assertTrue(model.state.value.hasMore)

        repository.failWith = DannXError.Offline("sin red")
        repository.failTimes = 10
        model.refresh()
        advanceUntilIdle()

        val state = model.state.value
        assertEquals(60, state.wallpapers.size)
        assertTrue(state.hasMore)

        repository.failWith = null
        model.loadMore()
        advanceUntilIdle()

        assertEquals(60, repository.pageFilters.last().offset)
        assertEquals(75, model.state.value.wallpapers.size)
    }

    @Test
    fun `signing out clears an in flight load more`() = runTest(dispatcher) {
        repository.wallpapers = (1..45).map { wallpaper("$it") }
        val model = viewModel()
        advanceUntilIdle()
        repository.pageGate = kotlinx.coroutines.CompletableDeferred()
        model.loadMore()
        runCurrent()
        assertTrue(model.state.value.loadingMore)

        model.signOut()
        advanceUntilIdle()

        val state = model.state.value
        assertFalse(state.loadingMore)
        assertNull(state.loadMoreError)
        assertNull(state.session)
    }

    @Test
    fun `changing a category resets the page and sends the filter to the api`() =
        runTest(dispatcher) {
            repository.wallpapers = listOf(
                wallpaper("1").copy(category = "Ciudad"),
                wallpaper("2").copy(category = "Abstracto"),
            )
            val model = viewModel()
            advanceUntilIdle()

            model.setCategory("Ciudad")
            advanceUntilIdle()

            val last = repository.pageFilters.last()
            assertEquals(0, last.offset)
            assertEquals("Ciudad", last.category)
            assertEquals(listOf("1"), model.state.value.wallpapers.map { it.id })
        }

    @Test
    fun `the cache merges fresh pages and keeps old downloads`() = runTest(dispatcher) {
        cache.writeWallpapers(listOf(wallpaper("old")))
        repository.wallpapers = (1..40).map { wallpaper("$it") }
        val model = viewModel()
        advanceUntilIdle()

        model.loadMore()
        advanceUntilIdle()

        val cachedIds = cache.readWallpapers().map { it.id }
        assertEquals(41, cachedIds.size)
        assertTrue(cachedIds.contains("old"))
        assertTrue(cachedIds.contains("40"))
    }

    @Test
    fun `refreshIfOnline does nothing when there is no network`() = runTest(dispatcher) {
        repository.wallpapers = listOf(wallpaper("1"))
        val model = viewModel(online = false)

        model.refreshIfOnline()
        advanceUntilIdle()

        assertEquals(0, repository.loadCalls)
    }

    @Test
    fun `refreshIfOnline waits five minutes before asking again`() = runTest(dispatcher) {
        repository.wallpapers = listOf(wallpaper("1"))
        var clock = 1_000_000L
        val model = viewModel(now = { clock })
        advanceUntilIdle()
        val before = repository.loadCalls

        clock += 60_000L
        model.refreshIfOnline()
        advanceUntilIdle()
        assertEquals(before, repository.loadCalls)

        clock += 5 * 60 * 1000L
        model.refreshIfOnline()
        advanceUntilIdle()
        assertEquals(before + 1, repository.loadCalls)
    }

    @Test
    fun `refreshIfOnline keeps the pages already loaded`() = runTest(dispatcher) {
        repository.wallpapers = (1..40).map { wallpaper("$it") }
        var clock = 1_000_000L
        val model = viewModel(now = { clock })
        advanceUntilIdle()
        model.loadMore()
        advanceUntilIdle()
        assertEquals(40, model.state.value.wallpapers.size)

        clock += 6 * 60 * 1000L
        model.refreshIfOnline()
        advanceUntilIdle()

        assertEquals(40, model.state.value.wallpapers.size)
    }

    @Test
    fun `download saves the file and remembers it`() = runTest(dispatcher) {
        val model = viewModel()

        model.download(wallpaper("1"))
        advanceUntilIdle()

        assertTrue(store.downloadedIds().contains("1"))
    }

    @Test
    fun `downloaded wallpapers resolve by id with the most recent first`() = runTest(dispatcher) {
        store.rememberDownload("old", "uri-old")
        store.rememberDownload("new", "uri-new")
        val model = viewModel()
        advanceUntilIdle()

        repository.wallpapers = listOf(wallpaper("old"), wallpaper("new"))
        model.loadMissingDownloads()
        advanceUntilIdle()

        assertEquals(
            listOf("new", "old"),
            model.state.value.downloadedWallpapers.map { it.id },
        )
    }

    @Test
    fun `offline downloads only resolve from memory`() = runTest(dispatcher) {
        store.rememberDownload("a", "uri-a")
        store.rememberDownload("b", "uri-b")
        cache.writeWallpapers(listOf(wallpaper("a")))
        val model = viewModel(online = false)
        advanceUntilIdle()

        model.loadMissingDownloads()
        advanceUntilIdle()

        assertEquals(
            listOf("a"),
            model.state.value.downloadedWallpapers.map { it.id },
        )
    }

    @Test
    fun `a new download goes first in the downloaded row`() = runTest(dispatcher) {
        store.rememberDownload("old", "uri-old")
        val model = viewModel()
        advanceUntilIdle()

        model.download(wallpaper("new"))
        advanceUntilIdle()

        assertEquals("new", model.state.value.downloadedExtras.first().id)
        assertEquals("new", model.state.value.downloadedWallpapers.first().id)
    }

    @Test
    fun `downloading twice asks the user before saving another copy`() = runTest(dispatcher) {
        val model = viewModel()
        model.download(wallpaper("1"))
        advanceUntilIdle()

        model.download(wallpaper("1"))
        advanceUntilIdle()

        assertTrue(model.state.value.downloadPrompt != null)
    }

    @Test
    fun `applying the wallpaper uses the chosen target`() = runTest(dispatcher) {
        val model = viewModel()

        model.setWallpaper(wallpaper("1"), com.dannx.walls.util.WallpaperTarget.LOCK)
        advanceUntilIdle()

        assertEquals(com.dannx.walls.util.WallpaperTarget.LOCK, actions.appliedTarget)
    }

    @Test
    fun `applying the home wallpaper saves its color for the active theme`() = runTest(dispatcher) {
        val appearance = InMemoryAppearanceStore()
        val model = viewModel(appearance = appearance)
        val colored = wallpaper("1").copy(placeholderColor = "#3366CC")

        model.setWallpaper(colored, com.dannx.walls.util.WallpaperTarget.SYSTEM)
        advanceUntilIdle()

        assertEquals("#3366CC", appearance.activeWallpaperColor())
        assertEquals("#3366CC", model.state.value.activeWallpaperColor)
    }

    @Test
    fun `applying an edited wallpaper saves the color of the final bitmap`() = runTest(dispatcher) {
        val appearance = InMemoryAppearanceStore()
        val model = viewModel(appearance = appearance)
        val original = wallpaper("1").copy(placeholderColor = "#3366CC")

        model.onWallpaperApplied(
            original,
            com.dannx.walls.util.WallpaperTarget.SYSTEM,
            "#8f5a32",
        )
        advanceUntilIdle()

        assertEquals("#8f5a32", appearance.activeWallpaperColor())
        assertEquals("#8f5a32", model.state.value.activeWallpaperColor)
    }

    @Test
    fun `applying only the lock screen does not change the active theme`() = runTest(dispatcher) {
        val appearance = InMemoryAppearanceStore()
        val model = viewModel(appearance = appearance)
        val colored = wallpaper("1").copy(placeholderColor = "#3366CC")

        model.setWallpaper(colored, com.dannx.walls.util.WallpaperTarget.LOCK)
        advanceUntilIdle()

        assertEquals("", appearance.activeWallpaperColor())
        assertEquals("", model.state.value.activeWallpaperColor)
    }

    @Test
    fun `a finished download clears progress and offers to open the file`() = runTest(dispatcher) {
        val model = viewModel()

        model.download(wallpaper("1"))
        advanceUntilIdle()

        assertEquals(ActionState(), model.actionState.value)
        val action = model.state.value.messageAction
        assertTrue(action is MessageAction.OpenFile)
    }

    @Test
    fun `a failed download clears progress and offers to retry`() = runTest(dispatcher) {
        actions.failWith = java.io.IOException("sin red")
        val model = viewModel()

        model.download(wallpaper("1"))
        advanceUntilIdle()

        assertEquals(ActionState(), model.actionState.value)
        val action = model.state.value.messageAction
        assertTrue(action is MessageAction.RetryDownload)
        assertEquals("1", (action as MessageAction.RetryDownload).wallpaperId)
    }

    @Test
    fun `cancelling a download clears progress and does not remember the file`() =
        runTest(dispatcher) {
            actions.beforeDownload = kotlinx.coroutines.CompletableDeferred()
            val model = viewModel()

            model.download(wallpaper("1"))
            runCurrent()
            assertEquals(UiAction.DOWNLOAD, model.actionState.value.active)

            model.cancelAction()
            advanceUntilIdle()

            assertEquals(ActionState(), model.actionState.value)
            assertFalse(store.downloadedIds().contains("1"))
            assertEquals("Descarga cancelada.", model.state.value.message)
        }

    @Test
    fun `a new download starts from zero after a previous one`() = runTest(dispatcher) {
        repository.wallpapers = listOf(wallpaper("1"))
        val model = viewModel()
        advanceUntilIdle()
        model.download(wallpaper("1"))
        advanceUntilIdle()

        actions.beforeDownload = kotlinx.coroutines.CompletableDeferred()
        model.downloadAgain("1")

        assertEquals(ActionState(active = UiAction.DOWNLOAD, progress = 0), model.actionState.value)

        model.cancelAction()
        advanceUntilIdle()
    }

    @Test
    fun `a new action is not cleared by the cancellation of the previous one`() =
        runTest(dispatcher) {
            actions.beforeDownload = kotlinx.coroutines.CompletableDeferred()
            actions.beforeApply = kotlinx.coroutines.CompletableDeferred()
            val model = viewModel()

            model.download(wallpaper("1"))
            runCurrent()
            model.cancelAction()
            model.setWallpaper(wallpaper("1"), com.dannx.walls.util.WallpaperTarget.LOCK)
            runCurrent()

            assertEquals(UiAction.APPLY, model.actionState.value.active)

            actions.beforeApply?.complete(Unit)
            advanceUntilIdle()

            assertEquals(ActionState(), model.actionState.value)
            assertEquals(com.dannx.walls.util.WallpaperTarget.LOCK, actions.appliedTarget)
        }

    @Test
    fun `a failed apply or share also clears the busy state`() = runTest(dispatcher) {
        actions.failWith = java.io.IOException("sin red")
        val model = viewModel()

        model.setWallpaper(wallpaper("1"), com.dannx.walls.util.WallpaperTarget.SYSTEM)
        advanceUntilIdle()
        assertEquals(ActionState(), model.actionState.value)

        model.share(wallpaper("1"))
        advanceUntilIdle()
        assertEquals(ActionState(), model.actionState.value)
    }

    @Test
    fun `filters are kept in the saved state so they survive process death`() = runTest(dispatcher) {
        val saved = SavedStateHandle()
        val model = MainViewModel(
            savedState = saved,
            prefs = store,
            api = repository,
            cache = cache,
            actions = actions,
            ioDispatcher = dispatcher,
        )

        model.setQuery("noche")
        model.setCategory("Ciudad")
        model.toggleTag("luces")

        assertEquals("noche", saved.get<String>("query"))
        assertEquals("Ciudad", saved.get<String>("category"))
        assertEquals("luces", saved.get<String>("tag"))
        assertEquals(listOf("luces"), saved.get<List<String>>("tags"))
    }

    @Test
    fun `recent searches keep the latest query first and ignore case duplicates`() =
        runTest(dispatcher) {
            val model = viewModel()

            model.setQuery("  minimal  ")
            model.rememberCurrentSearch()
            model.setQuery("dark")
            model.rememberCurrentSearch()
            model.setQuery("MINIMAL")
            model.rememberCurrentSearch()

            assertEquals(
                listOf("MINIMAL", "dark"),
                model.state.value.recentSearches,
            )

            model.clearRecentSearches()
            assertTrue(model.state.value.recentSearches.isEmpty())
        }

    @Test
    fun `a failed refresh keeps the current feed when the cache is empty`() =
        runTest(dispatcher) {
            repository.wallpapers = listOf(wallpaper("1"))
            val model = viewModel()
            advanceUntilIdle()

            cache.writeWallpapers(emptyList())
            repository.failWith = DannXError.Offline("sin red")
            repository.failTimes = 5
            model.refresh()
            advanceUntilIdle()

            val state = model.state.value
            assertTrue(state.feed is LoadState.Content)
            assertEquals("1", state.wallpapers.single().id)
            assertTrue(state.offline)
        }

    @Test
    fun `an expired session hides private collections but keeps the feed`() = runTest(dispatcher) {
        store.saveSession("admin@test", "token", null, "u1")
            repository.session = AdminSession("admin@test", "token", "u1")
            repository.wallpapers = listOf(wallpaper("1"))
            repository.collections = listOf(
                WallpaperCollection(id = "private", name = "Privada", isPublic = false),
                WallpaperCollection(id = "public", name = "Pública", isPublic = true),
            )
            val model = viewModel()
            advanceUntilIdle()

            assertEquals(2, model.state.value.collectionItems.size)

            repository.failWith = DannXError.SessionExpired
            repository.failTimes = 5
            model.refresh()
            advanceUntilIdle()

            val state = model.state.value
            assertEquals(null, state.session)
            assertTrue(state.collectionItems.none { !it.isPublic })
            assertTrue(state.feed is LoadState.Content)
            assertEquals("1", state.wallpapers.single().id)
        }

    @Test
    fun `sign out removes private collections from the state and the cache`() =
        runTest(dispatcher) {
            store.saveSession("admin@test", "token", null, "u1")
            repository.session = AdminSession("admin@test", "token", "u1")
            repository.collections = listOf(
                WallpaperCollection(id = "private", name = "Privada", isPublic = false),
                WallpaperCollection(id = "public", name = "Pública", isPublic = true),
            )
            val model = viewModel()
            advanceUntilIdle()
            assertEquals(2, model.state.value.collectionItems.size)

            repository.collections = listOf(
                WallpaperCollection(id = "public", name = "Pública", isPublic = true),
            )
            model.signOut()
            advanceUntilIdle()

            val state = model.state.value
            assertEquals(null, state.session)
            assertEquals(listOf("public"), state.collectionItems.map { it.id })
            assertEquals(listOf("public"), cache.readCollections().map { it.id })
        }

    @Test
    fun `collection walls are replaced in one bulk operation`() = runTest(dispatcher) {
        store.saveSession("admin@test", "token", null, "u1")
        repository.session = AdminSession("admin@test", "token", "u1")
        repository.collections = listOf(
            WallpaperCollection(
                id = "c1",
                name = "Colección",
                ownerId = "u1",
                wallpaperIds = listOf("1", "2"),
            ),
        )
        val model = viewModel()
        advanceUntilIdle()

        model.setCollectionWallpapers("c1", listOf("2", "3"))
        advanceUntilIdle()

        assertEquals("c1" to listOf("2", "3"), repository.lastCollectionWallpapers)
        assertEquals(
            listOf("2", "3"),
            model.state.value.collectionItems.first { it.id == "c1" }.wallpaperIds,
        )
    }

    @Test
    fun `signing out drops an in-flight collection create`() = runTest(dispatcher) {
        store.saveSession("admin@test", "token", null, "u1")
        repository.session = AdminSession("admin@test", "token", "u1")
        val model = viewModel()
        advanceUntilIdle()
        repository.collectionGate = kotlinx.coroutines.CompletableDeferred()

        model.createCollection("Nueva", "", isPublic = false)
        runCurrent()
        assertTrue(model.state.value.collectionBusy)

        model.signOut()
        advanceUntilIdle()

        val state = model.state.value
        assertNull(state.session)
        assertFalse(state.collectionBusy)
        assertTrue(state.collectionItems.none { it.id == "c1" })
    }

    @Test
    fun `a stale collection mutation does not overwrite a newer one`() = runTest(dispatcher) {
        store.saveSession("admin@test", "token", null, "u1")
        repository.session = AdminSession("admin@test", "token", "u1")
        repository.collections = listOf(
            WallpaperCollection(id = "c1", name = "Vieja", ownerId = "u1"),
        )
        val model = viewModel()
        advanceUntilIdle()
        repository.collectionGate = kotlinx.coroutines.CompletableDeferred()

        model.updateCollection("c1", "Primera", "", isPublic = false)
        runCurrent()
        repository.collectionGate = null
        model.updateCollection("c1", "Segunda", "", isPublic = false)
        advanceUntilIdle()

        val state = model.state.value
        assertEquals("Segunda", state.collectionItems.first { it.id == "c1" }.name)
        assertFalse(state.collectionBusy)
    }

    @Test
    fun `without a session a collection is created only on the device`() = runTest(dispatcher) {
        val model = viewModel()
        advanceUntilIdle()

        model.createCollection("Local", "Solo acá", isPublic = true)
        advanceUntilIdle()

        val collection = model.state.value.collectionItems.single()
        assertTrue(collection.isLocal)
        assertFalse(collection.isPublic)
        assertEquals(listOf(collection.id), store.localCollections().map { it.id })
    }

    @Test
    fun `refresh merges local collections before the server ones`() = runTest(dispatcher) {
        val local = WallpaperCollection(
            id = "local-1",
            name = "Local",
            ownerId = "local",
            wallpaperIds = listOf("1"),
        )
        store.saveLocalCollections(listOf(local))
        repository.wallpapers = listOf(wallpaper("1"))
        repository.collections = listOf(
            WallpaperCollection(id = "remote-1", name = "Remota", isPublic = true),
        )
        val model = viewModel()
        advanceUntilIdle()

        assertEquals(
            listOf("local-1", "remote-1"),
            model.state.value.collectionItems.map { it.id },
        )
    }

    @Test
    fun `a missing wallpaper is removed from a local collection without an error`() =
        runTest(dispatcher) {
            val local = WallpaperCollection(
                id = "local-1",
                name = "Local",
                ownerId = "local",
                wallpaperIds = listOf("keep", "gone"),
            )
            store.saveLocalCollections(listOf(local))
            repository.wallpapers = listOf(wallpaper("keep"))
            val model = viewModel()
            advanceUntilIdle()

            val collection = model.state.value.collectionItems.single()
            assertEquals(listOf("keep"), collection.wallpaperIds)
            assertNull(model.state.value.message)
            assertEquals(listOf("keep"), store.localCollections().single().wallpaperIds)
        }

    @Test
    fun `cache size is refreshed and cleared`() = runTest(dispatcher) {
        val appCache = FakeAppCache(bytes = 5L * 1024 * 1024)
        val model = MainViewModel(
            savedState = SavedStateHandle(),
            prefs = store,
            api = repository,
            cache = cache,
            appCache = appCache,
            actions = actions,
            ioDispatcher = dispatcher,
        )

        model.refreshCacheSize()
        advanceUntilIdle()
        assertEquals(5L * 1024 * 1024, model.state.value.cacheSizeBytes)

        model.clearCache()
        assertEquals(0L, model.state.value.cacheSizeBytes)
        advanceUntilIdle()

        assertEquals(0L, model.state.value.cacheSizeBytes)
        assertTrue(appCache.cleared)
    }

    @Test
    fun `detail loads a wallpaper by id when it is not in the feed`() = runTest(dispatcher) {
        repository.wallpapers = listOf(wallpaper("remote"))
        val model = viewModel(online = false)
        advanceUntilIdle()

        model.loadWallpaperDetail("remote")
        advanceUntilIdle()

        val detail = model.state.value.detailWallpaper as LoadState.Content<Wallpaper>
        assertEquals("remote", detail.data.id)
    }

    @Test
    fun `detail uses the cache before asking the repository`() = runTest(dispatcher) {
        val model = viewModel(online = false)
        advanceUntilIdle()
        cache.writeWallpapers(listOf(wallpaper("cached")))
        repository.failWith = DannXError.Offline("sin red")
        repository.failTimes = 5

        model.loadWallpaperDetail("cached")
        advanceUntilIdle()

        val detail = model.state.value.detailWallpaper as LoadState.Content<Wallpaper>
        assertEquals("cached", detail.data.id)
    }

    @Test
    fun `detail keeps an error with retry when the wallpaper cannot be loaded`() =
        runTest(dispatcher) {
            repository.failWith = DannXError.Offline("sin red")
            repository.failTimes = 5
            val model = viewModel(online = false)
            advanceUntilIdle()

            model.loadWallpaperDetail("missing")
            advanceUntilIdle()

            val detail = model.state.value.detailWallpaper
            assertTrue(detail is LoadState.Error)
            assertEquals(ErrorKind.OFFLINE, (detail as LoadState.Error).kind)
        }

    @Test
    fun `related wallpapers prefer shared tags and leave out the current one`() =
        runTest(dispatcher) {
            val current = wallpaper("current").copy(tags = listOf("noche", "ciudad"))
            val tagMatch = wallpaper("tag").copy(category = "Otros", tags = listOf("NOCHE"))
            val categoryMatch = wallpaper("category")
            val unrelated = wallpaper("unrelated")
                .copy(category = "Animales", tags = listOf("perro"))
            cache.writeWallpapers(listOf(current, tagMatch, categoryMatch, unrelated))
            val model = viewModel(online = false)
            advanceUntilIdle()

            model.loadWallpaperDetail(current.id)
            advanceUntilIdle()
            model.loadRelatedWallpapers(current)
            advanceUntilIdle()

            val related = model.state.value.detailRelated
            assertEquals(listOf("tag", "category"), related.map { it.id })
        }

    @Test
    fun `related puts visual matches first even without shared tags`() = runTest(dispatcher) {
        val current = wallpaper("current").copy(tags = listOf("noche"))
        val visual = wallpaper("visual").copy(category = "Otros", tags = listOf("perro"))
        val textual = wallpaper("textual").copy(tags = listOf("noche"))
        repository.wallpapers = listOf(current, textual)
        repository.similarWallpapers = listOf(visual)
        val model = viewModel()

        model.loadWallpaperDetail(current.id)
        advanceUntilIdle()
        model.loadRelatedWallpapers(current)
        advanceUntilIdle()

        assertEquals(listOf("visual", "textual"), model.state.value.detailRelated.map { it.id })
        assertEquals(setOf("visual"), model.state.value.detailRelatedSimilarIds)
    }

    @Test
    fun `related wallpapers cap at five and stay empty when nothing matches`() =
        runTest(dispatcher) {
            val current = wallpaper("current")
            val related = (1..8).map { wallpaper("r$it") }
            cache.writeWallpapers(listOf(current) + related)
            val model = viewModel(online = false)
            advanceUntilIdle()

            model.loadWallpaperDetail(current.id)
            advanceUntilIdle()
            model.loadRelatedWallpapers(current)
            advanceUntilIdle()

            assertEquals(5, model.state.value.detailRelated.size)
            assertTrue(model.state.value.detailRelated.none { it.id == current.id })

            val alone = wallpaper("alone").copy(category = "Sola")
            cache.writeWallpapers(listOf(alone))
            model.loadWallpaperDetail(alone.id, force = true)
            advanceUntilIdle()
            model.loadRelatedWallpapers(alone)
            advanceUntilIdle()

            assertTrue(model.state.value.detailRelated.isEmpty())
        }

    @Test
    fun `collection detail resolves the collection and its wallpapers by id`() =
        runTest(dispatcher) {
            repository.wallpapers = listOf(wallpaper("1"), wallpaper("2"))
            repository.collections = listOf(
                WallpaperCollection(
                    id = "c1",
                    name = "Colección",
                    ownerId = "u1",
                    wallpaperIds = listOf("1", "2"),
                ),
            )
            val model = viewModel(online = false)
            advanceUntilIdle()

            model.loadCollectionDetail("c1")
            advanceUntilIdle()

            val detail = model.state.value.detailCollection as LoadState.Content<CollectionDetailData>
            assertEquals("c1", detail.data.collection.id)
            assertEquals(listOf("1", "2"), detail.data.wallpapers.map { it.id })
        }

    @Test
    fun `collection detail shows an error instead of closing when it is missing`() =
        runTest(dispatcher) {
            val model = viewModel(online = false)
            advanceUntilIdle()

            model.loadCollectionDetail("missing")
            advanceUntilIdle()

            assertTrue(model.state.value.detailCollection is LoadState.Error)
        }

    @Test
    fun `favorites ignore wallpapers that no longer exist without errors`() =
        runTest(dispatcher) {
            store.toggleFavorite("gone")
            store.toggleFavorite("ok")
            repository.wallpapers = listOf(wallpaper("ok"))
            val model = viewModel()
            advanceUntilIdle()

            assertEquals(emptyList<Wallpaper>(), model.state.value.favoriteWallpapers.filter { it.id == "gone" })
            assertEquals(listOf("ok"), model.state.value.favoriteWallpapers.map { it.id })
            assertNull(model.state.value.message)
        }

    @Test
    fun `the daily card keeps the phone choice for the whole day`() = runTest(dispatcher) {
        store.saveSession("admin@test", "token", null, "u1")
        repository.session = AdminSession("admin@test", "token", "u1")
        repository.wallpapers = listOf(
            wallpaper("1"),
            wallpaper("2"),
            wallpaper("3"),
        )
        val model = viewModel()
        advanceUntilIdle()

        val expectedIndex = (LocalDate.now().toEpochDay() % 3).toInt()
        val expected = repository.wallpapers[expectedIndex]
        assertEquals(expected.id, model.state.value.dailyWallpaper?.id)
        assertEquals(
            expected.id,
            store.dailyWallpaper(LocalDate.now().toString())?.id,
        )

        // Aunque el vivo cambie después, la elección del día no se descarta.
        repository.wallpapers = listOf(wallpaper("9"))
        model.refresh()
        advanceUntilIdle()

        assertEquals(expected.id, model.state.value.dailyWallpaper?.id)
    }

    @Test
    fun `the daily card reloads when the date changes in a long lived process`() = runTest(dispatcher) {
        store.saveSession("admin@test", "token", null, "u1")
        repository.session = AdminSession("admin@test", "token", "u1")
        repository.wallpapers = listOf(wallpaper("1"), wallpaper("2"))
        var today = LocalDate.of(2026, 12, 21)
        val model = viewModel(today = { today })
        advanceUntilIdle()

        val first = model.state.value.dailyWallpaper
        assertTrue(first != null)

        today = today.plusDays(1)
        model.refreshIfOnline()
        advanceUntilIdle()

        val next = model.state.value.dailyWallpaper
        assertTrue(next != null)
        assertTrue(next?.id != first?.id)
        assertEquals(next?.id, store.dailyWallpaper(today.toString())?.id)
    }

    @Test
    fun `when the daily count fails the card stays hidden in silence`() = runTest(dispatcher) {
        store.saveSession("admin@test", "token", null, "u1")
        repository.session = AdminSession("admin@test", "token", "u1")
        repository.wallpapers = listOf(wallpaper("1"), wallpaper("2"))
        repository.dailyCountFails = true
        val model = viewModel()
        advanceUntilIdle()

        assertNull(model.state.value.dailyWallpaper)
    }

    @Test
    fun `a date change during an active daily load queues the new day`() = runTest(dispatcher) {
        store.saveSession("admin@test", "token", null, "u1")
        repository.session = AdminSession("admin@test", "token", "u1")
        repository.wallpapers = listOf(wallpaper("1"), wallpaper("2"))
        val firstGate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val secondGate = kotlinx.coroutines.CompletableDeferred<Unit>()
        repository.dailyGates.addAll(listOf(firstGate, secondGate))
        var today = LocalDate.of(2026, 12, 21)
        val firstDay = today
        val model = viewModel(today = { today })
        advanceUntilIdle()

        assertEquals(listOf(firstDay.toEpochDay()), repository.dailyCalls)
        assertNull(model.state.value.dailyWallpaper)

        today = firstDay.plusDays(1)
        val secondDay = today
        model.loadDailyWallpaper()
        advanceUntilIdle()
        assertEquals(1, repository.dailyCalls.size)

        firstGate.complete(Unit)
        advanceUntilIdle()
        assertEquals(
            listOf(firstDay.toEpochDay(), secondDay.toEpochDay()),
            repository.dailyCalls,
        )
        // Mientras el día nuevo sigue cargando, no se muestra el anterior.
        assertNull(model.state.value.dailyWallpaper)

        secondGate.complete(Unit)
        advanceUntilIdle()
        val expected = repository.wallpapers[(secondDay.toEpochDay() % 2).toInt()]
        assertEquals(expected.id, model.state.value.dailyWallpaper?.id)
        assertEquals(expected.id, store.dailyWallpaper(secondDay.toString())?.id)
    }

    @Test
    fun `the daily card is not asked again after being resolved`() = runTest(dispatcher) {
        store.saveSession("admin@test", "token", null, "u1")
        repository.session = AdminSession("admin@test", "token", "u1")
        repository.wallpapers = listOf(wallpaper("1"), wallpaper("2"))
        val model = viewModel()
        advanceUntilIdle()

        val daily = model.state.value.dailyWallpaper
        assertTrue(daily != null)

        repository.dailyCountFails = true
        model.refresh()
        advanceUntilIdle()

        assertEquals(daily?.id, model.state.value.dailyWallpaper?.id)
    }

    @Test
    fun `removeFavorites drops several ids at once`() = runTest(dispatcher) {
        val model = viewModel()
        model.toggleFavorite("1")
        model.toggleFavorite("2")
        model.toggleFavorite("3")
        assertEquals(setOf("1", "2", "3"), model.state.value.favorites)

        model.removeFavorites(setOf("1", "3"))

        assertEquals(setOf("2"), model.state.value.favorites)
        assertTrue(model.state.value.message != null)
    }

    @Test
    fun `downloadMany saves the available wallpapers and counts the failures`() =
        runTest(dispatcher) {
            val first = wallpaper("1")
            val second = wallpaper("2")
            actions.failForIds = setOf("2")
            val model = viewModel()

            model.downloadMany(listOf(first, second))
            advanceUntilIdle()

            assertEquals(listOf("1"), actions.savedIds)
            assertEquals(setOf("1"), model.state.value.downloadedIds)
            assertTrue(model.state.value.message != null)
            assertNull(model.actionState.value.active)
        }

    @Test
    fun `downloadMany publishes each saved wallpaper before the batch ends`() =
        runTest(dispatcher) {
            val first = wallpaper("1")
            val second = wallpaper("2")
            actions.downloadGatesById["2"] = kotlinx.coroutines.CompletableDeferred()
            val model = viewModel()

            model.downloadMany(listOf(first, second))
            runCurrent()

            assertEquals(setOf("1"), model.state.value.downloadedIds)
            assertEquals(listOf("1"), model.state.value.downloadedExtras.map { it.id })
            assertEquals(setOf("1"), store.downloadedIds())

            model.cancelAction()
            advanceUntilIdle()

            assertEquals(setOf("1"), store.downloadedIds())
            assertEquals(setOf("1"), model.state.value.downloadedIds)
            assertNull(model.actionState.value.active)
        }

    @Test
    fun `shareMany prepares and shares every wallpaper`() = runTest(dispatcher) {
        val model = viewModel()

        model.shareMany(listOf(wallpaper("1"), wallpaper("2")))
        advanceUntilIdle()

        assertTrue(actions.shared)
        assertEquals(2, actions.sharedImageCount)
    }

    @Test
    fun `shareMany reports a preparation failure`() = runTest(dispatcher) {
        actions.failWith = IllegalStateException("sin archivo")
        val model = viewModel()

        model.shareMany(listOf(wallpaper("1")))
        advanceUntilIdle()

        assertFalse(actions.shared)
        assertTrue(model.state.value.message != null)
    }

    @Test
    fun `toggling tags keeps several and sends them together`() = runTest(dispatcher) {
        repository.wallpapers = listOf(wallpaper("1"))
        val model = viewModel()
        advanceUntilIdle()

        model.toggleTag("noche")
        advanceUntilIdle()
        model.toggleTag("ciudad")
        advanceUntilIdle()

        assertEquals(setOf("noche", "ciudad"), model.state.value.tags)
        assertEquals(listOf("noche", "ciudad"), repository.pageFilters.last().tags)

        model.toggleTag("noche")
        advanceUntilIdle()
        assertEquals(setOf("ciudad"), model.state.value.tags)

        model.toggleTag(null)
        advanceUntilIdle()
        assertEquals(emptySet<String>(), model.state.value.tags)
    }

    @Test
    fun `the saved session is published while the server validation is pending`() =
        runTest(dispatcher) {
            val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
            repository.refreshGate = gate
            repository.session = AdminSession("admin@test", "token", "u1")
            store.saveSession("admin@test", "token", null, "u1")

            val model = viewModel()

            assertNull(model.state.value.session)
            assertTrue(model.state.value.sessionRestoring)

            runCurrent()
            assertEquals("admin@test", model.state.value.session?.email)
            assertTrue(model.state.value.sessionRestoring)

            gate.complete(Unit)
            advanceUntilIdle()

            val state = model.state.value
            assertFalse(state.sessionRestoring)
            assertTrue(state.sessionValidated)
            assertEquals("admin@test", state.session?.email)
        }

    @Test
    fun `similar color filter includes neighbours without resolving new colors`() =
        runTest(dispatcher) {
            val colors = mapOf(
                "red" to WallpaperColor.RED,
                "orange" to WallpaperColor.ORANGE,
                "blue" to WallpaperColor.BLUE,
                "green" to WallpaperColor.GREEN,
                "pink" to WallpaperColor.PINK,
            )
            var resolves = 0
            repository.wallpapers = colors.keys.map { wallpaper(it) }
            val model = viewModel(
                colorResolver = WallpaperColorResolver { wallpaper ->
                    resolves += 1
                    colors[wallpaper.id]
                },
            )
            advanceUntilIdle()

            model.setColor(WallpaperColor.RED)
            advanceUntilIdle()
            assertEquals(listOf("red"), model.state.value.filtered.map { it.id })

            val resolvesBefore = resolves
            model.setColorSimilar(true)

            assertEquals(
                listOf("red", "orange", "pink"),
                model.state.value.filtered.map { it.id },
            )
            assertEquals(resolvesBefore, resolves)

            model.setColorSimilar(false)
            assertEquals(listOf("red"), model.state.value.filtered.map { it.id })

            model.setColorSimilar(true)
            model.setColor(null)
            val state = model.state.value
            assertNull(state.color)
            assertFalse(state.similarColors)
            assertEquals(colors.size, state.filtered.size)
        }

    @Test
    fun `forcing a remote collection detail reloads it from the api`() =
        runTest(dispatcher) {
            repository.wallpapers = listOf(wallpaper("1"), wallpaper("2"))
            repository.collections = listOf(
                WallpaperCollection(
                    id = "c1",
                    name = "Vieja",
                    isPublic = true,
                    wallpaperIds = listOf("1"),
                ),
            )
            val model = viewModel()
            advanceUntilIdle()
            assertEquals("Vieja", model.state.value.collectionItems.single().name)

            repository.collections = listOf(
                WallpaperCollection(
                    id = "c1",
                    name = "Nueva",
                    isPublic = true,
                    wallpaperIds = listOf("1", "2"),
                ),
            )
            model.loadCollectionDetail("c1", force = true)
            advanceUntilIdle()

            val state = model.state.value
            assertEquals("Nueva", state.collectionItems.single().name)
            val detail = state.detailCollection as LoadState.Content<CollectionDetailData>
            assertEquals("Nueva", detail.data.collection.name)
            assertEquals(listOf("1", "2"), detail.data.wallpapers.map { it.id })
            assertEquals("Nueva", cache.readCollections().single { it.id == "c1" }.name)
        }

    @Test
    fun `wallpapers added while colors are classifying get classified too`() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val resolved = mutableListOf<String>()
            val resolver = WallpaperColorResolver { item ->
                if (item.id == "1") gate.await()
                resolved += item.id
                WallpaperColor.BLUE
            }
            repository.wallpapers = (1..45).map { wallpaper("$it") }
            val model = viewModel(colorResolver = resolver)
            advanceUntilIdle()

            model.setColor(WallpaperColor.BLUE)
            runCurrent()
            assertTrue(model.state.value.classifyingColors)

            model.loadMore()
            runCurrent()
            assertFalse("45" in resolved)

            gate.complete(Unit)
            advanceUntilIdle()

            assertTrue("1" in resolved)
            assertTrue("45" in resolved)
            assertFalse(model.state.value.classifyingColors)
        }

    @Test
    fun `changing filters offline re-filters the cached feed instead of the old subset`() =
        runTest(dispatcher) {
            val ciudad = wallpaper("1").copy(category = "Ciudad")
            val abstracto = wallpaper("2").copy(category = "Abstracto")
            repository.wallpapers = listOf(ciudad, abstracto)
            cache.writeWallpapers(listOf(ciudad, abstracto))
            var online = true
            val model = viewModel(onlineCheck = { online })
            advanceUntilIdle()

            model.setCategory("Ciudad")
            advanceUntilIdle()
            assertEquals(listOf("1"), model.state.value.filtered.map { it.id })

            online = false
            model.setCategory("Abstracto")
            advanceUntilIdle()

            assertEquals(listOf("2"), model.state.value.filtered.map { it.id })
            assertTrue(model.state.value.offline)
        }

    @Test
    fun `a hard feed failure falls back to the cached wallpapers`() = runTest(dispatcher) {
        cache.writeWallpapers(listOf(wallpaper("cached")))
        repository.failWith = DannXError.Offline("sin red")
        repository.failTimes = 50
        val model = viewModel()
        advanceUntilIdle()
        assertEquals(listOf("cached"), model.state.value.wallpapers.map { it.id })

        model.setCategory("Ciudad")
        advanceUntilIdle()

        val state = model.state.value
        assertTrue(state.feed is LoadState.Content)
        assertEquals(listOf("cached"), state.wallpapers.map { it.id })
        assertTrue(state.offline)
    }

    @Test
    fun `loading a cache publishes the stored colors for the active filter`() =
        runTest(dispatcher) {
            var resolves = 0
            repository.wallpapers = listOf(wallpaper("1"))
            val model = viewModel(
                colorResolver = WallpaperColorResolver {
                    resolves += 1
                    WallpaperColor.BLUE
                },
                colorCacheStore = FakeColorCacheStore(mapOf("1" to WallpaperColor.RED)),
            )
            advanceUntilIdle()
            assertEquals(WallpaperColor.RED, model.state.value.wallpaperColors["1"])

            model.setColor(WallpaperColor.RED)
            advanceUntilIdle()

            assertEquals(listOf("1"), model.state.value.filtered.map { it.id })
            assertEquals(0, resolves)
        }

    @Test
    fun `clearing the cache drops the stored colors and reclassifies the active filter`() =
        runTest(dispatcher) {
            var resolves = 0
            val colorStore = FakeColorCacheStore(mapOf("1" to WallpaperColor.RED))
            repository.wallpapers = listOf(wallpaper("1"))
            val model = viewModel(
                colorResolver = WallpaperColorResolver {
                    resolves += 1
                    WallpaperColor.BLUE
                },
                colorCacheStore = colorStore,
            )
            advanceUntilIdle()
            model.setColor(WallpaperColor.RED)
            advanceUntilIdle()
            assertEquals(listOf("1"), model.state.value.filtered.map { it.id })

            model.clearCache()
            advanceUntilIdle()

            val state = model.state.value
            assertEquals(1, resolves)
            assertEquals(WallpaperColor.BLUE, state.wallpaperColors["1"])
            assertTrue(state.filtered.isEmpty())
            assertEquals(WallpaperColor.BLUE, colorStore.stored["1"])
        }

    @Test
    fun `clearing the cache with no color filter leaves no stale colors`() =
        runTest(dispatcher) {
            var resolves = 0
            val colorStore = FakeColorCacheStore(mapOf("1" to WallpaperColor.RED))
            repository.wallpapers = listOf(wallpaper("1"))
            val model = viewModel(
                colorResolver = WallpaperColorResolver {
                    resolves += 1
                    WallpaperColor.BLUE
                },
                colorCacheStore = colorStore,
            )
            advanceUntilIdle()
            assertEquals(WallpaperColor.RED, model.state.value.wallpaperColors["1"])

            model.clearCache()
            advanceUntilIdle()

            assertTrue(model.state.value.wallpaperColors.isEmpty())
            assertTrue(colorStore.stored.isEmpty())
            assertEquals(0, resolves)
        }

    @Test
    fun `remote collection mutations keep the cached copy up to date`() = runTest(dispatcher) {
        store.saveSession("admin@test", "token", null, "u1")
        repository.session = AdminSession("admin@test", "token", "u1")
        repository.collections = listOf(
            WallpaperCollection(
                id = "c1",
                name = "Vieja",
                ownerId = "u1",
                isPublic = true,
                wallpaperIds = listOf("1"),
            ),
        )
        repository.createdCollectionId = "c2"
        val model = viewModel()
        advanceUntilIdle()
        assertEquals(listOf("c1"), cache.readCollections().map { it.id })

        model.createCollection("Otra", "", isPublic = false)
        advanceUntilIdle()
        assertTrue(cache.readCollections().any { it.id == "c2" })

        model.addToCollection("c1", wallpaper("2"))
        advanceUntilIdle()
        assertEquals(
            listOf("1", "2"),
            cache.readCollections().first { it.id == "c1" }.wallpaperIds,
        )

        model.removeFromCollection("c1", "1")
        advanceUntilIdle()
        assertEquals(
            listOf("2"),
            cache.readCollections().first { it.id == "c1" }.wallpaperIds,
        )

        model.reorderCollection("c1", listOf("2", "3"))
        advanceUntilIdle()
        assertEquals(
            listOf("2", "3"),
            cache.readCollections().first { it.id == "c1" }.wallpaperIds,
        )

        model.setCollectionWallpapers("c1", listOf("3"))
        advanceUntilIdle()
        assertEquals(
            listOf("3"),
            cache.readCollections().first { it.id == "c1" }.wallpaperIds,
        )

        model.updateCollection("c1", "Nueva", "Desc", isPublic = false)
        advanceUntilIdle()
        val cached = cache.readCollections().first { it.id == "c1" }
        assertEquals("Nueva", cached.name)
        assertFalse(cached.isPublic)
    }

    @Test
    fun `forcing a detail reload ignores the cached copy`() = runTest(dispatcher) {
        repository.wallpapers = listOf(wallpaper("1"))
        val model = viewModel()
        advanceUntilIdle()
        repository.requestedByIds.clear()

        repository.wallpapers = listOf(wallpaper("1").copy(title = "Nueva"))
        model.loadWallpaperDetail("1", force = true)
        advanceUntilIdle()

        val detail = model.state.value.detailWallpaper as LoadState.Content<Wallpaper>
        assertEquals("Nueva", detail.data.title)
        assertEquals(listOf(listOf("1")), repository.requestedByIds)
    }

    @Test
    fun `missing downloads the server drops are not requested again`() = runTest(dispatcher) {
        store.rememberDownload("gone", "uri-g")
        store.rememberDownload("ok", "uri-o")
        val model = viewModel()
        advanceUntilIdle()
        repository.wallpapers = listOf(wallpaper("ok"))

        model.loadMissingDownloads()
        advanceUntilIdle()

        assertEquals(listOf("ok"), model.state.value.downloadedExtras.map { it.id })
        assertTrue(repository.requestedByIds.any { "gone" in it })

        repository.requestedByIds.clear()
        model.loadMissingDownloads()
        advanceUntilIdle()

        assertTrue(repository.requestedByIds.isEmpty())
    }

    @Test
    fun `a failed missing downloads request retries on the next call`() = runTest(dispatcher) {
        store.rememberDownload("later", "uri-l")
        val model = viewModel()
        advanceUntilIdle()
        repository.failWith = DannXError.Offline("sin red")
        repository.failTimes = 1

        model.loadMissingDownloads()
        advanceUntilIdle()
        assertTrue(model.state.value.downloadedExtras.isEmpty())

        repository.wallpapers = listOf(wallpaper("later"))
        model.loadMissingDownloads()
        advanceUntilIdle()

        assertEquals(listOf("later"), model.state.value.downloadedExtras.map { it.id })
    }

    @Test
    fun `detail resolves a wallpaper kept only in favorite extras`() = runTest(dispatcher) {
        store.toggleFavorite("fav")
        val model = viewModel()
        advanceUntilIdle()
        repository.wallpapers = listOf(wallpaper("fav"))
        model.loadMissingFavorites()
        advanceUntilIdle()
        assertEquals(listOf("fav"), model.state.value.favoriteExtras.map { it.id })

        repository.requestedByIds.clear()
        repository.wallpapers = emptyList()
        model.loadWallpaperDetail("fav")
        advanceUntilIdle()

        val detail = model.state.value.detailWallpaper as LoadState.Content<Wallpaper>
        assertEquals("fav", detail.data.id)
        assertTrue(repository.requestedByIds.isEmpty())
    }

    @Test
    fun `detail resolves a wallpaper kept only in downloaded extras`() = runTest(dispatcher) {
        store.rememberDownload("dl", "uri-d")
        val model = viewModel()
        advanceUntilIdle()
        repository.wallpapers = listOf(wallpaper("dl"))
        model.loadMissingDownloads()
        advanceUntilIdle()
        assertEquals(listOf("dl"), model.state.value.downloadedExtras.map { it.id })

        repository.requestedByIds.clear()
        repository.wallpapers = emptyList()
        model.loadWallpaperDetail("dl")
        advanceUntilIdle()

        val detail = model.state.value.detailWallpaper as LoadState.Content<Wallpaper>
        assertEquals("dl", detail.data.id)
        assertTrue(repository.requestedByIds.isEmpty())
    }

    @Test
    fun `a favorites response arriving after sign out is discarded`() = runTest(dispatcher) {
        store.toggleFavorite("late")
        val model = viewModel()
        advanceUntilIdle()
        repository.wallpapers = listOf(wallpaper("late"))
        val gate = CompletableDeferred<Unit>()
        repository.idsGate = gate

        model.loadMissingFavorites()
        runCurrent()
        assertTrue(model.state.value.loadingFavorites)

        model.signOut()
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()

        val state = model.state.value
        assertTrue(state.favorites.isEmpty())
        assertTrue(state.favoriteExtras.isEmpty())
        assertFalse(state.loadingFavorites)
    }

    @Test
    fun `a late collection prune does not touch data after sign out`() = runTest(dispatcher) {
        store.saveSession("admin@test", "token", null, "u1")
        repository.session = AdminSession("admin@test", "token", "u1")
        store.saveLocalCollections(
            listOf(
                WallpaperCollection(
                    id = "local-1",
                    name = "Mía",
                    ownerId = "local",
                    wallpaperIds = listOf("missing", "keep"),
                ),
            ),
        )
        repository.wallpapers = listOf(wallpaper("keep"))
        val gate = CompletableDeferred<Unit>()
        repository.idsGate = gate
        val model = viewModel()
        advanceUntilIdle()

        model.signOut()
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(
            listOf("missing", "keep"),
            store.localCollections().single().wallpaperIds,
        )
        assertEquals(
            listOf("missing", "keep"),
            model.state.value.collectionItems.first { it.id == "local-1" }.wallpaperIds,
        )
    }

    private fun wallpaper(id: String) = Wallpaper(
        id = id,
        title = "Fondo $id",
        category = "Abstracto",
        imageUrl = "https://example.com/$id.jpg",
    )
}

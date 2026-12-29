package com.dannx.walls.data

import com.dannx.walls.BackupController
import com.dannx.walls.MAX_BACKUP_IMPORT_BYTES
import com.dannx.walls.UiState
import com.dannx.walls.util.StringResolver
import com.dannx.walls.util.WallpaperTarget
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RotationBackupWidgetTest {

    @Test
    fun `picker excludes last wallpaper when alternatives exist`() {
        val picked = RotationPicker.pick(
            listOf("a", "b"), lastWallpaperId = "a", random = Random(1),
        )
        assertEquals("b", picked)
    }

    @Test
    fun `picker returns single candidate even if it is last`() {
        assertEquals("a", RotationPicker.pick(listOf("a"), "a"))
    }

    @Test
    fun `picker returns null for empty pool`() {
        assertNull(RotationPicker.pick(emptyList(), ""))
        assertNull(RotationPicker.pick(listOf(" ", ""), ""))
    }

    @Test
    fun `picker dedupes candidates`() {
        val picked = RotationPicker.pick(listOf("a", "a", "b"), "", Random(7))
        assertTrue(picked == "a" || picked == "b")
    }

    @Test
    fun `seeded pick is stable per seed and covers the pool`() {
        val ids = listOf("a", "b", "c", " ")
        assertEquals("b", RotationPicker.pickSeeded(ids, 1))
        assertEquals("b", RotationPicker.pickSeeded(ids, 7))
        assertEquals("c", RotationPicker.pickSeeded(ids, 2))
        assertEquals("a", RotationPicker.pickSeeded(ids, -3))
        assertNull(RotationPicker.pickSeeded(emptyList(), 0))
    }

    @Test
    fun `candidates resolves each source`() {
        assertEquals(
            listOf("f1"),
            RotationPicker.candidates(
                RotationSettings(source = RotationSource.FAVORITES),
                setOf("f1"), listOf("c1"), listOf("x1"),
            ),
        )
        assertEquals(
            listOf("c1"),
            RotationPicker.candidates(
                RotationSettings(source = RotationSource.COLLECTION),
                setOf("f1"), listOf("c1"), listOf("x1"),
            ),
        )
        assertEquals(
            listOf("x1"),
            RotationPicker.candidates(
                RotationSettings(source = RotationSource.FEED),
                setOf("f1"), listOf("c1"), listOf("x1"),
            ),
        )
    }

    @Test
    fun `in-memory rotation store records deduped history`() {
        val store = InMemoryRotationStore()
        store.recordRotation("a")
        store.recordRotation("b")
        store.recordRotation("a")
        assertEquals(listOf("a", "b"), store.rotationHistory())
    }

    @Test
    fun `backup codec round-trips and sanitizes`() {
        val backup = validBackup(
            favorites = listOf("a", "a", " ", "b"),
            localCollections = listOf(
                WallpaperCollection(
                    id = "local-1", name = "Mine", ownerId = "local",
                    wallpaperIds = listOf("w1", "w1", "w2"),
                ),
                WallpaperCollection(id = "", name = "Broken"),
            ),
            recentSearches = listOf("Ocean", "ocean", "Sun"),
        )
        val decoded = BackupCodec.decode(BackupCodec.encode(backup)).getOrThrow()
        assertEquals(listOf("a", "b"), decoded.favorites)
        assertEquals(1, decoded.localCollections.size)
        assertEquals(listOf("w1", "w2"), decoded.localCollections[0].wallpaperIds)
        assertEquals(listOf("Ocean", "Sun"), decoded.recentSearches)
    }

    @Test
    fun `backup codec rejects newer version`() {
        val future = BackupCodec.encode(validBackup(version = BACKUP_VERSION + 1))
        assertTrue(BackupCodec.decode(future).isFailure)
    }

    @Test
    fun `backup codec rejects malformed json`() {
        assertTrue(BackupCodec.decode("not json").isFailure)
        assertTrue(BackupCodec.decode("[]").isFailure)
    }

    @Test
    fun `backup codec rejects incomplete payloads`() {
        // Un objeto vacío o sin todas las secciones no puede pasar por un
        // backup válido: importarlo borraría colecciones y ajustes locales.
        assertTrue(BackupCodec.decode("{}").isFailure)
        assertTrue(BackupCodec.decode("""{"version":1}""").isFailure)
        val missingWidget = BackupCodec.encode(validBackup())
            .replace(Regex(""","widget":\{[^}]*\}"""), "")
        assertTrue(BackupCodec.decode(missingWidget).isFailure)
    }

    @Test
    fun `appearance sync flag defaults on and persists`() {
        val store = InMemoryAppearanceStore()
        assertTrue(store.syncWithWallpaper())
        store.saveSyncWithWallpaper(false)
        assertEquals(false, store.syncWithWallpaper())
        store.reset()
        assertTrue(store.syncWithWallpaper())
    }

    @Test
    fun `widget store is per-id and cleans up`() {
        val store = InMemoryWidgetConfigStore()
        assertEquals(WidgetSettings.DEFAULT, store.widgetSettings(7))
        assertFalse(store.hasWidgetSettings(7))
        store.saveWidgetSettings(
            7, WidgetSettings(WidgetSource.COLLECTION, "local-1", WidgetShape.COOKIE_9),
        )
        assertTrue(store.hasWidgetSettings(7))
        assertEquals(WidgetSource.COLLECTION, store.widgetSettings(7).source)
        assertEquals(WidgetShape.COOKIE_9, store.widgetSettings(7).shape)
        assertEquals(WidgetSettings.DEFAULT, store.widgetSettings(0))
        store.removeWidgetSettings(7)
        assertFalse(store.hasWidgetSettings(7))
        assertEquals(WidgetSettings.DEFAULT, store.widgetSettings(7))
    }

    @Test
    fun `new widget inherits default source from settings slot`() {
        val context = RuntimeEnvironment.getApplication()
        val store = WidgetConfigPrefs(context)
        store.removeWidgetSettings(0)
        store.removeWidgetSettings(42)
        store.saveWidgetSettings(
            0,
            WidgetSettings(WidgetSource.RANDOM, "", WidgetShape.ROUNDED),
        )
        assertFalse(store.hasWidgetSettings(42))
        assertEquals(WidgetSource.RANDOM, store.widgetSettings(42).source)
        store.saveWidgetSettings(42, WidgetSettings(WidgetSource.DAILY, "", WidgetShape.GEM))
        assertEquals(WidgetSource.DAILY, store.widgetSettings(42).source)
        assertEquals(WidgetShape.GEM, store.widgetSettings(42).shape)
        store.removeWidgetSettings(42)
        store.removeWidgetSettings(0)
    }

    @Test
    fun `backup keeps widget shape`() {
        val backup = validBackup(
            widget = BackupWidget(
                source = WidgetSource.RANDOM.name,
                collectionId = "c1",
                shape = WidgetShape.FLOWER.name,
            ),
        )
        val decoded = BackupCodec.decode(BackupCodec.encode(backup)).getOrThrow()
        assertEquals(WidgetSource.RANDOM.name, decoded.widget.source)
        assertEquals("c1", decoded.widget.collectionId)
        assertEquals(WidgetShape.FLOWER.name, decoded.widget.shape)
    }

    @Test
    fun `rotation interval names round-trip`() {
        RotationInterval.entries.forEach { interval ->
            assertEquals(interval, RotationInterval.fromName(interval.name))
        }
        assertEquals(RotationInterval.DAILY, RotationInterval.fromName(null) ?: RotationInterval.DAILY)
        assertNull(RotationInterval.fromName("NOPE"))
    }

    @Test
    fun `rotation settings defaults`() {
        val settings = RotationSettings()
        assertEquals(false, settings.enabled)
        assertEquals(WallpaperTarget.BOTH, settings.target)
        assertEquals(RotationInterval.DAILY, settings.interval)
    }

    @Test
    fun `daily wallpaper round-trips through prefs`() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = Prefs(
            context,
            cipher = FakeSessionCipher(),
            migrationDispatcher = Dispatchers.Unconfined,
        )
        prefs.clearDailyWallpaper()
        val wallpaper = Wallpaper(
            id = "diario-1",
            title = "Fondo del día",
            category = "Naturaleza",
            imageUrl = "https://example.test/diario.jpg",
            tags = listOf("sol", "mar"),
        )
        prefs.rememberDailyWallpaper("2026-12-21", wallpaper)

        val fresh = Prefs(
            context,
            cipher = FakeSessionCipher(),
            migrationDispatcher = Dispatchers.Unconfined,
        )
        assertEquals("diario-1", fresh.dailyWallpaper("2026-12-21")?.id)
        assertEquals("Fondo del día", fresh.dailyWallpaper("2026-12-21")?.title)
        assertEquals(listOf("sol", "mar"), fresh.dailyWallpaper("2026-12-21")?.tags)
        assertNull(fresh.dailyWallpaper("2026-12-22"))
        fresh.clearDailyWallpaper()
    }

    @Test
    fun `backup codec forces imported collections to be local`() {
        val spoofed = WallpaperCollection(
            id = "remote-uuid-123",
            name = "Fake",
            ownerId = "someone-else",
            wallpaperIds = listOf("w1"),
        )
        val decoded = BackupCodec.decode(
            BackupCodec.encode(validBackup(localCollections = listOf(spoofed))),
        ).getOrThrow()

        val imported = decoded.localCollections.single()
        assertEquals("local-remote-uuid-123", imported.id)
        assertEquals(LOCAL_COLLECTION_OWNER, imported.ownerId)
        assertTrue(imported.isLocal)
    }

    @Test
    fun `a backup exported before these changes still imports intact`() = runBlocking {
        // JSON con la forma exacta que emitía BackupCodec antes del
        // endurecimiento (mismos campos, encodeDefaults=true): las
        // colecciones locales genuinas ya traían id local- y owner local,
        // así que forzar ambos al importar no debe tocarlas.
        val legacyJson = """{"version":1,"exportedAt":"2026-12-20T12:00:00Z",""" +
            """"favorites":["w1","w2"],""" +
            """"localCollections":[{"id":"local-3f8a1c2e-1111-4222-8333-444455556666",""" +
            """"name":"Mías","description":"desc","ownerId":"local","ownerName":"Tú",""" +
            """"isPublic":false,"createdAt":"2026-12-01T10:00:00Z",""" +
            """"wallpaperIds":["w1","w3"]}],""" +
            """"appearance":{"themeMode":"DARK","liteMode":false,"liveMotion":"NORMAL",""" +
            """"openEditorOnApply":true,"colorSeed":"","paletteStyle":"TONAL_SPOT",""" +
            """"contrastLevel":"STANDARD","amoled":false},""" +
            """"rotation":{"enabled":false,"interval":"DAILY","source":"FEED",""" +
            """"collectionId":"","wifiOnly":false,"target":"BOTH"},""" +
            """"widget":{"source":"DAILY","collectionId":"","shape":"ROUNDED"},""" +
            """"recentSearches":["playa"],""" +
            """"appSettings":{"tagline":"","bannerText":"","bannerEnabled":false}}"""

        val decoded = BackupCodec.decode(legacyJson).getOrThrow()
        val imported = decoded.localCollections.single()
        assertEquals("local-3f8a1c2e-1111-4222-8333-444455556666", imported.id)
        assertEquals(LOCAL_COLLECTION_OWNER, imported.ownerId)
        assertEquals("Mías", imported.name)
        assertEquals(listOf("w1", "w3"), imported.wallpaperIds)
        assertEquals(listOf("w1", "w2"), decoded.favorites)

        val context = RuntimeEnvironment.getApplication()
        runCatching {
            androidx.work.WorkManager.initialize(
                context,
                androidx.work.Configuration.Builder().build(),
            )
        }
        val prefs = Prefs(context, cipher = FakeSessionCipher(), migrationDispatcher = Dispatchers.Unconfined)
        val controller = BackupController(
            appContext = context,
            scope = CoroutineScope(Dispatchers.Unconfined),
            state = MutableStateFlow(UiState()),
            prefs = prefs,
            appearance = InMemoryAppearanceStore(),
            rotationStore = InMemoryRotationStore(),
            widgetStore = InMemoryWidgetConfigStore(),
            strings = StringResolver { _, _ -> "x" },
        )

        assertTrue(controller.importFrom(ByteArrayInputStream(legacyJson.toByteArray())))
        assertEquals(
            listOf("local-3f8a1c2e-1111-4222-8333-444455556666"),
            prefs.localCollections().map { it.id },
        )
        assertEquals(setOf("w1", "w2"), prefs.favorites())
    }

    @Test
    fun `backup import without local collections keeps the ones on device`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        runCatching {
            androidx.work.WorkManager.initialize(
                context,
                androidx.work.Configuration.Builder().build(),
            )
        }
        val prefs = Prefs(context, cipher = FakeSessionCipher(), migrationDispatcher = Dispatchers.Unconfined)
        val existing = WallpaperCollection(
            id = "local-1", name = "Mine", ownerId = LOCAL_COLLECTION_OWNER,
        )
        prefs.saveLocalCollections(listOf(existing))
        val controller = BackupController(
            appContext = context,
            scope = CoroutineScope(Dispatchers.Unconfined),
            state = MutableStateFlow(UiState()),
            prefs = prefs,
            appearance = InMemoryAppearanceStore(),
            rotationStore = InMemoryRotationStore(),
            widgetStore = InMemoryWidgetConfigStore(),
            strings = StringResolver { _, _ -> "x" },
        )
        val backup = validBackup(
            appSettings = BackupAppSettings(
                tagline = "x".repeat(200),
                bannerText = "aviso",
                bannerEnabled = true,
            ),
        )
        val json = BackupCodec.encode(backup)

        assertTrue(controller.importFrom(ByteArrayInputStream(json.toByteArray())))
        assertEquals(listOf("local-1"), prefs.localCollections().map { it.id })
        assertEquals(120, prefs.appSettings().tagline.length)
    }

    @Test
    fun `backup import publishes local collections before reloading`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        runCatching {
            androidx.work.WorkManager.initialize(
                context,
                androidx.work.Configuration.Builder().build(),
            )
        }
        val prefs = Prefs(context, cipher = FakeSessionCipher(), migrationDispatcher = Dispatchers.Unconfined)
        val remote = WallpaperCollection(id = "remote-1", name = "Remota", isPublic = true)
        val state = MutableStateFlow(UiState(collectionItems = listOf(remote)))
        var reloads = 0
        val controller = BackupController(
            appContext = context,
            scope = CoroutineScope(Dispatchers.Unconfined),
            state = state,
            prefs = prefs,
            appearance = InMemoryAppearanceStore(),
            rotationStore = InMemoryRotationStore(),
            widgetStore = InMemoryWidgetConfigStore(),
            strings = StringResolver { _, _ -> "x" },
            ioDispatcher = Dispatchers.Unconfined,
            reloadCollections = { reloads += 1 },
        )
        val imported = WallpaperCollection(
            id = "local-imported",
            name = "Importada",
            ownerId = LOCAL_COLLECTION_OWNER,
            wallpaperIds = listOf("w1"),
        )
        val json = BackupCodec.encode(validBackup(localCollections = listOf(imported)))

        assertTrue(controller.importFrom(ByteArrayInputStream(json.toByteArray())))

        assertEquals(
            listOf("local-imported", "remote-1"),
            state.value.collectionItems.map { it.id },
        )
        assertEquals(1, reloads)
    }

    @Test
    fun `backup import rejects oversized files`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val prefs = Prefs(context, cipher = FakeSessionCipher(), migrationDispatcher = Dispatchers.Unconfined)
        val controller = BackupController(
            appContext = context,
            scope = CoroutineScope(Dispatchers.Unconfined),
            state = MutableStateFlow(UiState()),
            prefs = prefs,
            appearance = InMemoryAppearanceStore(),
            rotationStore = InMemoryRotationStore(),
            widgetStore = InMemoryWidgetConfigStore(),
            strings = StringResolver { _, _ -> "x" },
        )
        val huge = ByteArrayInputStream(ByteArray(MAX_BACKUP_IMPORT_BYTES + 1))
        assertFalse(controller.importFrom(huge))
    }

    @Test
    fun `backup round-trips the appearance sync flag and recent searches`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        runCatching {
            androidx.work.WorkManager.initialize(
                context,
                androidx.work.Configuration.Builder().build(),
            )
        }
        val prefs = Prefs(context, cipher = FakeSessionCipher(), migrationDispatcher = Dispatchers.Unconfined)
        prefs.rememberSearch("playa")
        val sourceAppearance = InMemoryAppearanceStore()
        sourceAppearance.saveSyncWithWallpaper(false)
        sourceAppearance.savePaletteStyle(ColorPaletteStyle.VIBRANT)
        val exported = MutableStateFlow(UiState())

        val exporter = BackupController(
            appContext = context,
            scope = CoroutineScope(Dispatchers.Unconfined),
            state = exported,
            prefs = prefs,
            appearance = sourceAppearance,
            rotationStore = InMemoryRotationStore(),
            widgetStore = InMemoryWidgetConfigStore(),
            strings = StringResolver { _, _ -> "x" },
            ioDispatcher = Dispatchers.Unconfined,
        )
        val out = ByteArrayOutputStream()
        exporter.exportTo(out)
        val decoded = BackupCodec.decode(out.toString("UTF-8")).getOrThrow()
        assertFalse(decoded.appearance.syncWithWallpaper)
        assertEquals(ColorPaletteStyle.VIBRANT.name, decoded.appearance.paletteStyle)
        assertEquals(listOf("playa"), decoded.recentSearches)

        val targetPrefs = Prefs(context, cipher = FakeSessionCipher(), migrationDispatcher = Dispatchers.Unconfined)
        targetPrefs.clearRecentSearches()
        val targetAppearance = InMemoryAppearanceStore()
        val importer = BackupController(
            appContext = context,
            scope = CoroutineScope(Dispatchers.Unconfined),
            state = MutableStateFlow(UiState()),
            prefs = targetPrefs,
            appearance = targetAppearance,
            rotationStore = InMemoryRotationStore(),
            widgetStore = InMemoryWidgetConfigStore(),
            strings = StringResolver { _, _ -> "x" },
            ioDispatcher = Dispatchers.Unconfined,
        )

        assertTrue(importer.importFrom(ByteArrayInputStream(out.toByteArray())))
        assertFalse(targetAppearance.syncWithWallpaper())
        assertEquals(ColorPaletteStyle.VIBRANT, targetAppearance.paletteStyle())
    }

    private fun validBackup(
        version: Int = BACKUP_VERSION,
        favorites: List<String> = emptyList(),
        localCollections: List<WallpaperCollection> = emptyList(),
        recentSearches: List<String> = emptyList(),
        widget: BackupWidget = BackupWidget(),
        appSettings: BackupAppSettings = BackupAppSettings(),
    ): DannXBackup = DannXBackup(
        version = version,
        exportedAt = "2026-12-21T12:00:00Z",
        favorites = favorites,
        localCollections = localCollections,
        appearance = BackupAppearance(),
        rotation = BackupRotation(),
        widget = widget,
        recentSearches = recentSearches,
        appSettings = appSettings,
    )
}

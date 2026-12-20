package com.dannx.walls.ui.screenshot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onRoot
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.intercept.Interceptor
import coil3.request.transitionFactory
import coil3.transition.Transition
import com.dannx.walls.data.Wallpaper
import com.dannx.walls.ui.components.FeaturedCard
import com.dannx.walls.ui.components.HeroHeight
import com.dannx.walls.ui.components.HeroWidthRatio
import com.dannx.walls.ui.screens.DetailScreen
import com.dannx.walls.ui.theme.DannXTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Hero y detalle con la variante WebP propia, con su respaldo al original
 * cuando falta la variante y con el estado de error si no hay imagen. Un
 * ImageLoader falso sirve bitmaps de color sólido distinto para cada URL: así
 * el dorado distingue a simple vista qué fuente se terminó mostrando.
 */
@Config(sdk = [34], qualifiers = "en-w411dp-h891dp-420dpi")
class ImageStateScreenshotTest : ScreenshotTestBase() {

    private val images = FakeImages()

    @OptIn(DelicateCoilApi::class)
    @After
    fun tearDown() {
        SingletonImageLoader.reset()
    }

    @Test
    fun `hero with display variant`() {
        images.success(DISPLAY_KEY, Color.rgb(0x45, 0x5A, 0xA8))
        images.success(THUMB_KEY, Color.rgb(0x8C, 0xB4, 0xFF))
        images.success(ORIGINAL_KEY, Color.rgb(0xC8, 0x7A, 0x32))
        captureHero("hero_loaded_en", dark = false)
    }

    @Test
    fun `hero with display variant dark`() {
        images.success(DISPLAY_KEY, Color.rgb(0x45, 0x5A, 0xA8))
        images.success(THUMB_KEY, Color.rgb(0x8C, 0xB4, 0xFF))
        images.success(ORIGINAL_KEY, Color.rgb(0xC8, 0x7A, 0x32))
        captureHero("hero_loaded_dark_en", dark = true)
    }

    @Test
    fun `hero falls back to the original when display variant is missing`() {
        images.failure(DISPLAY_KEY)
        images.success(THUMB_KEY, Color.rgb(0x8C, 0xB4, 0xFF))
        images.success(ORIGINAL_KEY, Color.rgb(0xC8, 0x7A, 0x32))
        captureHero("hero_fallback_en", dark = false)
    }

    @Test
    fun `hero falls back to the original when display variant is missing dark`() {
        images.failure(DISPLAY_KEY)
        images.success(THUMB_KEY, Color.rgb(0x8C, 0xB4, 0xFF))
        images.success(ORIGINAL_KEY, Color.rgb(0xC8, 0x7A, 0x32))
        captureHero("hero_fallback_dark_en", dark = true)
    }

    @Test
    fun `hero shows an error state when every image fails`() {
        images.failure("demo")
        captureHero("hero_error_en", dark = false)
    }

    @Test
    fun `hero shows an error state when every image fails dark`() {
        images.failure("demo")
        captureHero("hero_error_dark_en", dark = true)
    }

    @Test
    fun `detail with display variant`() {
        images.success(DISPLAY_KEY, Color.rgb(0x2F, 0x7A, 0x6C))
        images.success(THUMB_KEY, Color.rgb(0x9A, 0xD8, 0xC8))
        images.success(ORIGINAL_KEY, Color.rgb(0xB8, 0x4A, 0x62))
        captureDetail("detail_loaded_en", dark = false)
    }

    @Test
    fun `detail with display variant dark`() {
        images.success(DISPLAY_KEY, Color.rgb(0x2F, 0x7A, 0x6C))
        images.success(THUMB_KEY, Color.rgb(0x9A, 0xD8, 0xC8))
        images.success(ORIGINAL_KEY, Color.rgb(0xB8, 0x4A, 0x62))
        captureDetail("detail_loaded_dark_en", dark = true)
    }

    @Test
    fun `detail falls back to the original when display variant is missing`() {
        images.failure(DISPLAY_KEY)
        images.success(THUMB_KEY, Color.rgb(0x9A, 0xD8, 0xC8))
        images.success(ORIGINAL_KEY, Color.rgb(0xB8, 0x4A, 0x62))
        captureDetail("detail_fallback_en", dark = false)
    }

    @Test
    fun `detail falls back to the original when display variant is missing dark`() {
        images.failure(DISPLAY_KEY)
        images.success(THUMB_KEY, Color.rgb(0x9A, 0xD8, 0xC8))
        images.success(ORIGINAL_KEY, Color.rgb(0xB8, 0x4A, 0x62))
        captureDetail("detail_fallback_dark_en", dark = true)
    }

    @Test
    fun `detail shows the neutral background when every image fails`() {
        images.failure("demo")
        captureDetail("detail_error_en", dark = false)
    }

    @Test
    fun `detail shows the neutral background when every image fails dark`() {
        images.failure("demo")
        captureDetail("detail_error_dark_en", dark = true)
    }

    private fun captureHero(name: String, dark: Boolean) {
        images.install(RuntimeEnvironment.getApplication())
        captureWithImages(name, dark) {
            val wallpaper = sampleWallpaper()
            Box(
                Modifier.size(width = HeroHeight * HeroWidthRatio, height = HeroHeight),
            ) {
                FeaturedCard(
                    wallpaper = wallpaper,
                    isFavorite = false,
                    onClick = {},
                    onToggleFavorite = {},
                )
            }
        }
    }

    private fun captureDetail(name: String, dark: Boolean) {
        images.install(RuntimeEnvironment.getApplication())
        captureWithImages(name, dark) {
            DetailScreen(
                wallpaper = sampleWallpaper(),
                isFavorite = false,
                collections = emptyList(),
                canManageCollections = false,
                canChooseCollectionDestination = false,
                collectionBusy = false,
                onBack = {},
                onToggleFavorite = {},
                onDownload = {},
                onOpenEditor = {},
                onSetWallpaper = {},
                onShare = {},
                onCancelAction = {},
                onOpenFile = {},
                onDownloadAgain = {},
                onDismissDownloadPrompt = {},
                onAddToCollection = {},
                onCreateCollection = { _, _, _, _ -> },
            )
        }
    }

    private fun captureWithImages(
        name: String,
        dark: Boolean,
        content: @Composable () -> Unit,
    ) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            DannXTheme(darkTheme = dark, dynamicColor = false) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    content()
                }
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        var lastFetches = -1
        var stableFrames = 0
        var frame = 0
        while (frame < 80) {
            composeRule.waitForIdle()
            composeRule.mainClock.advanceTimeByFrame()
            val current = images.fetches
            if (current > 0 && current == lastFetches) {
                stableFrames += 1
                if (stableFrames >= 5) break
            } else {
                stableFrames = 0
            }
            lastFetches = current
            frame += 1
        }
        composeRule.mainClock.advanceTimeBy(1_500L)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("$name.png")
    }

    private fun sampleWallpaper() = Wallpaper(
        id = "demo",
        title = "Fondo de prueba",
        category = "Abstracto",
        author = "DannX",
        imageUrl = "https://demo.supabase.co/storage/v1/object/public/wallpapers/demo.jpg",
    )

    private class FakeImages {
        private val colors = LinkedHashMap<String, Int>()
        private val failures = mutableSetOf<String>()

        @Volatile
        var fetches: Int = 0
            private set

        fun success(urlKey: String, color: Int) {
            colors[urlKey] = color
        }

        fun failure(urlKey: String) {
            failures += urlKey
        }

        @OptIn(DelicateCoilApi::class)
        fun install(context: Context) {
            val loader = ImageLoader.Builder(context)
                .components {
                    // El crossfade del hero mide tiempo real con
                    // TimeSource.Monotonic y en Robolectric queda en alfa 0:
                    // se anula solo en la prueba para capturar la imagen ya
                    // asentada, sin cambiar el código de producción.
                    add(
                        Interceptor { chain ->
                            val settled = chain.request.newBuilder()
                                .transitionFactory(Transition.Factory.NONE)
                                .build()
                            chain.withRequest(settled).proceed()
                        },
                    )
                    add(
                        Fetcher.Factory<Any> { data, _, _ ->
                            val url = data.toString()
                            Fetcher {
                                fetches += 1
                                val failed = failures.any { url.contains(it) } ||
                                    colors.keys.none { url.contains(it) }
                                if (failed) {
                                    throw IllegalStateException("forced image failure: $url")
                                }
                                val color = colors.entries.first { url.contains(it.key) }.value
                                ImageFetchResult(
                                    image = sampleBitmap(color).asImage(),
                                    isSampled = false,
                                    dataSource = DataSource.MEMORY,
                                )
                            }
                        },
                        Any::class,
                    )
                }
                .memoryCache(null)
                .diskCache(null)
                .build()
            SingletonImageLoader.setUnsafe(loader)
        }
    }

    private companion object {
        const val DISPLAY_KEY = "display/demo.webp"
        const val THUMB_KEY = "thumbs/demo.webp"
        const val ORIGINAL_KEY = "demo.jpg"

        fun sampleBitmap(background: Int): Bitmap {
            val bitmap = Bitmap.createBitmap(180, 320, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(background)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.color = Color.argb(70, 255, 255, 255)
            canvas.drawCircle(60f, 90f, 54f, paint)
            paint.color = Color.argb(90, 0, 0, 0)
            canvas.drawOval(RectF(80f, 190f, 260f, 330f), paint)
            paint.color = Color.argb(45, 255, 255, 255)
            canvas.drawRect(0f, 130f, 180f, 170f, paint)
            return bitmap
        }
    }
}

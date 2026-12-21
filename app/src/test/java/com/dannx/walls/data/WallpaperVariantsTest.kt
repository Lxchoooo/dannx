package com.dannx.walls.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WallpaperVariantsTest {

    @Test
    fun `object name swaps extension and keeps folders`() {
        assertEquals(
            "thumbs/uuid.webp",
            wallpaperVariantObjectName("uuid.jpg", WallpaperThumbFolder),
        )
        assertEquals(
            "display/dir/uuid.webp",
            wallpaperVariantObjectName("dir/uuid.png", WallpaperDisplayFolder),
        )
        assertEquals(
            "thumbs/sin-extension.webp",
            wallpaperVariantObjectName("sin-extension", WallpaperThumbFolder),
        )
        assertNull(wallpaperVariantObjectName("", WallpaperThumbFolder))
        assertNull(wallpaperVariantObjectName("a/../b.jpg", WallpaperThumbFolder))
    }

    @Test
    fun `variant url derives from publicly served wallpaper`() {
        val original =
            "https://proj.supabase.co/storage/v1/object/public/wallpapers/a/b.jpg"
        assertEquals(
            "https://proj.supabase.co/storage/v1/object/public/wallpapers/thumbs/a/b.webp",
            wallpaperVariantUrl(original, WallpaperThumbFolder),
        )
        assertEquals(
            "https://proj.supabase.co/storage/v1/object/public/wallpapers/display/a/b.webp",
            wallpaperVariantUrl(original, WallpaperDisplayFolder),
        )
    }

    @Test
    fun `variant url preserves encoding and drops query`() {
        assertEquals(
            "https://proj.supabase.co/storage/v1/object/public/wallpapers/thumbs/my%20file.webp",
            wallpaperVariantUrl(
                "https://proj.supabase.co/storage/v1/object/public/wallpapers/my%20file.jpg?token=x",
                WallpaperThumbFolder,
            ),
        )
    }

    @Test
    fun `non production urls fall back to originals`() {
        assertNull(wallpaperVariantUrl("https://picsum.photos/seed/x/540/960", WallpaperThumbFolder))
        assertNull(wallpaperVariantUrl("file:///data/a.jpg", WallpaperThumbFolder))
        assertNull(wallpaperVariantUrl("", WallpaperThumbFolder))
        assertNull(
            wallpaperVariantUrl(
                "https://proj.supabase.co/storage/v1/object/public/wallpapers/",
                WallpaperThumbFolder,
            ),
        )
    }

    @Test
    fun `wallpaper derives both variants and keeps demo thumb`() {
        val prod = Wallpaper(
            id = "1",
            title = "t",
            category = "c",
            imageUrl = "https://proj.supabase.co/storage/v1/object/public/wallpapers/a.jpg",
        )
        assertEquals(
            "https://proj.supabase.co/storage/v1/object/public/wallpapers/thumbs/a.webp",
            prod.thumbnailUrl,
        )
        assertEquals(
            "https://proj.supabase.co/storage/v1/object/public/wallpapers/display/a.webp",
            prod.displayUrl,
        )

        val demo = Wallpaper(
            id = "2",
            title = "t",
            category = "c",
            imageUrl = "https://picsum.photos/seed/x/1080/1920",
            thumbUrl = "https://picsum.photos/seed/x/540/960",
        )
        assertEquals(demo.thumbUrl, demo.thumbnailUrl)
        assertEquals(demo.imageUrl, demo.displayUrl)
    }
}

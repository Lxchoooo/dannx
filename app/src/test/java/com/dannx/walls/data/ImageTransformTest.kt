package com.dannx.walls.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImageTransformTest {

    @Test
    fun `rewrites supabase public object to render transform`() {
        assertEquals(
            "https://proj.supabase.co/storage/v1/render/image/public/wallpapers/a/b.jpg" +
                "?width=540&height=960&resize=cover&quality=60",
            supabaseImageTransformUrl(
                "https://proj.supabase.co/storage/v1/object/public/wallpapers/a/b.jpg",
                width = 540,
                height = 960,
            ),
        )
    }

    @Test
    fun `keeps encoded path and drops query`() {
        assertEquals(
            "https://proj.supabase.co/storage/v1/render/image/public/wallpapers/my%20file.jpg" +
                "?width=64&height=64&resize=cover&quality=50",
            supabaseImageTransformUrl(
                "https://proj.supabase.co/storage/v1/object/public/wallpapers/my%20file.jpg?token=x",
                width = 64,
                height = 64,
                quality = 50,
            ),
        )
    }

    @Test
    fun `non-supabase urls fall back to null`() {
        assertNull(supabaseImageTransformUrl("https://picsum.photos/seed/x/540/960", 64, 64))
        assertNull(supabaseImageTransformUrl("file:///data/a.jpg", 64, 64))
        assertNull(supabaseImageTransformUrl("", 64, 64))
        assertNull(supabaseImageTransformUrl("https://proj.supabase.co/storage/v1/object/public/wallpapers/", 64, 64))
    }

    @Test
    fun `thumbnailUrl uses transform only for prod walls`() {
        val prod = Wallpaper(
            id = "1",
            title = "t",
            category = "c",
            imageUrl = "https://proj.supabase.co/storage/v1/object/public/wallpapers/a.jpg",
        )
        assertEquals(
            "https://proj.supabase.co/storage/v1/render/image/public/wallpapers/a.jpg" +
                "?width=540&height=960&resize=cover&quality=60",
            prod.thumbnailUrl,
        )

        val demo = Wallpaper(
            id = "2",
            title = "t",
            category = "c",
            imageUrl = "https://picsum.photos/seed/x/1080/1920",
        )
        assertEquals(demo.imageUrl, demo.thumbnailUrl)
    }
}

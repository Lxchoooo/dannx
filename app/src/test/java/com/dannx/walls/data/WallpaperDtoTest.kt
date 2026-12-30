package com.dannx.walls.data

import org.junit.Assert.assertEquals
import org.junit.Test

class WallpaperDtoTest {

    @Test
    fun `placeholder color trims and canonicalizes valid hex`() {
        val wallpaper = WallpaperDto(
            id = "w1",
            storagePath = "wallpapers/w1.jpg",
            placeholderColor = "  #A1B2C3  ",
        ).toWallpaper("https://example.test")

        assertEquals("#a1b2c3", wallpaper.placeholderColor)
    }

    @Test
    fun `placeholder color rejects malformed values`() {
        val invalid = listOf("", "#12345", "#1234567", "#GGGGGG", "a1b2c3", "#a1b2c3d")

        invalid.forEach { value ->
            val wallpaper = WallpaperDto(
                id = "w1",
                storagePath = "wallpapers/w1.jpg",
                placeholderColor = value,
            ).toWallpaper("https://example.test")
            assertEquals("Rejected $value", "", wallpaper.placeholderColor)
        }
    }

    @Test
    fun `storage path encodes spaces and keeps slashes`() {
        val wallpaper = WallpaperDto(
            id = "w1",
            storagePath = "user/My Photo.jpg",
        ).toWallpaper("https://example.test")

        assertEquals(
            "https://example.test/storage/v1/object/public/wallpapers/user/My%20Photo.jpg",
            wallpaper.imageUrl,
        )
    }

    @Test
    fun `storage path rejects traversal and unsafe delimiters`() {
        val invalid = listOf(
            "",
            " ",
            "user//file.jpg",
            "user/./file.jpg",
            "user/../file.jpg",
            "user\\file.jpg",
            "user/file?.jpg",
            "user/file#1.jpg",
            "user/file%2F.jpg",
        )

        invalid.forEach { path ->
            val wallpaper = WallpaperDto(id = "w1", storagePath = path)
                .toWallpaper("https://example.test")
            assertEquals("Rejected $path", "", wallpaper.imageUrl)
        }
    }
}

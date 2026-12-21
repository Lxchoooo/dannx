package com.dannx.walls.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UploadMetadataTest {
    private fun exifApp1(orientation: Int): ByteArray {
        val tiff = ByteArrayOutputStream().apply {
            write("II".toByteArray(StandardCharsets.US_ASCII))
            write(byteArrayOf(42, 0))
            write(byteArrayOf(8, 0, 0, 0))
            write(byteArrayOf(1, 0))
            write(byteArrayOf(0x12, 0x01))
            write(byteArrayOf(3, 0))
            write(byteArrayOf(1, 0, 0, 0))
            write(byteArrayOf(orientation.toByte(), 0))
            write(byteArrayOf(0, 0))
            write(byteArrayOf(0, 0, 0, 0))
        }.toByteArray()
        val payload = ByteArrayOutputStream().apply {
            write("Exif".toByteArray(StandardCharsets.US_ASCII))
            write(byteArrayOf(0, 0))
            write(tiff)
            write("GPSLatitude-SECRET".toByteArray(StandardCharsets.US_ASCII))
        }.toByteArray()
        val length = payload.size + 2
        return byteArrayOf(
            0xFF.toByte(),
            0xE1.toByte(),
            ((length shr 8) and 0xFF).toByte(),
            (length and 0xFF).toByte(),
        ) + payload
    }

    private fun jpegWithExif(orientation: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(20, 120, 200))
        val jpeg = ByteArrayOutputStream()
        assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, jpeg))
        bitmap.recycle()
        val bytes = jpeg.toByteArray()
        return ByteArrayOutputStream().apply {
            write(bytes, 0, 2)
            write(exifApp1(orientation))
            write(bytes, 2, bytes.size - 2)
        }.toByteArray()
    }

    private fun sanitize(input: ByteArray): Pair<File, File> {
        val dir = androidx.test.platform.app.InstrumentationRegistry
            .getInstrumentation()
            .targetContext.cacheDir
        val source = File.createTempFile("metadata-source-", ".jpg", dir)
        val destination = File.createTempFile("metadata-clean-", ".jpg", dir)
        source.writeBytes(input)
        assertTrue(NativeMetadata.sanitizeFile(source.absolutePath, destination.absolutePath))
        return source to destination
    }

    @Test
    fun nativeMetadataLibraryLoads() {
        assertTrue(NativeMetadata.loaded)
    }

    @Test
    fun stripsExifFromRealJpegAndKeepsItDecodable() {
        val (source, destination) = sanitize(jpegWithExif(orientation = 1))
        try {
            val cleaned = destination.readBytes()
            val text = String(cleaned, StandardCharsets.ISO_8859_1)
            assertFalse(text.contains("GPSLatitude-SECRET"))
            assertFalse(text.contains("Exif"))
            val decoded = BitmapFactory.decodeByteArray(cleaned, 0, cleaned.size)
            assertNotNull(decoded)
            val bitmap = requireNotNull(decoded)
            assertEquals(16, bitmap.width)
            assertEquals(16, bitmap.height)
            bitmap.recycle()
        } finally {
            source.delete()
            destination.delete()
        }
    }

    @Test
    fun refusesToStripMetadataWhenOrientationWouldBeLost() {
        val dir = androidx.test.platform.app.InstrumentationRegistry
            .getInstrumentation()
            .targetContext.cacheDir
        val source = File.createTempFile("metadata-rotated-", ".jpg", dir)
        val destination = File.createTempFile("metadata-rotated-clean-", ".jpg", dir)
        try {
            source.writeBytes(jpegWithExif(orientation = 6))
            assertFalse(NativeMetadata.sanitizeFile(source.absolutePath, destination.absolutePath))
            assertEquals(0L, destination.length())
        } finally {
            source.delete()
            destination.delete()
        }
    }
}

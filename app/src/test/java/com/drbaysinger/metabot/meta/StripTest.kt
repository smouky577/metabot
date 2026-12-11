package com.drbaysinger.metabot.meta

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class StripTest {
    private fun seg(marker: Int, payload: ByteArray) = ByteArrayOutputStream().apply {
        write(0xFF); write(marker); write((payload.size + 2) shr 8); write((payload.size + 2) and 0xFF); write(payload)
    }.toByteArray()

    private fun s(x: String) = x.toByteArray(Charsets.ISO_8859_1)

    @Test
    fun jpegKeepsImageDropsMetadata() {
        val jfif = seg(0xE0, s("JFIF\u0000\u0001\u0002"))
        val exif = seg(0xE1, s("Exif\u0000\u0000SECRET-GPS"))
        val icc = seg(0xE2, s("ICC_PROFILE\u0000xx"))
        val iptc = seg(0xED, s("Photoshop 3.0\u0000name"))
        val com = seg(0xFE, s("comment"))
        val dqt = seg(0xDB, ByteArray(5) { 1 })
        val sos = seg(0xDA, ByteArray(4) { 2 })
        val scan = byteArrayOf(0x11, 0xFF.toByte(), 0x00, 0x22, 0xFF.toByte(), 0xD0.toByte(), 0x33)
        val eoi = byteArrayOf(0xFF.toByte(), 0xD9.toByte())
        val trailer = s("TRAILER-METADATA")
        val input = byteArrayOf(0xFF.toByte(), 0xD8.toByte()) + jfif + exif + icc + iptc + com + dqt + sos + scan + eoi + trailer
        val out = MetaWriter.stripJpeg(input)
        val expected = byteArrayOf(0xFF.toByte(), 0xD8.toByte()) + jfif + icc + dqt + sos + scan + eoi
        assertArrayEquals(expected, out)
        assertFalse(String(out, Charsets.ISO_8859_1).contains("SECRET"))
    }

    private fun pngChunk(type: String, data: ByteArray) = ByteArrayOutputStream().apply {
        val n = data.size
        write(n ushr 24); write(n ushr 16); write(n ushr 8); write(n); write(s(type)); write(data); write(ByteArray(4))
    }.toByteArray()

    @Test
    fun pngDropsText() {
        val sig = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val ihdr = pngChunk("IHDR", ByteArray(13))
        val text = pngChunk("tEXt", s("Author\u0000me"))
        val exif = pngChunk("eXIf", s("MM"))
        val idat = pngChunk("IDAT", ByteArray(10) { 7 })
        val iend = pngChunk("IEND", ByteArray(0))
        val out = MetaWriter.stripPng(sig + ihdr + text + exif + idat + iend)
        assertArrayEquals(sig + ihdr + idat + iend, out)
    }

    private fun riffChunk(fourcc: String, data: ByteArray) = ByteArrayOutputStream().apply {
        val n = data.size
        write(s(fourcc)); write(n); write(n shr 8); write(n shr 16); write(n shr 24); write(data); if (n % 2 == 1) write(0)
    }.toByteArray()

    @Test
    fun webpDropsExifAndClearsFlags() {
        val vp8x = riffChunk("VP8X", byteArrayOf((0x0C or 0x10).toByte(), 0, 0, 0, 1, 0, 0, 1, 0, 0))
        val img = riffChunk("VP8 ", ByteArray(7) { 3 })
        val exif = riffChunk("EXIF", s("MM-secret"))
        val xmp = riffChunk("XMP ", s("<x/>"))
        val body = s("WEBP") + vp8x + img + exif + xmp
        val n = body.size
        val input = s("RIFF") + byteArrayOf(n.toByte(), (n shr 8).toByte(), (n shr 16).toByte(), (n shr 24).toByte()) + body
        val out = MetaWriter.stripWebp(input)
        assertEquals(12 + vp8x.size + img.size, out.size)
        assertEquals(0x10, out[20].toInt())
        val riff = (out[4].toInt() and 0xFF) or ((out[5].toInt() and 0xFF) shl 8)
        assertEquals(out.size - 8, riff)
        assertTrue(ImageFormat.detect(out) == ImageFormat.WEBP)
    }
}

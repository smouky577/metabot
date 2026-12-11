package com.drbaysinger.metabot.meta

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer

/** Result of a change: the new file and whether it had to become a JPEG. */
class Processed(val bytes: ByteArray, val format: ImageFormat, val converted: Boolean)

object MetaWriter {

    /** Removes all metadata. Colour profile stays, so colours do not change. */
    fun strip(context: Context, bytes: ByteArray, keepOrientation: Boolean): Processed {
        val format = ImageFormat.detect(bytes)
        if (!format.writable) {
            // HEIF/AVIF and others cannot be written: decode the pixels (rotation applied) and save a clean JPEG.
            return Processed(reencodeJpeg(bytes), ImageFormat.JPEG, converted = true)
        }
        val orientation = if (keepOrientation) orientationOf(context, bytes, format) else ExifInterface.ORIENTATION_NORMAL
        var clean = when (format) {
            ImageFormat.JPEG -> stripJpeg(bytes)
            ImageFormat.PNG -> stripPng(bytes)
            else -> stripWebp(bytes)
        }
        if (orientation > ExifInterface.ORIENTATION_NORMAL) {
            clean = withExif(context, clean, format) { it.setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString()) }
        }
        return Processed(clean, format, converted = false)
    }

    /** Applies tag edits (null value = delete the tag) and an optional new GPS location. */
    fun edit(
        context: Context,
        bytes: ByteArray,
        edits: Map<String, String?>,
        location: Pair<Double, Double>?,
    ): Processed {
        val format = ImageFormat.detect(bytes)
        var data = bytes
        var outFormat = format
        var converted = false
        val copied = mutableMapOf<String, String>()
        if (!format.writable) {
            // Keep the old tags on the new JPEG, except the ones that describe the old pixels.
            val tmp = tempFile(context, bytes, format)
            try {
                val old = ExifInterface(tmp.absolutePath)
                for (tag in ExifTags.all) {
                    if (tag in ExifTags.structural || tag == ExifInterface.TAG_ORIENTATION) continue
                    old.getAttribute(tag)?.let { copied[tag] = it }
                }
            } finally {
                tmp.delete()
            }
            data = reencodeJpeg(bytes)
            outFormat = ImageFormat.JPEG
            converted = true
        }
        val result = withExif(context, data, outFormat) { exif ->
            copied.forEach { (tag, value) -> runCatching { exif.setAttribute(tag, value) } }
            edits.forEach { (tag, value) -> exif.setAttribute(tag, value) }
            location?.let { (lat, lon) -> exif.setLatLong(lat, lon) }
        }
        return Processed(result, outFormat, converted)
    }

    private fun orientationOf(context: Context, bytes: ByteArray, format: ImageFormat): Int {
        val tmp = tempFile(context, bytes, format)
        return try {
            runCatching {
                ExifInterface(tmp.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        } finally {
            tmp.delete()
        }
    }

    private fun withExif(context: Context, bytes: ByteArray, format: ImageFormat, block: (ExifInterface) -> Unit): ByteArray {
        val tmp = tempFile(context, bytes, format)
        try {
            val exif = ExifInterface(tmp.absolutePath)
            block(exif)
            exif.saveAttributes()
            return tmp.readBytes()
        } finally {
            tmp.delete()
        }
    }

    private fun reencodeJpeg(bytes: ByteArray): ByteArray {
        val source = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val pixels = info.size.width.toLong() * info.size.height
            if (pixels > 50_000_000L) decoder.setTargetSampleSize(2)
        }
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
        bitmap.recycle()
        return out.toByteArray()
    }

    // ---- JPEG: keep JFIF, ICC profile, Adobe and the image itself; drop EXIF, XMP, IPTC, comments and trailers.

    internal fun stripJpeg(b: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(b.size)
        out.write(b, 0, 2)
        var p = 2
        while (p + 1 < b.size) {
            if (b[p] != 0xFF.toByte()) throw IOException("Bad JPEG at $p")
            var q = p
            while (q < b.size && b[q] == 0xFF.toByte()) q++
            if (q >= b.size) break
            val marker = b[q].toInt() and 0xFF
            if (marker == 0xD9) {
                out.write(0xFF); out.write(0xD9)
                return out.toByteArray() // anything after the end marker is dropped
            }
            if (marker in 0xD0..0xD7 || marker == 0x01) {
                out.write(0xFF); out.write(marker)
                p = q + 1
                continue
            }
            if (q + 2 >= b.size) break
            val len = ((b[q + 1].toInt() and 0xFF) shl 8) or (b[q + 2].toInt() and 0xFF)
            val end = q + 1 + len
            if (len < 2 || end > b.size) throw IOException("Truncated JPEG")
            if (keepJpegSegment(marker, b, q + 3, len - 2)) {
                out.write(0xFF)
                out.write(b, q, end - q)
            }
            p = end
            if (marker == 0xDA) {
                // Entropy-coded data runs to the next real marker.
                var s = p
                while (s + 1 < b.size) {
                    if (b[s] == 0xFF.toByte()) {
                        val n = b[s + 1].toInt() and 0xFF
                        if (n == 0x00 || n in 0xD0..0xD7) { s += 2; continue }
                        if (n == 0xFF) { s += 1; continue }
                        break
                    }
                    s++
                }
                out.write(b, p, s - p)
                p = s
            }
        }
        return out.toByteArray()
    }

    private fun keepJpegSegment(marker: Int, b: ByteArray, off: Int, n: Int): Boolean = when (marker) {
        0xE0 -> ascii(b, off, minOf(4, n)).let { it == "JFIF" || it == "JFXX" }
        0xE2 -> ascii(b, off, minOf(11, n)) == "ICC_PROFILE"
        0xEE -> ascii(b, off, minOf(5, n)) == "Adobe"
        in 0xE1..0xEF, 0xFE -> false
        else -> true
    }

    // ---- PNG: drop text, EXIF and time chunks.

    private val pngDrop = setOf("tEXt", "zTXt", "iTXt", "eXIf", "tIME")

    internal fun stripPng(b: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(b.size)
        out.write(b, 0, 8)
        var p = 8
        while (p + 8 <= b.size) {
            val len = ((b[p].toInt() and 0xFF) shl 24) or ((b[p + 1].toInt() and 0xFF) shl 16) or
                ((b[p + 2].toInt() and 0xFF) shl 8) or (b[p + 3].toInt() and 0xFF)
            val type = ascii(b, p + 4, 4)
            val end = p + 12 + len
            if (len < 0 || end > b.size) throw IOException("Truncated PNG")
            if (type !in pngDrop) out.write(b, p, end - p)
            p = end
            if (type == "IEND") break
        }
        return out.toByteArray()
    }

    // ---- WebP: drop EXIF and XMP chunks and clear their flags.

    internal fun stripWebp(b: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(b.size)
        out.write(b, 0, 12)
        var p = 12
        while (p + 8 <= b.size) {
            val fourcc = ascii(b, p, 4)
            val size = (b[p + 4].toInt() and 0xFF) or ((b[p + 5].toInt() and 0xFF) shl 8) or
                ((b[p + 6].toInt() and 0xFF) shl 16) or ((b[p + 7].toInt() and 0xFF) shl 24)
            val end = p + 8 + size + (size and 1)
            if (size < 0 || p + 8 + size > b.size) throw IOException("Truncated WebP")
            val chunkEnd = minOf(end, b.size)
            when (fourcc) {
                "EXIF", "XMP " -> Unit
                "VP8X" -> {
                    val chunk = b.copyOfRange(p, chunkEnd)
                    chunk[8] = (chunk[8].toInt() and 0x0C.inv()).toByte()
                    out.write(chunk)
                }
                else -> out.write(b, p, chunkEnd - p)
            }
            p = end
        }
        val result = out.toByteArray()
        val riff = result.size - 8
        result[4] = riff.toByte()
        result[5] = (riff shr 8).toByte()
        result[6] = (riff shr 16).toByte()
        result[7] = (riff shr 24).toByte()
        return result
    }
}

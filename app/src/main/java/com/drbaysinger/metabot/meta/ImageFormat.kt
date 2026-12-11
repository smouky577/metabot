package com.drbaysinger.metabot.meta

/** Format by the file's own bytes, not by its name or MIME type. */
enum class ImageFormat(val label: String, val ext: String, val mime: String, val writable: Boolean) {
    JPEG("JPEG", "jpg", "image/jpeg", true),
    PNG("PNG", "png", "image/png", true),
    WEBP("WebP", "webp", "image/webp", true),
    HEIF("HEIF/AVIF", "heic", "image/heif", false),
    OTHER("?", "img", "image/*", false);

    companion object {
        fun detect(b: ByteArray): ImageFormat = when {
            b.size > 3 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() -> JPEG
            b.size > 8 && b[0] == 0x89.toByte() && ascii(b, 1, 3) == "PNG" -> PNG
            b.size > 12 && ascii(b, 0, 4) == "RIFF" && ascii(b, 8, 4) == "WEBP" -> WEBP
            b.size > 12 && ascii(b, 4, 4) == "ftyp" -> HEIF
            else -> OTHER
        }
    }
}

internal fun ascii(b: ByteArray, off: Int, len: Int): String =
    if (off + len > b.size) "" else String(b, off, len, Charsets.ISO_8859_1)

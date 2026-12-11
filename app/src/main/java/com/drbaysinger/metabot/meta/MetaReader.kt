package com.drbaysinger.metabot.meta

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.lang.reflect.Modifier

enum class Group { CAMERA, DATE, GPS, AUTHOR, IPTC, IMAGE, OTHER }

data class MetaTag(
    val tag: String,
    val value: String,
    val group: Group,
    val binary: Boolean,
    val byteCount: Int,
)

data class PhotoInfo(
    val format: ImageFormat,
    val fileSize: Long,
    val width: Int,
    val height: Int,
    val tags: List<MetaTag>,
    val latLong: DoubleArray?,
    val preview: Bitmap?,
)

object ExifTags {
    /** Every tag name ExifInterface knows, read from its TAG_ constants. */
    val all: List<String> by lazy {
        ExifInterface::class.java.fields
            .filter { Modifier.isStatic(it.modifiers) && it.type == String::class.java && it.name.startsWith("TAG_") }
            .filter { it.name != "TAG_ISO_SPEED_RATINGS" } // same value as PhotographicSensitivity
            .mapNotNull { runCatching { it.get(null) as String }.getOrNull() }
            .distinct()
    }

    val gps: List<String> get() = all.filter { it.startsWith("GPS") }

    private val camera = setOf(
        "Make", "Model", "LensMake", "LensModel", "LensSpecification", "LensSerialNumber", "BodySerialNumber",
        "CameraOwnerName", "FNumber", "ApertureValue", "MaxApertureValue", "ExposureTime", "ShutterSpeedValue",
        "PhotographicSensitivity", "SensitivityType", "ExposureProgram", "ExposureMode", "ExposureBiasValue",
        "ExposureIndex", "MeteringMode", "Flash", "FlashEnergy", "FocalLength", "FocalLengthIn35mmFilm",
        "WhiteBalance", "LightSource", "SceneCaptureType", "SceneType", "DigitalZoomRatio", "BrightnessValue",
        "Contrast", "Saturation", "Sharpness", "SubjectDistance", "SubjectDistanceRange", "SensingMethod",
        "GainControl", "RecommendedExposureIndex", "StandardOutputSensitivity", "MakerNote",
    )
    private val author = setOf(
        "Artist", "Copyright", "ImageDescription", "UserComment", "Software", "ImageUniqueID", "Xmp",
    )
    private val image = setOf(
        "ImageWidth", "ImageLength", "PixelXDimension", "PixelYDimension", "Orientation", "XResolution",
        "YResolution", "ResolutionUnit", "ColorSpace", "Compression", "BitsPerSample", "SamplesPerPixel",
        "PhotometricInterpretation", "YCbCrPositioning", "YCbCrSubSampling", "ComponentsConfiguration",
        "CompressedBitsPerPixel", "Gamma", "WhitePoint", "PrimaryChromaticities", "ExifVersion", "FlashpixVersion",
        "NewSubfileType", "SubfileType", "ThumbnailImageLength", "ThumbnailImageWidth", "ThumbnailOrientation",
    )

    /** Tags that describe how the picture is stored: editing them would break it. */
    val structural = setOf(
        "ImageWidth", "ImageLength", "PixelXDimension", "PixelYDimension", "Compression", "BitsPerSample",
        "SamplesPerPixel", "PhotometricInterpretation", "StripOffsets", "StripByteCounts", "RowsPerStrip",
        "JPEGInterchangeFormat", "JPEGInterchangeFormatLength", "PlanarConfiguration", "YCbCrSubSampling",
        "ThumbnailImageLength", "ThumbnailImageWidth", "NewSubfileType", "SubfileType",
    )

    fun group(tag: String): Group = when {
        tag.startsWith(Iptc.PREFIX) -> Group.IPTC
        tag.startsWith("GPS") -> Group.GPS
        tag.contains("DateTime") || tag.startsWith("SubSec") || tag.startsWith("OffsetTime") -> Group.DATE
        tag in camera -> Group.CAMERA
        tag in author -> Group.AUTHOR
        tag in image -> Group.IMAGE
        else -> Group.OTHER
    }

    fun isDate(tag: String) = tag.startsWith("DateTime") || tag == "GPSDateStamp"
}

object MetaReader {
    fun read(context: Context, bytes: ByteArray): PhotoInfo {
        val format = ImageFormat.detect(bytes)
        val tmp = tempFile(context, bytes, format)
        try {
            val exif = runCatching { ExifInterface(tmp.absolutePath) }.getOrNull()
            val tags = mutableListOf<MetaTag>()
            if (exif != null) {
                for (tag in ExifTags.all) {
                    val raw = runCatching { exif.getAttribute(tag) }.getOrNull() ?: continue
                    val count = runCatching { exif.getAttributeBytes(tag)?.size }.getOrNull() ?: raw.length
                    val binary = raw.any { it.code < 0x20 && it != '\n' && it != '\r' && it != '\t' }
                    tags += MetaTag(tag, raw.trimEnd('\u0000', ' '), ExifTags.group(tag), binary, count)
                }
            }
            runCatching { Iptc.read(bytes) }.getOrDefault(emptyList()).forEach { (tag, value) ->
                tags += MetaTag(tag, value, Group.IPTC, false, value.length)
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            return PhotoInfo(
                format = format,
                fileSize = bytes.size.toLong(),
                width = bounds.outWidth,
                height = bounds.outHeight,
                tags = tags.sortedWith(compareBy<MetaTag>({ it.group.ordinal }).thenBy { if (it.group == Group.IPTC) "" else it.tag }),
                latLong = exif?.latLong,
                preview = decodePreview(bytes, 1280, exif),
            )
        } finally {
            tmp.delete()
        }
    }

    fun thumbnail(bytes: ByteArray, size: Int): Bitmap? = decodePreview(bytes, size, null)

    private fun decodePreview(bytes: ByteArray, maxSide: Int, exif: ExifInterface?): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxSide || bounds.outHeight / (sample * 2) >= maxSide) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        val e = exif ?: runCatching { ExifInterface(bytes.inputStream()) }.getOrNull()
        val degrees = e?.rotationDegrees ?: 0
        val flipped = e?.isFlipped ?: false
        if (degrees == 0 && !flipped) bmp
        else {
            val m = Matrix().apply {
                if (flipped) postScale(-1f, 1f)
                postRotate(degrees.toFloat())
            }
            Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
    }.getOrNull()
}

internal fun tempFile(context: Context, bytes: ByteArray, format: ImageFormat): File {
    val f = File.createTempFile("meta", ".${format.ext}", context.cacheDir)
    f.writeBytes(bytes)
    return f
}

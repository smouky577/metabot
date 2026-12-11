package com.drbaysinger.metabot.meta

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/** Reads IPTC-IIM fields from a JPEG's Photoshop (APP13) block. Read only. */
object Iptc {
    const val PREFIX = "IPTC:"

    private val names = mapOf(
        0 to "RecordVersion", 3 to "ObjectType", 4 to "ObjectAttribute", 5 to "ObjectName", 7 to "EditStatus",
        10 to "Urgency", 12 to "SubjectReference", 15 to "Category", 20 to "SupplementalCategories",
        22 to "FixtureIdentifier", 25 to "Keywords", 26 to "ContentLocationCode", 27 to "ContentLocationName",
        30 to "ReleaseDate", 35 to "ReleaseTime", 37 to "ExpirationDate", 38 to "ExpirationTime",
        40 to "SpecialInstructions", 45 to "ReferenceService", 47 to "ReferenceDate", 50 to "ReferenceNumber",
        55 to "DateCreated", 60 to "TimeCreated", 62 to "DigitalCreationDate", 63 to "DigitalCreationTime",
        65 to "OriginatingProgram", 70 to "ProgramVersion", 75 to "ObjectCycle", 80 to "By-line",
        85 to "By-lineTitle", 90 to "City", 92 to "Sub-location", 95 to "Province-State",
        100 to "Country-PrimaryLocationCode", 101 to "Country-PrimaryLocationName",
        103 to "OriginalTransmissionReference", 105 to "Headline", 110 to "Credit", 115 to "Source",
        116 to "CopyrightNotice", 118 to "Contact", 120 to "Caption-Abstract", 121 to "LocalCaption",
        122 to "Writer-Editor", 130 to "ImageType", 131 to "ImageOrientation", 135 to "LanguageIdentifier",
        184 to "JobID", 187 to "MasterDocumentID", 188 to "ShortDocumentID", 189 to "UniqueDocumentID",
        221 to "Prefs", 225 to "ClassifyState", 228 to "SimilarityIndex", 230 to "DocumentNotes",
        231 to "DocumentHistory", 232 to "ExifCameraInfo",
    )

    /** Fields in reading order; repeated fields (e.g. Keywords) are joined with "; ". */
    fun read(b: ByteArray): List<Pair<String, String>> {
        if (ImageFormat.detect(b) != ImageFormat.JPEG) return emptyList()
        val fields = LinkedHashMap<String, MutableList<String>>()
        for (block in photoshopIptcBlocks(b)) parseIim(block, fields)
        return fields.map { (k, v) -> PREFIX + k to v.joinToString("; ") }
    }

    private fun photoshopIptcBlocks(b: ByteArray): List<ByteArray> {
        val result = mutableListOf<ByteArray>()
        var p = 2
        while (p + 4 < b.size && b[p] == 0xFF.toByte()) {
            val marker = b[p + 1].toInt() and 0xFF
            if (marker == 0xDA || marker == 0xD9) break
            if (marker in 0xD0..0xD7 || marker == 0x01 || marker == 0xFF) { p += if (marker == 0xFF) 1 else 2; continue }
            val len = u16(b, p + 2)
            val start = p + 4
            val end = p + 2 + len
            if (len < 2 || end > b.size) break
            if (marker == 0xED && ascii(b, start, 14) == "Photoshop 3.0\u0000") resources(b, start + 14, end, result)
            p = end
        }
        return result
    }

    /** Photoshop image resources: "8BIM", id, Pascal name (padded to even), size, data (padded to even). */
    private fun resources(b: ByteArray, from: Int, to: Int, out: MutableList<ByteArray>) {
        var p = from
        while (p + 12 <= to && ascii(b, p, 4) == "8BIM") {
            val id = u16(b, p + 4)
            val nameLen = b[p + 6].toInt() and 0xFF
            var q = p + 6 + 1 + nameLen
            if ((1 + nameLen) % 2 == 1) q++
            if (q + 4 > to) return
            val size = ((b[q].toInt() and 0xFF) shl 24) or ((b[q + 1].toInt() and 0xFF) shl 16) or
                ((b[q + 2].toInt() and 0xFF) shl 8) or (b[q + 3].toInt() and 0xFF)
            val data = q + 4
            if (size < 0 || data + size > to) return
            if (id == 0x0404) out += b.copyOfRange(data, data + size)
            p = data + size + (size and 1)
        }
    }

    private fun parseIim(d: ByteArray, out: MutableMap<String, MutableList<String>>) {
        var p = 0
        var utf8 = true
        while (p + 5 <= d.size && d[p] == 0x1C.toByte()) {
            val record = d[p + 1].toInt() and 0xFF
            val dataset = d[p + 2].toInt() and 0xFF
            var len = u16(d, p + 3)
            var start = p + 5
            if (len and 0x8000 != 0) { // extended length
                val n = len and 0x7FFF
                if (n > 4 || start + n > d.size) return
                len = 0
                repeat(n) { len = (len shl 8) or (d[start + it].toInt() and 0xFF) }
                start += n
            }
            if (len < 0 || start + len > d.size) return
            val bytes = d.copyOfRange(start, start + len)
            if (record == 1 && dataset == 90) {
                utf8 = bytes.contentEquals(byteArrayOf(0x1B, 0x25, 0x47))
            } else if (record == 2) {
                val name = names[dataset] ?: "2:$dataset"
                val value = decode(bytes, utf8).trim('\u0000', ' ')
                if (value.isNotEmpty()) out.getOrPut(name) { mutableListOf() } += value
            }
            p = start + len
        }
    }

    private fun decode(bytes: ByteArray, utf8Declared: Boolean): String {
        val strict = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
        val asUtf8 = runCatching { strict.decode(ByteBuffer.wrap(bytes)).toString() }.getOrNull()
        return asUtf8 ?: String(bytes, if (utf8Declared) Charsets.UTF_8 else charset("windows-1251"))
    }

    private fun u16(b: ByteArray, p: Int) = ((b[p].toInt() and 0xFF) shl 8) or (b[p + 1].toInt() and 0xFF)
}

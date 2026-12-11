package com.drbaysinger.metabot.meta

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream

class IptcTest {
    private fun ds(record: Int, dataset: Int, value: ByteArray) = ByteArrayOutputStream().apply {
        write(0x1C); write(record); write(dataset); write(value.size shr 8); write(value.size and 0xFF); write(value)
    }.toByteArray()

    @Test
    fun readsPhotoshopIptc() {
        val iim = ds(1, 90, byteArrayOf(0x1B, 0x25, 0x47)) +
            ds(2, 80, "Иван".toByteArray()) +
            ds(2, 90, "София".toByteArray()) +
            ds(2, 25, "a".toByteArray()) + ds(2, 25, "b".toByteArray()) +
            ds(2, 103, "FBMD0123".toByteArray())
        val res = ByteArrayOutputStream().apply {
            write("8BIM".toByteArray()); write(0x04); write(0x04); write(0); write(0) // id 0x0404, empty name padded
            val n = iim.size
            write(n ushr 24); write(n ushr 16); write(n ushr 8); write(n); write(iim); if (n % 2 == 1) write(0)
        }.toByteArray()
        val payload = "Photoshop 3.0\u0000".toByteArray(Charsets.ISO_8859_1) + res
        val app13 = byteArrayOf(0xFF.toByte(), 0xED.toByte(), ((payload.size + 2) shr 8).toByte(), ((payload.size + 2) and 0xFF).toByte()) + payload
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte()) + app13 + byteArrayOf(0xFF.toByte(), 0xD9.toByte())
        val fields = Iptc.read(jpeg).toMap()
        assertEquals("Иван", fields["IPTC:By-line"])
        assertEquals("София", fields["IPTC:City"])
        assertEquals("a; b", fields["IPTC:Keywords"])
        assertEquals("FBMD0123", fields["IPTC:OriginalTransmissionReference"])
    }
}

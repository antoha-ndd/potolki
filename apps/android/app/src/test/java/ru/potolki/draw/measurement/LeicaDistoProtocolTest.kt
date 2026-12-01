package ru.potolki.draw.measurement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LeicaDistoProtocolTest {
    @Test
    fun `composite frame accepts only metric length and validates distance`() {
        val payload = java.nio.ByteBuffer.allocate(20).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        payload.putFloat(0, 3.25f).putFloat(4, -0.5f).putShort(12, 9)
        assertEquals(3250.0, requireNotNull(LeicaDistoProtocol.parseBasicDistanceMillimeters(payload.array())), 0.0)
        assertNull(LeicaDistoProtocol.parseBasicDistanceMillimeters(payload.array().copyOf(19)))
        payload.putShort(12, 10)
        assertNull(LeicaDistoProtocol.parseBasicDistanceMillimeters(payload.array()))
        payload.putShort(12, 9).putFloat(0, Float.NaN)
        assertNull(LeicaDistoProtocol.parseBasicDistanceMillimeters(payload.array()))
    }

    @Test
    fun `decodes a little endian reading in meters to millimeters`() {
        val payload = byteArrayOf(0x00, 0x00, 0x50, 0x40) // 3.25 m
        assertEquals(3_250.0, requireNotNull(LeicaDistoProtocol.parseDistanceMillimeters(payload)), 0.0)
    }

    @Test
    fun `preserves fractional millimeters`() {
        val payload = byteArrayOf(0x00, 0x00, 0x80.toByte(), 0x3E) // 0.25 m
        val fraction = byteArrayOf(0x00, 0x00, 0x80.toByte(), 0x3A) // 1/1024 m
        assertEquals(250.0, requireNotNull(LeicaDistoProtocol.parseDistanceMillimeters(payload)), 0.0)
        assertEquals(0.9765625, requireNotNull(LeicaDistoProtocol.parseDistanceMillimeters(fraction)), 0.0)
    }

    @Test
    fun `rejects payloads whose length is not four bytes`() {
        for (size in listOf(0, 2, 3, 5, 20)) {
            assertNull(LeicaDistoProtocol.parseDistanceMillimeters(ByteArray(size)))
        }
    }

    @Test
    fun `rejects values unusable as a positive distance`() {
        for (bits in listOf(0, Int.MIN_VALUE, 0xBF800000.toInt(), 0x7F800000, 0xFF800000.toInt(), 0x7FC00000, 1)) {
            val payload = ByteArray(4) { index -> (bits ushr (index * 8)).toByte() }
            assertNull(LeicaDistoProtocol.parseDistanceMillimeters(payload))
        }
    }
}

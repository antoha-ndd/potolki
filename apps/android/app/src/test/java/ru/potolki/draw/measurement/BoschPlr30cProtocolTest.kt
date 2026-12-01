package ru.potolki.draw.measurement

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BoschPlr30cProtocolTest {
    @Test
    fun `builds the documented AutoSync request`() {
        assertArrayEquals(bytes("c0 55 02 01 00 1a"), BoschPlr30cProtocol.enableAutoSyncCommand())
    }

    @Test
    fun `accepts successful replies and recognizes error statuses`() {
        for (frame in listOf("00 00 82", "20 00 58", "00 10 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 7e")) {
            assertEquals(frame, true, BoschPlr30cProtocol.parseAutoSyncResponse(bytes(frame)))
        }
        for (frame in listOf("10 00 3c", "08 00 0e", "06 00 34", "00 10 fe 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 24")) {
            assertEquals(frame, false, BoschPlr30cProtocol.parseAutoSyncResponse(bytes(frame)))
        }
    }

    @Test
    fun `rejects corrupt or unrelated application replies`() {
        for (frame in listOf("", "00 82", "00 00 83", "00 10 82", "40 00 90", "00 04 00 00 00 00 5c")) {
            assertNull(frame, BoschPlr30cProtocol.parseAutoSyncResponse(bytes(frame)))
        }
        assertNull(BoschPlr30cProtocol.parseAutoSyncResponse(bytes(frontDistance)))
    }

    @Test
    fun `decodes front and rear references and preserves fractions of millimeters`() {
        assertDistance(3_250.0, frontDistance)
        assertDistance(1_125.48828125, "c0 55 10 06 00 34 12 00 10 90 3f 00 00 00 00 00 00 00 00 48")
    }

    @Test
    fun `display settings and device warnings do not change a completed result`() {
        assertDistance(3_250.0, "c0 55 10 06 08 34 12 00 00 50 40 00 00 00 00 00 00 00 00 4c")
        assertDistance(3_250.0, "c0 55 10 06 06 34 12 00 00 50 40 00 00 00 00 00 00 00 00 58")
    }

    @Test
    fun `rejects active laser, continuous, area, mode change and error events`() {
        val frames = listOf(
            "c0 55 10 06 01 34 12 00 00 50 40 00 00 00 00 00 00 00 00 52", // Laser on.
            "c0 55 10 0a 00 34 12 00 00 50 40 00 00 00 00 00 00 00 00 1e", // Continuous.
            "c0 55 10 12 00 34 12 00 00 50 40 00 00 00 00 00 00 00 00 2e", // Area.
            "c0 55 10 f2 00 34 12 00 00 50 40 00 00 00 00 00 00 00 00 48", // Mode change.
            "c0 55 10 fe 00 34 12 00 00 50 40 00 00 00 00 00 00 00 00 50", // Error.
        )
        for (frame in frames) assertNull(frame, BoschPlr30cProtocol.parseDistanceMillimeters(bytes(frame)))
    }

    @Test
    fun `rejects invalid distance floats even with valid frame CRC`() {
        val frames = listOf(
            "c0 55 10 06 00 34 12 00 00 c0 7f 00 00 00 00 00 00 00 00 1e", // NaN.
            "c0 55 10 06 00 34 12 00 00 80 7f 00 00 00 00 00 00 00 00 04", // Infinity.
            "c0 55 10 06 00 34 12 00 00 80 bf 00 00 00 00 00 00 00 00 9a", // Negative.
            "c0 55 10 06 00 34 12 01 00 00 00 00 00 00 00 00 00 00 00 6e", // Subnormal.
        )
        for (frame in frames) assertNull(frame, BoschPlr30cProtocol.parseDistanceMillimeters(bytes(frame)))
    }

    @Test
    fun `rejects a corrupted checksum, changed header or incorrect length`() {
        val frame = bytes(frontDistance)
        for (index in listOf(0, 1, 2, 7, frame.lastIndex)) {
            val corrupted = frame.copyOf().apply { this[index] = (this[index].toInt() xor 1).toByte() }
            assertNull(BoschPlr30cProtocol.parseDistanceMillimeters(corrupted))
        }
        assertNull(BoschPlr30cProtocol.parseDistanceMillimeters(frame.copyOf(19)))
        assertNull(BoschPlr30cProtocol.parseDistanceMillimeters(frame.copyOf(21)))
    }

    private fun assertDistance(expected: Double, frame: String) {
        assertEquals(expected, requireNotNull(BoschPlr30cProtocol.parseDistanceMillimeters(bytes(frame))), 0.0)
    }

    private fun bytes(hex: String): ByteArray = hex.split(' ').filter(String::isNotEmpty)
        .map { it.toInt(16).toByte() }.toByteArray()

    private val frontDistance = "c0 55 10 04 00 34 12 00 00 50 40 00 00 00 00 00 00 00 00 02"
}

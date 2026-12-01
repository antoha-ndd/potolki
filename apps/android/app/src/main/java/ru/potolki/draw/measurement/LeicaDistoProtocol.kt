package ru.potolki.draw.measurement

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

/** Leica DISTO BLE scalar distance characteristic, as exposed by the Bluetooth Smart D2. */
object LeicaDistoProtocol {
    val SERVICE_UUID: UUID = UUID.fromString("3ab10100-f831-4395-b29d-570977d5bf94")
    val DISTANCE_CHARACTERISTIC_UUID: UUID = UUID.fromString("3ab10101-f831-4395-b29d-570977d5bf94")
    val BASIC_MEASUREMENT_UUID: UUID = UUID.fromString("3ab1010d-f831-4395-b29d-570977d5bf94")
    val CLIENT_CHARACTERISTIC_CONFIGURATION_UUID: UUID =
        UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    /**
     * Decodes an update from [DISTANCE_CHARACTERISTIC_UUID] in metric single-distance mode.
     * The wire value is a four-byte IEEE 754 little-endian float in meters.
     */
    fun parseDistanceMillimeters(payload: ByteArray): Double? {
        if (payload.size != Float.SIZE_BYTES) return null
        return millimeters(ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN).float)
    }

    /** Composite BLE frame: distance, two angles, three unit codes, status. */
    fun parseBasicDistanceMillimeters(payload: ByteArray): Double? {
        if (payload.size != 20) return null
        val frame = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        if (frame.getShort(12).toInt() != 9) return null // Metres, single distance.
        return millimeters(frame.getFloat(0))
    }

    private fun millimeters(meters: Float): Double? {
        if (!meters.isFinite() || meters < java.lang.Float.MIN_NORMAL) return null

        return meters.toDouble() * 1_000.0
    }
}

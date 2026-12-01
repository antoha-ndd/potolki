package ru.potolki.draw.measurement

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

/** Bosch MT connectivity 1.2.9 and LRF command set 2.5.0, command 85 (Exchange data container). */
object BoschPlr30cProtocol {
    val SERVICE_UUID: UUID = UUID.fromString("00005301-0000-0041-5253-534f46540000")
    val NOTIFY_CHARACTERISTIC_UUID: UUID = UUID.fromString("00004301-0000-0041-5253-534f46540000")
    val WRITE_CHARACTERISTIC_UUID: UUID = NOTIFY_CHARACTERISTIC_UUID
    val CLIENT_CHARACTERISTIC_CONFIGURATION_UUID: UUID =
        UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    private const val LONG_REQUEST_MODE = 0xc0
    private const val EXCHANGE_DATA_CONTAINER = 0x55
    private const val CONTAINER_SIZE = 16
    private const val SINGLE_DISTANCE_MODE = 1
    private const val ERROR_MESSAGE_MODE = 63
    private const val LASER_ON = 0x01
    private const val RESPONSE_ERROR_MASK = 0x1f // Communication status, hardware error, device not ready.

    /** Command 85, with AutoSync enabled and no remote-control action. */
    fun enableAutoSyncCommand(): ByteArray {
        val frame = byteArrayOf(LONG_REQUEST_MODE.toByte(), EXCHANGE_DATA_CONTAINER.toByte(), 2, 1, 0, 0)
        frame[frame.lastIndex] = crc8(frame).toByte()
        return frame
    }

    /**
     * Checks the device-level reply after the AutoSync write. Long replies have no command ID,
     * so only call this for AutoSync while that request is outstanding. Returns null for an
     * unrelated or malformed frame, true for success, and false for a device/protocol error.
     */
    fun parseAutoSyncResponse(payload: ByteArray): Boolean? {
        if (payload.size < 3) return null
        val status = payload.unsigned(0)
        if (status and 0xc0 != 0) return null // Long replies have frame-type bits 00.
        val dataSize = payload.unsigned(1)
        if (dataSize != 0 && dataSize != CONTAINER_SIZE) return null
        if (payload.size != dataSize + 3 || payload.unsigned(payload.lastIndex) != crc8(payload)) return null
        if (status and RESPONSE_ERROR_MASK != 0) return false
        return dataSize == 0 || deviceMode(payload, 2) != ERROR_MESSAGE_MODE
    }

    /** Decodes a completed single-distance event for use as one dimension in the editor. */
    fun parseDistanceMillimeters(payload: ByteArray): Double? {
        if (payload.size != CONTAINER_SIZE + 4 ||
            payload.unsigned(0) != LONG_REQUEST_MODE ||
            payload.unsigned(1) != EXCHANGE_DATA_CONTAINER ||
            payload.unsigned(2) != CONTAINER_SIZE ||
            payload.unsigned(payload.lastIndex) != crc8(payload)
        ) return null

        if (deviceMode(payload, 3) != SINGLE_DISTANCE_MODE || payload.unsigned(4) and LASER_ON != 0) return null

        // The display-units flag in DevStatus does not change the Result field's wire unit (m).
        val meters = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN).getFloat(7)
        if (!meters.isFinite() || meters < java.lang.Float.MIN_NORMAL) return null
        return meters.toDouble() * 1_000.0
    }

    private fun deviceMode(frame: ByteArray, index: Int): Int = frame.unsigned(index) ushr 2

    private fun ByteArray.unsigned(index: Int): Int = this[index].toInt() and 0xff

    // MT CRC-8, polynomial 0xA6 and initial value 0xAA, with no bit reflection or final XOR.
    private fun crc8(frame: ByteArray): Int {
        var crc = 0xaa
        for (index in 0 until frame.lastIndex) {
            crc = crc xor frame.unsigned(index)
            repeat(8) {
                val polynomial = if (crc and 0x80 != 0) 0xa6 else 0
                crc = ((crc shl 1) and 0xff) xor polynomial
            }
        }
        return crc
    }
}

package com.arounre.controlay.data.serialization

import com.arounre.controlay.data.model.BatteryState
import com.arounre.controlay.data.model.ControllerState

/**
 * Responsible for mapping domain payload models into optimized UDP byte arrays.
 * State buffers are reused internally to guarantee zero memory allocations during hot loops.
 */
class RelaySerializer {

    private val stateBuffer = ByteArray(PacketConfig.PACKET_SIZE_STATE_BYTES)
    private val batteryBuffer = ByteArray(PacketConfig.PACKET_SIZE_BATTERY_BYTES)

    fun serializeState(state: ControllerState): ByteArray {
        val out = stateBuffer

        out[0] = PacketConfig.PACKET_TYPE_STATE
        out[1] = state.slotId.toByte()

        val b = state.buttonsMask
        out[2] = (b and 0xFF).toByte()
        out[3] = (b ushr 8).toByte()

        out[4] = quantizeTrigger(state.leftTrigger)
        out[5] = quantizeTrigger(state.rightTrigger)

        writeShortLe(out, 6, quantizeJoystick(state.stickX))
        writeShortLe(out, 8, quantizeJoystick(-state.stickY))
        writeShortLe(out, 10, quantizeJoystick(state.stickZ))
        writeShortLe(out, 12, quantizeJoystick(-state.stickRZ))

        return out
    }

    fun serializeBattery(state: BatteryState): ByteArray {
        val out = batteryBuffer

        out[0] = PacketConfig.PACKET_TYPE_BATTERY
        out[1] = state.slotId.toByte()
        out[2] = (state.controllerLevel and 0xFF).toByte()
        out[3] = (state.phoneLevel and 0xFF).toByte()

        return out
    }

    private fun writeShortLe(array: ByteArray, index: Int, value: Short) {
        val v = value.toInt()
        array[index] = (v and 0xFF).toByte()
        array[index + 1] = (v ushr 8).toByte()
    }

    private fun quantizeTrigger(value: Float): Byte {
        if (value <= 0f) return 0
        if (value >= 1f) return -1
        return (value * 255f).toInt().toByte()
    }

    private fun quantizeJoystick(value: Float): Short {
        if (value == 0f) return 0
        val v = if (value > 1f) 1f else if (value < -1f) -1f else value
        val m = if (v >= 0f) 32767f else 32768f
        return (v * m).toInt().toShort()
    }
}
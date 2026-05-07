package com.arounre.controlay.data.serialization

/**
 * Defines the structure and bit allocation for the UDP data packet.
 * Centralizing this configuration makes it easier to manage and update the packet format.
 */
object PacketConfig {
    const val PACKET_TYPE_STATE: Byte = 0x01
    const val PACKET_TYPE_BATTERY: Byte = 0x02

    // Layout: Type (1), SlotId (1), Buttons (2), Triggers (2), Joysticks (8)
    const val PACKET_SIZE_STATE_BYTES = 14

    // Layout: Type (1), SlotId (1), ControllerBattery (1), PhoneBattery (1)
    const val PACKET_SIZE_BATTERY_BYTES = 4
}
package com.arounre.controlay.data.model

/**
 * A snapshot of the controller's current state.
 */
data class ControllerState(
    val slotId: Int = 0,
    val buttonsMask: Int = 0,
    val leftTrigger: Float = 0f,
    val rightTrigger: Float = 0f,
    val stickX: Float = 0f,
    val stickY: Float = 0f,
    val stickZ: Float = 0f,
    val stickRZ: Float = 0f
)

/**
 * The current battery levels of the active devices.
 */
data class BatteryState(
    val slotId: Int = 0,
    val controllerLevel: Int = -1,
    val phoneLevel: Int = -1
)
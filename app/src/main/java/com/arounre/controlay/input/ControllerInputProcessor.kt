package com.arounre.controlay.input

import android.util.Log
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.arounre.controlay.data.model.ControllerState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

val DPAD_UP_MAPPED_KC = KeyEvent.getMaxKeyCode() + 1
val DPAD_DOWN_MAPPED_KC = KeyEvent.getMaxKeyCode() + 2
val DPAD_LEFT_MAPPED_KC = KeyEvent.getMaxKeyCode() + 3
val DPAD_RIGHT_MAPPED_KC = KeyEvent.getMaxKeyCode() + 4

private const val ANALOG_DEADZONE = 0.05f
private const val GHOST_STICK_THRESHOLD = 0.4f
private const val TRIGGER_ENGAGE_THRESHOLD = 0.1f

enum class DeviceHalf { LEFT, RIGHT, FULL }

data class SlotDevice(val id: Int, val halfType: DeviceHalf, val name: String)

class ControllerInputProcessor {
    private val TAG = "InputProcessor"

    class PhysicalDeviceState(val deviceId: Int, val name: String) {
        var buttonsMask: Int = 0
        var axisX: Float = 0f
        var axisY: Float = 0f
        var axisZ: Float = 0f
        var axisRZ: Float = 0f
        var axisLTrigger: Float = 0f
        var axisRTrigger: Float = 0f
        var axisBrake: Float = 0f
        var axisGas: Float = 0f
        var rawAxisX: Float = 0f
        var rawAxisY: Float = 0f
        var hasAnalogL2 = false
        var hasAnalogR2 = false
        var halfType: DeviceHalf = DeviceHalf.FULL
        var needsStickRemap = false
    }

    private val physicalStates = mutableMapOf<Int, PhysicalDeviceState>()
    private val deviceToSlotMap = mutableMapOf<Int, Int>()

    private val _playerStates = MutableStateFlow<Map<Int, ControllerState>>(emptyMap())
    val playerStates = _playerStates.asStateFlow()

    private val AXES_TO_CHECK = intArrayOf(
        MotionEvent.AXIS_X, MotionEvent.AXIS_Y,
        MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ,
        MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_RTRIGGER,
        MotionEvent.AXIS_GAS, MotionEvent.AXIS_BRAKE
    )

    fun retainDevices(activeDeviceIds: List<Int>) {
        val changedSlots = mutableSetOf<Int>()

        val removed = physicalStates.keys - activeDeviceIds.toSet()
        for (id in removed) {
            physicalStates.remove(id)
            val slotId = deviceToSlotMap.remove(id)
            if (slotId != null) changedSlots.add(slotId)
            Log.d(TAG, "Removed device $id")
        }

        for (id in activeDeviceIds) {
            if (!physicalStates.containsKey(id)) {
                val slotId = registerNewDevice(id)
                changedSlots.add(slotId)
            }
        }

        changedSlots.forEach { updatePlayerStateForSlot(it) }
    }

    private fun registerNewDevice(deviceId: Int): Int {
        val device = InputDevice.getDevice(deviceId)
        val rawName = device?.name ?: "Unknown Controller"
        val lowerName = rawName.lowercase()

        val state = PhysicalDeviceState(deviceId, rawName)

        state.halfType = when {
            lowerName.contains("(l)") || lowerName.contains("left") -> DeviceHalf.LEFT
            lowerName.contains("(r)") || lowerName.contains("right") -> DeviceHalf.RIGHT
            else -> DeviceHalf.FULL
        }

        val hasZ = device?.getMotionRange(MotionEvent.AXIS_Z) != null
        state.needsStickRemap = state.halfType == DeviceHalf.RIGHT && !hasZ

        physicalStates[deviceId] = state
        val slotId = findAvailableSlotFor(state.halfType)
        deviceToSlotMap[deviceId] = slotId

        Log.d(TAG, "Assigned device $deviceId (${state.halfType}) to Slot $slotId")
        return slotId
    }

    private fun findAvailableSlotFor(halfType: DeviceHalf): Int {
        val slotOccupants = deviceToSlotMap.entries
            .groupBy({ it.value }, { physicalStates[it.key]?.halfType ?: DeviceHalf.FULL })

        if (halfType == DeviceHalf.LEFT) {
            val pairable = slotOccupants.entries.firstOrNull { (_, types) ->
                types.contains(DeviceHalf.RIGHT) && !types.contains(DeviceHalf.LEFT) && !types.contains(DeviceHalf.FULL)
            }
            if (pairable != null) return pairable.key
        } else if (halfType == DeviceHalf.RIGHT) {
            val pairable = slotOccupants.entries.firstOrNull { (_, types) ->
                types.contains(DeviceHalf.LEFT) && !types.contains(DeviceHalf.RIGHT) && !types.contains(DeviceHalf.FULL)
            }
            if (pairable != null) return pairable.key
        }

        var nextSlot = 0
        while (slotOccupants.containsKey(nextSlot)) nextSlot++
        return nextSlot
    }

    fun getDevicesForSlot(slot: Int): List<SlotDevice> {
        return deviceToSlotMap.filterValues { it == slot }
            .mapNotNull { (id, _) ->
                physicalStates[id]?.let { SlotDevice(id, it.halfType, it.name) }
            }
    }

    fun processKeyEvent(event: KeyEvent): Boolean {
        if (!isControllerSource(event.source)) return false
        val state = physicalStates[event.deviceId] ?: return false
        val slotId = deviceToSlotMap[event.deviceId] ?: return false
        val isPressed = event.action == KeyEvent.ACTION_DOWN

        if (handleDigitalTriggerFallback(state, event.keyCode, isPressed, slotId)) return true

        if (isGhostDpadEvent(event.keyCode, state.rawAxisX, state.rawAxisY)) {
            return true
        }

        val mappedKeyCode = mapDpadKeyCode(event.keyCode)
        if (updateButtonMask(state, mappedKeyCode, isPressed)) {
            updatePlayerStateForSlot(slotId)
        }
        return true
    }

    fun processMotionEvent(event: MotionEvent): Boolean {
        if (!isControllerSource(event.source)) return false
        if (event.action != MotionEvent.ACTION_MOVE) return false

        val state = physicalStates[event.deviceId] ?: return false
        val slotId = deviceToSlotMap[event.deviceId] ?: return false
        var stateChanged = false

        state.rawAxisX = event.getAxisValue(MotionEvent.AXIS_X)
        state.rawAxisY = event.getAxisValue(MotionEvent.AXIS_Y)

        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        if (updateButtonMask(state, DPAD_LEFT_MAPPED_KC, hatX < -0.5f)) stateChanged = true
        if (updateButtonMask(state, DPAD_RIGHT_MAPPED_KC, hatX > 0.5f)) stateChanged = true
        if (updateButtonMask(state, DPAD_UP_MAPPED_KC, hatY < -0.5f)) stateChanged = true
        if (updateButtonMask(state, DPAD_DOWN_MAPPED_KC, hatY > 0.5f)) stateChanged = true

        for (axisId in AXES_TO_CHECK) {
            val rawValue = event.getAxisValue(axisId)

            if (axisId == MotionEvent.AXIS_LTRIGGER) {
                if (abs(rawValue) > TRIGGER_ENGAGE_THRESHOLD) state.hasAnalogL2 = true
                else if (!state.hasAnalogL2) continue
            }
            if (axisId == MotionEvent.AXIS_RTRIGGER) {
                if (abs(rawValue) > TRIGGER_ENGAGE_THRESHOLD) state.hasAnalogR2 = true
                else if (!state.hasAnalogR2) continue
            }

            if (updateAxisField(state, axisId, rawValue)) {
                stateChanged = true
            }
        }

        if (stateChanged) updatePlayerStateForSlot(slotId)
        return stateChanged
    }

    private fun handleDigitalTriggerFallback(state: PhysicalDeviceState, keyCode: Int, isPressed: Boolean, slotId: Int): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BUTTON_L2 && !state.hasAnalogL2) {
            val value = if (isPressed) 1.0f else 0.0f
            if (state.axisLTrigger != value) {
                state.axisLTrigger = value
                updatePlayerStateForSlot(slotId)
            }
            return true
        }
        if (keyCode == KeyEvent.KEYCODE_BUTTON_R2 && !state.hasAnalogR2) {
            val value = if (isPressed) 1.0f else 0.0f
            if (state.axisRTrigger != value) {
                state.axisRTrigger = value
                updatePlayerStateForSlot(slotId)
            }
            return true
        }
        return false
    }

    private fun isGhostDpadEvent(keyCode: Int, stickX: Float, stickY: Float): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP    -> stickY < -GHOST_STICK_THRESHOLD
            KeyEvent.KEYCODE_DPAD_DOWN  -> stickY > GHOST_STICK_THRESHOLD
            KeyEvent.KEYCODE_DPAD_LEFT  -> stickX < -GHOST_STICK_THRESHOLD
            KeyEvent.KEYCODE_DPAD_RIGHT -> stickX > GHOST_STICK_THRESHOLD
            else -> false
        }
    }

    private fun mapDpadKeyCode(keyCode: Int): Int = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_UP -> DPAD_UP_MAPPED_KC
        KeyEvent.KEYCODE_DPAD_DOWN -> DPAD_DOWN_MAPPED_KC
        KeyEvent.KEYCODE_DPAD_LEFT -> DPAD_LEFT_MAPPED_KC
        KeyEvent.KEYCODE_DPAD_RIGHT -> DPAD_RIGHT_MAPPED_KC
        else -> keyCode
    }

    private fun getButtonMaskBit(keyCode: Int): Int {
        return when (keyCode) {
            DPAD_UP_MAPPED_KC -> 1
            DPAD_DOWN_MAPPED_KC -> 2
            DPAD_LEFT_MAPPED_KC -> 4
            DPAD_RIGHT_MAPPED_KC -> 8
            KeyEvent.KEYCODE_BUTTON_START -> 16
            KeyEvent.KEYCODE_BUTTON_SELECT -> 32
            KeyEvent.KEYCODE_BUTTON_THUMBL -> 64
            KeyEvent.KEYCODE_BUTTON_THUMBR -> 128
            KeyEvent.KEYCODE_BUTTON_L1 -> 256
            KeyEvent.KEYCODE_BUTTON_R1 -> 512
            KeyEvent.KEYCODE_BUTTON_MODE -> 1024
            KeyEvent.KEYCODE_BUTTON_A -> 4096
            KeyEvent.KEYCODE_BUTTON_B -> 8192
            KeyEvent.KEYCODE_BUTTON_X -> 16384
            KeyEvent.KEYCODE_BUTTON_Y -> 32768
            else -> 0
        }
    }

    private fun updateButtonMask(state: PhysicalDeviceState, keyCode: Int, isPressed: Boolean): Boolean {
        val mask = getButtonMaskBit(keyCode)
        if (mask == 0) return false
        val wasPressed = (state.buttonsMask and mask) != 0
        if (wasPressed != isPressed) {
            state.buttonsMask = if (isPressed) state.buttonsMask or mask else state.buttonsMask and mask.inv()
            return true
        }
        return false
    }

    private fun updateAxisField(state: PhysicalDeviceState, axisId: Int, value: Float): Boolean {
        val effectiveValue = if (abs(value) < ANALOG_DEADZONE) 0f else value
        fun isChanged(current: Float): Boolean = abs(current - effectiveValue) > 0.01f

        return when (axisId) {
            MotionEvent.AXIS_X -> if (isChanged(state.axisX)) { state.axisX = effectiveValue; true } else false
            MotionEvent.AXIS_Y -> if (isChanged(state.axisY)) { state.axisY = effectiveValue; true } else false
            MotionEvent.AXIS_Z -> if (isChanged(state.axisZ)) { state.axisZ = effectiveValue; true } else false
            MotionEvent.AXIS_RZ -> if (isChanged(state.axisRZ)) { state.axisRZ = effectiveValue; true } else false
            MotionEvent.AXIS_LTRIGGER -> if (isChanged(state.axisLTrigger)) { state.axisLTrigger = effectiveValue; true } else false
            MotionEvent.AXIS_RTRIGGER -> if (isChanged(state.axisRTrigger)) { state.axisRTrigger = effectiveValue; true } else false
            MotionEvent.AXIS_BRAKE -> if (isChanged(state.axisBrake)) { state.axisBrake = effectiveValue; true } else false
            MotionEvent.AXIS_GAS -> if (isChanged(state.axisGas)) { state.axisGas = effectiveValue; true } else false
            else -> false
        }
    }

    /**
     * Confines updates exclusively to the targeted slot. This isolates cross-talk between slots
     * and guarantees independent 'distinctUntilChanged' behavior at the source.
     */
    private fun updatePlayerStateForSlot(slotId: Int) {
        val devicesForSlot = deviceToSlotMap.filterValues { it == slotId }.keys

        if (devicesForSlot.isEmpty()) {
            val currentMap = _playerStates.value.toMutableMap()
            if (currentMap.remove(slotId) != null) {
                _playerStates.value = currentMap
            }
            return
        }

        var mergedMask = 0
        var mLeftTrigger = 0f
        var mRightTrigger = 0f
        var mStickX = 0f
        var mStickY = 0f
        var mStickZ = 0f
        var mStickRZ = 0f

        for (deviceId in devicesForSlot) {
            val state = physicalStates[deviceId] ?: continue
            mergedMask = mergedMask or state.buttonsMask

            var tX = state.axisX
            var tY = state.axisY
            var tZ = state.axisZ
            var tRZ = state.axisRZ

            if (state.needsStickRemap) {
                tZ = tX; tRZ = tY; tX = 0f; tY = 0f
            }

            if (abs(tX) > abs(mStickX)) mStickX = tX
            if (abs(tY) > abs(mStickY)) mStickY = tY
            if (abs(tZ) > abs(mStickZ)) mStickZ = tZ
            if (abs(tRZ) > abs(mStickRZ)) mStickRZ = tRZ

            val finalL2 = if (state.axisLTrigger != 0f) state.axisLTrigger else state.axisBrake
            val finalR2 = if (state.axisRTrigger != 0f) state.axisRTrigger else state.axisGas

            if (finalL2 > mLeftTrigger) mLeftTrigger = finalL2
            if (finalR2 > mRightTrigger) mRightTrigger = finalR2
        }

        val newState = ControllerState(
            slotId = slotId,
            buttonsMask = mergedMask,
            leftTrigger = mLeftTrigger,
            rightTrigger = mRightTrigger,
            stickX = mStickX,
            stickY = mStickY,
            stickZ = mStickZ,
            stickRZ = mStickRZ
        )

        val currentMap = _playerStates.value
        if (currentMap[slotId] != newState) {
            val newMap = currentMap.toMutableMap()
            newMap[slotId] = newState
            _playerStates.value = newMap
        }
    }

    companion object {
        fun isControllerSource(source: Int): Boolean {
            return source and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD ||
                    source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK
        }
    }
}
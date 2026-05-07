package com.arounre.controlay.ui.manager

import android.content.Context
import android.hardware.input.InputManager
import android.os.BatteryManager
import android.os.Build
import android.os.CombinedVibration
import android.os.VibrationEffect
import android.view.InputDevice
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.max
import kotlin.math.roundToInt

class ControllerHardwareManager(context: Context) {

    private val inputManager = context.getSystemService(Context.INPUT_SERVICE) as InputManager
    private val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager

    /**
     * Emits a list of all active Gamepad/Joystick IDs.
     */
    val connectedDeviceIdsFlow: Flow<List<Int>> = callbackFlow {
        val listener = object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) {
                trySend(findAllControllerIds())
            }

            override fun onInputDeviceRemoved(deviceId: Int) {
                trySend(findAllControllerIds())
            }

            override fun onInputDeviceChanged(deviceId: Int) {
                trySend(findAllControllerIds())
            }
        }

        inputManager.registerInputDeviceListener(listener, null)
        trySend(findAllControllerIds())

        awaitClose {
            inputManager.unregisterInputDeviceListener(listener)
        }
    }

    @Suppress("DEPRECATION")
    fun vibrate(deviceId: Int, largeMotor: Int, smallMotor: Int) {
        val device = inputManager.getInputDevice(deviceId) ?: return
        val shouldStop = largeMotor == 0 && smallMotor == 0
        val amplitude = max(largeMotor, smallMotor).coerceIn(1, 255)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = device.vibratorManager
            if (shouldStop) {
                vibratorManager.cancel()
            } else {
                val effect = VibrationEffect.createOneShot(5000, amplitude)
                vibratorManager.vibrate(CombinedVibration.createParallel(effect))
            }
            return
        }

        val vibrator = device.vibrator
        if (!vibrator.hasVibrator()) return

        if (shouldStop) vibrator.cancel()
        else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (vibrator.hasAmplitudeControl()) {
                    vibrator.vibrate(VibrationEffect.createOneShot(5000, amplitude))
                } else vibrator.vibrate(5000)
            } else vibrator.vibrate(5000)
        }
    }

    fun getControllerBatteryLevel(deviceId: Int): Int? {
        val device = inputManager.getInputDevice(deviceId) ?: return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val batteryState = device.batteryState
            if (batteryState.isPresent) return (batteryState.capacity * 100).roundToInt()
        }
        return null
    }

    fun getPhoneBatteryLevel(): Int {
        return batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }

    private fun findAllControllerIds(): List<Int> {
        return inputManager.inputDeviceIds.asSequence()
            .mapNotNull { id -> inputManager.getInputDevice(id) }
            .filter { device ->
                val sources = device.sources
                (sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD) ||
                        (sources and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK)
            }
            .map { it.id }
            .toList()
    }
}
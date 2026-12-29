package com.example.input

import android.content.Context
import android.hardware.input.InputManager
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

data class GamepadInputState(
    val connected: Boolean = false,
    val deviceName: String = "",
    val steerAxis: Float = 0f,
    val frontBrake: Float = 0f,
    val rearBrake: Float = 0f,
    val boostHeld: Boolean = false,
    val jumpHeld: Boolean = false,
    val tuckHeld: Boolean = false,
    val lastButtonLabel: String = "",
)

/**
 * Real Android Bluetooth / USB Gamepad listener for Xbox, PlayStation, Backbone, and HID controllers.
 */
class GamepadController(context: Context) {
    private val inputManager = context.getSystemService(Context.INPUT_SERVICE) as? InputManager
    private val _state = MutableStateFlow(GamepadInputState())
    val state: StateFlow<GamepadInputState> = _state.asStateFlow()

    private val listener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = refreshConnectedDevice()
        override fun onInputDeviceRemoved(deviceId: Int) = refreshConnectedDevice()
        override fun onInputDeviceChanged(deviceId: Int) = refreshConnectedDevice()
    }

    fun register() {
        inputManager?.registerInputDeviceListener(listener, null)
        refreshConnectedDevice()
    }

    fun unregister() {
        inputManager?.unregisterInputDeviceListener(listener)
    }

    fun refreshConnectedDevice() {
        val device = InputDevice.getDeviceIds()
            .asSequence()
            .mapNotNull { InputDevice.getDevice(it) }
            .firstOrNull { dev ->
                val src = dev.sources
                ((src and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                    (src and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK) &&
                    !dev.isVirtual
            }
        _state.value = if (device != null) {
            _state.value.copy(connected = true, deviceName = device.name ?: "Mando Bluetooth")
        } else {
            GamepadInputState()
        }
    }

    fun handleMotionEvent(event: MotionEvent): Boolean {
        if ((event.source and InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK &&
            (event.source and InputDevice.SOURCE_GAMEPAD) != InputDevice.SOURCE_GAMEPAD
        ) return false
        if (event.action != MotionEvent.ACTION_MOVE) return false

        val rawX = event.getAxisValue(MotionEvent.AXIS_X)
        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val steerRaw = if (abs(hatX) > abs(rawX)) hatX else rawX
        val steer = if (abs(steerRaw) < 0.08f) 0f else steerRaw.coerceIn(-1f, 1f)

        val lTrigger = maxOf(
            event.getAxisValue(MotionEvent.AXIS_LTRIGGER),
            event.getAxisValue(MotionEvent.AXIS_BRAKE),
        ).coerceIn(0f, 1f)
        val rTrigger = maxOf(
            event.getAxisValue(MotionEvent.AXIS_RTRIGGER),
            event.getAxisValue(MotionEvent.AXIS_GAS),
        ).coerceIn(0f, 1f)

        _state.value = _state.value.copy(
            connected = true,
            deviceName = event.device?.name ?: _state.value.deviceName.ifBlank { "Mando Bluetooth" },
            steerAxis = steer,
            frontBrake = lTrigger,
            boostHeld = rTrigger > 0.25f || _state.value.boostHeld,
        )
        return true
    }

    fun handleKeyEvent(event: KeyEvent): Boolean {
        val isGamepad = (event.source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (event.source and InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD ||
            (event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
        if (!isGamepad) return false
        val down = event.action == KeyEvent.ACTION_DOWN
        val cur = _state.value
        val updated = when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> cur.copy(steerAxis = if (down) -1f else 0f, lastButtonLabel = "IZQUIERDA")
            KeyEvent.KEYCODE_DPAD_RIGHT -> cur.copy(steerAxis = if (down) 1f else 0f, lastButtonLabel = "DERECHA")
            KeyEvent.KEYCODE_BUTTON_A -> cur.copy(jumpHeld = down, lastButtonLabel = "SALTO (A/✕)")
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_L1 -> cur.copy(rearBrake = if (down) 1f else 0f, lastButtonLabel = "FRENO (B/LB)")
            KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_R1 -> cur.copy(boostHeld = down, lastButtonLabel = "SPRINT (X/RB)")
            KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_DPAD_DOWN -> cur.copy(tuckHeld = down, lastButtonLabel = "AERO (Y/↓)")
            else -> return false
        }
        _state.value = updated.copy(
            connected = true,
            deviceName = event.device?.name ?: cur.deviceName.ifBlank { "Mando Bluetooth" },
        )
        return true
    }
}

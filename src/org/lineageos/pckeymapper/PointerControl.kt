package org.lineageos.pckeymapper

import android.hardware.input.InputManager

/**
 * What aiming needs from the pointer: raw mouse movement (no acceleration) and no cursor on the screen.
 * The state belongs to the display and stays until set back, so [restore] runs whenever the aim ends.
 */
class PointerControl(private val inputManager: InputManager) {
    private var isCaptured = false

    fun capture(displayId: Int) {
        if (isCaptured) return
        isCaptured = true
        apply(displayId, isCaptured = true)
    }

    fun restore(displayId: Int) {
        if (!isCaptured) return
        isCaptured = false
        apply(displayId, isCaptured = false)
    }

    private fun apply(displayId: Int, isCaptured: Boolean) {
        runCatching { inputManager.setMouseScalingEnabled(!isCaptured, displayId) }
        setPointerVisible(!isCaptured, displayId)
    }

    // InputManager.setMousePointerVisible comes with the frameworks/base change that goes with the app
    // (branch keymapper). Called by name, so the app also runs on a build without it: the cursor then
    // stays on the screen, and everything else works.
    private fun setPointerVisible(isVisible: Boolean, displayId: Int) {
        runCatching {
            InputManager::class.java
                .getMethod("setMousePointerVisible", Boolean::class.javaPrimitiveType, Int::class.javaPrimitiveType)
                .invoke(inputManager, isVisible, displayId)
        }
    }
}

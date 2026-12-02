package org.lineageos.pckeymapper

import android.content.Context
import android.view.KeyEvent
import org.lineageos.pckeymapper.core.Binding
import org.lineageos.pckeymapper.core.Hotkey
import org.lineageos.pckeymapper.core.MetaMasks
import org.lineageos.pckeymapper.core.MouseButtons

/** Names for keys, mouse buttons and shortcuts, as the person reads them. */
class BindingLabels(private val context: Context) {
    fun of(binding: Binding?): String = when (binding) {
        null -> context.getString(R.string.binding_none)
        is Binding.Key -> ofKey(binding.keyCode)
        is Binding.Mouse -> ofMouse(binding.button)
    }

    fun ofKey(keyCode: Int): String =
        KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_").replace('_', ' ').lowercase()
            .replaceFirstChar { it.uppercase() }

    fun ofMouse(button: Int): String = context.getString(MOUSE_NAMES[button] ?: R.string.mouse_other)

    fun ofHotkey(hotkey: Hotkey): String =
        (MODIFIER_NAMES.filter { (mask, _) -> hotkey.meta and mask != 0 }.map { it.second } + ofKey(hotkey.keyCode))
            .joinToString(" + ")

    private companion object {
        val MOUSE_NAMES: Map<Int, Int> = mapOf(
            MouseButtons.PRIMARY to R.string.mouse_left,
            MouseButtons.SECONDARY to R.string.mouse_right,
            MouseButtons.TERTIARY to R.string.mouse_middle,
            MouseButtons.BACK to R.string.mouse_back,
            MouseButtons.FORWARD to R.string.mouse_forward,
        )
        val MODIFIER_NAMES: List<Pair<Int, String>> = listOf(
            MetaMasks.CTRL to "Ctrl", MetaMasks.ALT to "Alt", MetaMasks.SHIFT to "Shift", MetaMasks.META to "Meta",
        )
    }
}

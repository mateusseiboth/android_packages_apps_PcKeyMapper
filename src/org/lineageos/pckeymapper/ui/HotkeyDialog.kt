package org.lineageos.pckeymapper.ui

import android.view.KeyEvent
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.lineageos.pckeymapper.R
import org.lineageos.pckeymapper.core.Hotkey
import org.lineageos.pckeymapper.core.MetaMasks

/** Waits for the person to press the new shortcut: a key with Ctrl, Alt, Shift or Meta held. */
@Composable
fun HotkeyDialog(onDismiss: () -> Unit, onPicked: (Hotkey) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.hotkey_dialog_title)) },
        text = {
            Box(
                Modifier.padding(8.dp).focusRequester(focus).focusable().onPreviewKeyEvent { event ->
                    val key = event.nativeKeyEvent
                    val hotkey = buildHotkey(key)
                    if (key.action == KeyEvent.ACTION_DOWN && hotkey != null) onPicked(hotkey)
                    true
                },
            ) {
                Text(stringResource(R.string.hotkey_dialog_text))
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private fun buildHotkey(key: KeyEvent): Hotkey? {
    val meta = key.metaState and MetaMasks.CHORD
    if (KeyEvent.isModifierKey(key.keyCode) || meta == 0) return null
    return Hotkey(meta, key.keyCode)
}

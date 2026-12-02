package org.lineageos.pckeymapper.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.lineageos.pckeymapper.BindingLabels
import org.lineageos.pckeymapper.KeyMapperStore
import org.lineageos.pckeymapper.R
import org.lineageos.pckeymapper.core.Hotkey
import org.lineageos.pckeymapper.core.KeymapperSettings
import org.lineageos.pckeymapper.core.Profile
import java.util.Locale

/** An installed app the person can add as a game. */
data class GameChoice(val packageName: String, val label: String)

/** Which shortcut the person is changing. */
private enum class HotkeySlot { EDITOR, PAUSE }

@Composable
fun KeyMapperScreen(
    store: KeyMapperStore,
    labels: BindingLabels,
    isServiceOn: Boolean,
    findGames: () -> List<GameChoice>,
    onServiceChange: (Boolean) -> Unit,
    onEdit: (Profile) -> Unit,
    onExport: (String) -> Unit,
    onImport: () -> Unit,
) {
    val profiles by store.profiles.collectAsState()
    val settings by store.settings.collectAsState()
    var isAdding by remember { mutableStateOf(false) }
    var changing by remember { mutableStateOf<HotkeySlot?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 24.dp)) }
        item { ServiceCard(isServiceOn, onServiceChange) }
        item { HotkeysCard(settings, labels, onChange = { changing = it }, onHintChange = { store.saveSettings(settings.copy(isHintShown = it)) }) }
        item { GamesHeader(onAdd = { isAdding = true }, onImport = onImport) }
        items(profiles.values.sortedBy { it.label.lowercase() }, key = { it.packageName }) { profile ->
            GameCard(profile, onEdit, onExport, store)
        }
        if (profiles.isEmpty()) item { Text(stringResource(R.string.games_empty), style = MaterialTheme.typography.bodyMedium) }
    }

    if (isAdding) {
        AddGameDialog(findGames(), onDismiss = { isAdding = false }) { choice ->
            isAdding = false
            onEdit(Profile(choice.packageName, choice.label))
        }
    }
    changing?.let { slot ->
        HotkeyDialog(onDismiss = { changing = null }) { hotkey ->
            changing = null
            store.saveSettings(HOTKEY_SETTERS.getValue(slot)(settings, hotkey))
        }
    }
}

private val HOTKEY_SETTERS: Map<HotkeySlot, (KeymapperSettings, Hotkey) -> KeymapperSettings> = mapOf(
    HotkeySlot.EDITOR to { s, h -> s.copy(editorHotkey = h) },
    HotkeySlot.PAUSE to { s, h -> s.copy(pauseHotkey = h) },
)

@Composable
private fun ServiceCard(isOn: Boolean, onChange: (Boolean) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.service_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(if (isOn) R.string.service_on else R.string.service_off), style = MaterialTheme.typography.bodyMedium)
            }
            Switch(checked = isOn, onCheckedChange = onChange)
        }
    }
}

@Composable
private fun HotkeysCard(
    settings: KeymapperSettings,
    labels: BindingLabels,
    onChange: (HotkeySlot) -> Unit,
    onHintChange: (Boolean) -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.hotkeys_title), style = MaterialTheme.typography.titleMedium)
            HotkeyRow(R.string.hotkey_editor, labels.ofHotkey(settings.editorHotkey)) { onChange(HotkeySlot.EDITOR) }
            HotkeyRow(R.string.hotkey_pause, labels.ofHotkey(settings.pauseHotkey)) { onChange(HotkeySlot.PAUSE) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.hint_setting), Modifier.weight(1f))
                Switch(checked = settings.isHintShown, onCheckedChange = onHintChange)
            }
        }
    }
}

@Composable
private fun HotkeyRow(title: Int, value: String, onChange: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title))
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        OutlinedButton(onClick = onChange) { Text(stringResource(R.string.change)) }
    }
}

@Composable
private fun GamesHeader(onAdd: () -> Unit, onImport: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.games_title), style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onAdd) { Text(stringResource(R.string.add_game)) }
            OutlinedButton(onClick = onImport) { Text(stringResource(R.string.import_profile)) }
        }
    }
}

@Composable
private fun GameCard(profile: Profile, onEdit: (Profile) -> Unit, onExport: (String) -> Unit, store: KeyMapperStore) {
    var isDeleting by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(profile.label, style = MaterialTheme.typography.titleMedium)
                    Text(profile.packageName, style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = profile.isEnabled, onCheckedChange = { store.saveProfile(profile.copy(isEnabled = it)) })
            }
            Text(
                stringResource(R.string.sensitivity_value, String.format(Locale.getDefault(), "%.1f", profile.sensitivity)),
                style = MaterialTheme.typography.bodyMedium,
            )
            Slider(
                value = profile.sensitivity,
                onValueChange = { store.saveProfile(profile.copy(sensitivity = (Math.round(it * 10f) / 10f))) },
                valueRange = Profile.MIN_SENSITIVITY..Profile.MAX_SENSITIVITY,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { onEdit(profile) }) { Text(stringResource(R.string.edit_layout)) }
                TextButton(onClick = { onExport(profile.packageName) }) { Text(stringResource(R.string.export_profile)) }
                TextButton(onClick = { isDeleting = true }) { Text(stringResource(R.string.delete)) }
            }
        }
    }
    if (isDeleting) {
        AlertDialog(
            onDismissRequest = { isDeleting = false },
            title = { Text(stringResource(R.string.delete_title, profile.label)) },
            confirmButton = {
                TextButton(onClick = { isDeleting = false; store.deleteProfile(profile.packageName) }) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = { TextButton(onClick = { isDeleting = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun AddGameDialog(choices: List<GameChoice>, onDismiss: () -> Unit, onPick: (GameChoice) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_game_title)) },
        text = {
            LazyColumn {
                items(choices, key = { it.packageName }) { choice ->
                    TextButton(onClick = { onPick(choice) }, modifier = Modifier.fillMaxWidth()) {
                        Text(choice.label, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

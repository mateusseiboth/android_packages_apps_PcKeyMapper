package org.lineageos.pckeymapper.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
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

    // A centered column: on a wide window the cards keep a readable width.
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = CONTENT_MAX_WIDTH).fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 4.dp, top = 24.dp)) }
            item { ServiceCard(isServiceOn, onServiceChange) }
            item { HotkeysCard(settings, labels, onChange = { changing = it }, onHintChange = { store.saveSettings(settings.copy(isHintShown = it)) }) }
            item { GamesHeader(onAdd = { isAdding = true }, onImport = onImport) }
            items(profiles.values.sortedBy { it.label.lowercase() }, key = { it.packageName }) { profile ->
                GameCard(profile, onEdit, onExport, store)
            }
            if (profiles.isEmpty()) item { EmptyGames() }
        }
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

private val CONTENT_MAX_WIDTH = 760.dp
private val CARD_SHAPE = RoundedCornerShape(16.dp)

/** The page's card: a rounded surface on the container background, as in Files. */
@Composable
private fun PanelCard(content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = CARD_SHAPE, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        content()
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, modifier: Modifier = Modifier) {
    Box(
        modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun EmptyGames() {
    Column(Modifier.fillMaxWidth().padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Filled.SportsEsports, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(72.dp))
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.games_empty), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ServiceCard(isOn: Boolean, onChange: (Boolean) -> Unit) {
    PanelCard {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(Icons.Filled.SportsEsports)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.service_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(if (isOn) R.string.service_on else R.string.service_off), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    PanelCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
        FilledTonalButton(onClick = onChange) { Text(stringResource(R.string.change)) }
    }
}

@Composable
private fun GamesHeader(onAdd: () -> Unit, onImport: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.games_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onAdd) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.add_game))
            }
            OutlinedButton(onClick = onImport) { Text(stringResource(R.string.import_profile)) }
        }
    }
}

@Composable
private fun GameCard(profile: Profile, onEdit: (Profile) -> Unit, onExport: (String) -> Unit, store: KeyMapperStore) {
    var isDeleting by remember { mutableStateOf(false) }
    PanelCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(profile.label.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(profile.label, style = MaterialTheme.typography.titleMedium)
                    Text(profile.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                ActionButton(Icons.Filled.Edit, R.string.edit_layout) { onEdit(profile) }
                ActionButton(Icons.Filled.Share, R.string.export_profile) { onExport(profile.packageName) }
                ActionButton(Icons.Filled.Delete, R.string.delete) { isDeleting = true }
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
private fun ActionButton(icon: ImageVector, text: Int, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(text))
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

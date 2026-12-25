package io.github.itsyvintsyspider.sonara.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.itsyvintsyspider.sonara.SettingsStore
import io.github.itsyvintsyspider.sonara.core.BIG_BOOST_DB
import io.github.itsyvintsyspider.sonara.core.Mode
import io.github.itsyvintsyspider.sonara.core.Preset
import io.github.itsyvintsyspider.sonara.core.Settings
import io.github.itsyvintsyspider.sonara.core.Sliders
import io.github.itsyvintsyspider.sonara.core.Tuning
import io.github.itsyvintsyspider.sonara.core.UiMode
import io.github.itsyvintsyspider.sonara.core.boostDb
import io.github.itsyvintsyspider.sonara.setup.PermissionStatus
import io.github.itsyvintsyspider.sonara.sonara
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    settings: Settings,
    output: String?,
    permissions: PermissionStatus,
    store: SettingsStore,
    open: (Screen) -> Unit,
) {
    val tuning = settings.tuning(output)
    ScreenScaffold("Sonara", onBack = null, hero = true, actions = { IconButton({ open(Screen.SETTINGS) }) { Icon(SonaraIcons.Settings, "Settings") } }) {
        if (!permissions.allGranted) {
            Card(
                onClick = { open(Screen.SETUP) },
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("Effects are limited because some permissions are missing.")
                    Text("Tap to see which", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        MasterCard(settings, store::update, open)
        if (settings.perOutput && output != null) {
            Text("Changing the sound for: $output", style = MaterialTheme.typography.labelLarge)
        }
        PresetCard(settings, tuning, store)
        if (settings.uiMode == UiMode.ADVANCED) AdvancedContent(tuning, store) else SimpleContent(settings, tuning, store)
    }
}

private val ON_GREEN = Color(0xFF2EBD59)
private val OFF_RED = Color(0xFFE5383B)
private val BYPASS_AMBER = Color(0xFFF2A20C)

@Composable
private fun MasterCard(settings: Settings, update: ((Settings) -> Settings) -> Unit, open: (Screen) -> Unit) {
    val statuses by LocalContext.current.sonara.engine.statuses.collectAsStateWithLifecycle()
    val (status, light) = when {
        !settings.enabled -> "Off" to OFF_RED
        settings.bypassed -> "Bypassed" to BYPASS_AMBER
        else -> "On" to ON_GREEN
    }
    SwitchCard(
        "Effects", status, light, SonaraIcons.Effects, settings.enabled,
        onChange = { on -> update { it.copy(enabled = on, bypassed = false) } },
    ) {
        if (settings.enabled && !settings.bypassed) {
            if (statuses.isEmpty()) {
                Text(
                    when {
                        settings.mode == Mode.LEGACY -> "Nothing attached yet."
                        settings.selectedApps.isEmpty() -> "Add an app to hear effects."
                        else -> "Nothing attached yet. Start playback in an app you added; some apps need a restart."
                    },
                )
            } else {
                StatusList(statuses)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (settings.mode == Mode.NON_LEGACY) {
                Button({ open(Screen.APPS) }) { Text("Apps (${settings.selectedApps.size})") }
            }
            if (settings.enabled) {
                OutlinedButton({ update { it.copy(bypassed = !it.bypassed) } }) {
                    Text(if (settings.bypassed) "Resume" else "Bypass")
                }
            }
        }
    }
}

/** Runs [action] now, or after asking when it would replace edits made in Advanced. */
@Composable
private fun rememberEditGuard(tuning: Tuning): (action: () -> Unit) -> Unit {
    var waiting by remember { mutableStateOf<(() -> Unit)?>(null) }
    waiting?.let { action ->
        ConfirmDialog(
            "Replace your custom sound?",
            "This replaces the changes you made in Advanced. You can undo it, or save them as a preset first.",
            "Replace", { waiting = null }, action,
        )
    }
    return { action -> if (tuning.custom == null) action() else waiting = action }
}

@Composable
private fun PresetCard(settings: Settings, tuning: Tuning, store: SettingsStore) {
    val guard = rememberEditGuard(tuning)
    val canUndo by store.canUndo.collectAsStateWithLifecycle()
    var saving by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Preset?>(null) }
    val current = settings.presets.find { it.name == tuning.presetName }.takeIf { tuning.custom == null }

    SectionCard(if (tuning.custom != null) "Preset: Custom" else "Preset: ${tuning.presetName}", SonaraIcons.Presets) {
        ChoiceRow(settings.presets, current, { it.name }) { preset ->
            guard { store.tune("preset") { Tuning(preset) } }
        }
        // Advanced has its own, editable curve.
        if (settings.uiMode == UiMode.SIMPLE) {
            BandCurve(tuning.profile)
            if (tuning.profile.compressor.enabled) {
                Text("Also evens out loud and quiet parts, which the curve does not show.", style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(store::undo, enabled = canUndo) { Text("Undo") }
            TextButton({ guard { store.tune("reset") { Tuning() } } }, enabled = tuning != Tuning()) { Text("Reset") }
            TextButton({ saving = true }) { Text("Save") }
            if (current in settings.userPresets) TextButton({ deleting = current }) { Text("Delete") }
        }
    }
    if (saving) {
        SavePresetDialog(settings, { saving = false }) { name ->
            val preset = Preset(name, tuning.profile)
            store.update { it.savePreset(preset) }
            store.tune("preset") { Tuning(preset) }
            saving = false
        }
    }
    deleting?.let { preset ->
        ConfirmDialog(
            "Delete ${preset.name}?", "The sound playing now stays the same. Apps using this preset go back to the main sound.",
            "Delete", { deleting = null },
        ) { store.update { it.deletePreset(preset.name) } }
    }
}

@Composable
private fun SimpleContent(settings: Settings, tuning: Tuning, store: SettingsStore) {
    val guard = rememberEditGuard(tuning)
    CollapsibleCard(
        "Sound", SonaraIcons.Sliders, settings.soundCollapsed,
        onCollapse = { collapsed -> store.update { it.copy(soundCollapsed = collapsed) } },
        pinned = { BoostWarning(tuning) },
    ) {
        if (tuning.custom != null) {
            Text("You have a custom sound from Advanced. Moving a slider asks first, then goes back to ${tuning.presetName} with these sliders.")
        }
        val sliders = tuning.sliders

        @Composable
        fun slider(label: String, icon: ImageVector, detail: String, value: Int, change: Sliders.(Int) -> Sliders) {
            ValueSlider(label, value.toFloat(), 0f..100f, "%", decimals = 0, icon = icon) { new ->
                val amount = new.roundToInt()
                guard { store.tune(label) { it.copy(sliders = it.sliders.change(amount), custom = null) } }
            }
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
        slider("Bass", SonaraIcons.Bass, "Deeper, fuller low end", sliders.bass) { copy(bass = it) }
        slider("Clarity", SonaraIcons.Clarity, "More sparkle and detail", sliders.clarity) { copy(clarity = it) }
        slider("Vocals", SonaraIcons.Vocals, "Brings voices forward", sliders.vocals) { copy(vocals = it) }
        slider("Loudness", SonaraIcons.Loudness, "Makes quiet parts easier to hear", sliders.loudness) { copy(loudness = it) }
    }
}

@Composable
fun BoostWarning(tuning: Tuning) {
    val boost = tuning.profile.boostDb
    if (boost > BIG_BOOST_DB) {
        Text(
            "Big boost: up to ${formatted(boost, 1)} dB louder. Turn your volume down first to protect your hearing.",
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun SavePresetDialog(settings: Settings, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    val trimmed = name.trim()
    val valid = Settings.isValidPresetName(trimmed)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save preset") },
        text = {
            OutlinedTextField(
                name, { name = it }, label = { Text("Name") }, singleLine = true,
                isError = trimmed.isNotEmpty() && !valid,
                supportingText = {
                    when {
                        trimmed.isNotEmpty() && !valid -> Text("Use up to 40 characters, and not a built-in name.")
                        settings.userPresets.any { it.name == trimmed } -> Text("This replaces your existing preset.")
                    }
                },
            )
        },
        confirmButton = { TextButton({ onSave(trimmed) }, enabled = valid) { Text("Save") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

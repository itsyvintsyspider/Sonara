package io.github.itsyvintsyspider.sonara.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.itsyvintsyspider.sonara.SettingsStore
import io.github.itsyvintsyspider.sonara.core.BassMode
import io.github.itsyvintsyspider.sonara.core.ClarityMode
import io.github.itsyvintsyspider.sonara.core.VocalsMode
import io.github.itsyvintsyspider.sonara.core.SliderMode
import io.github.itsyvintsyspider.sonara.core.LoudnessMode
import io.github.itsyvintsyspider.sonara.core.BIG_BOOST_DB
import io.github.itsyvintsyspider.sonara.core.Mode
import io.github.itsyvintsyspider.sonara.core.Preset
import io.github.itsyvintsyspider.sonara.core.Settings
import io.github.itsyvintsyspider.sonara.core.Sliders
import io.github.itsyvintsyspider.sonara.core.Tone
import io.github.itsyvintsyspider.sonara.core.Tuning
import io.github.itsyvintsyspider.sonara.core.UiMode
import io.github.itsyvintsyspider.sonara.core.boostDb
import io.github.itsyvintsyspider.sonara.core.levelDb
import io.github.itsyvintsyspider.sonara.core.loudnessDb
import io.github.itsyvintsyspider.sonara.core.slidersAt
import io.github.itsyvintsyspider.sonara.core.slidersAtLoudness
import io.github.itsyvintsyspider.sonara.setup.PermissionStatus
import io.github.itsyvintsyspider.sonara.sonara

class CardFolds(val settings: Settings, val store: SettingsStore)

val LocalCardFolds = staticCompositionLocalOf<CardFolds> { error("Only available on the main page") }

/** A main page card that can be minimised. Each view remembers its own state under [key]. */
@Composable
fun HomeCard(
    title: String,
    icon: ImageVector,
    key: String = title,
    foldedByDefault: Boolean = false,
    pinned: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val folds = LocalCardFolds.current
    val fullKey = "${folds.settings.uiMode}/$key"
    CollapsibleCard(
        title, icon,
        collapsed = folds.settings.foldedCards[fullKey] ?: foldedByDefault,
        onCollapse = { folded -> folds.store.update { it.copy(foldedCards = it.foldedCards + (fullKey to folded)) } },
        pinned, content,
    )
}

@Composable
fun HomeScreen(
    settings: Settings,
    output: String?,
    connected: String?,
    permissions: PermissionStatus,
    store: SettingsStore,
    open: (Screen) -> Unit,
) {
    val tuning = settings.tuning(output)
    var selectedFilter by rememberSaveable { mutableIntStateOf(0) }
    ScreenScaffold("Sonara", onBack = null, hero = true, actions = {
        SoundActions(settings, tuning, store)
        IconButton({ open(Screen.SETTINGS) }) { Icon(SonaraIcons.Settings, "Settings") }
    }) {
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
        MasterCard(settings, tuning, store, open)
        CompositionLocalProvider(LocalCardFolds provides CardFolds(settings, store)) {
            // Always the second card, in both views.
            ResponseCard(settings, output, tuning, store, selectedFilter) { selectedFilter = it }
            if (settings.perOutput && output != null) {
                Text("Changing the sound for: $output", style = MaterialTheme.typography.labelLarge)
            }
            PresetCard(settings, tuning, store, open)
            connected?.let { HeadphonesCard(settings, it, open) }
            if (settings.uiMode == UiMode.ADVANCED) {
                AdvancedContent(tuning, store, selectedFilter) { selectedFilter = it }
            } else {
                SimpleContent(tuning, store)
                SpaceCard(tuning, store)
            }
        }
    }
}

internal val ON_GREEN = Color(0xFF2EBD59)
internal val OFF_RED = Color(0xFFE5383B)
internal val BYPASS_AMBER = Color(0xFFF2A20C)

@Composable
private fun MasterCard(settings: Settings, tuning: Tuning, store: SettingsStore, open: (Screen) -> Unit) {
    val update = store::update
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
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { StatusList(statuses, showActive = false) }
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
        // Advanced has the same control as its preamp.
        if (settings.uiMode != UiMode.ADVANCED) {
            Column {
                ValueSlider("Gain", tuning.gainDb, Sliders.GAIN_DB, " dB", centred = true) { db ->
                    store.tune("gain") { it.withGain(db) }
                }
                if (tuning.gainDb > 0) BoostWarning(tuning)
            }
        }
    }
}

@Composable
private fun ResponseCard(settings: Settings, output: String?, tuning: Tuning, store: SettingsStore, selected: Int, onSelect: (Int) -> Unit) {
    val advanced = settings.uiMode == UiMode.ADVANCED
    val profile = tuning.profile
    HomeCard("Response", SonaraIcons.Curve, pinned = { if (advanced) BoostWarning(tuning) }) {
        if (advanced) {
            ResponseCurve(profile, selected, onSelect) { index, filter ->
                store.tune("drag $index") { it.edited { p -> p.withFilter(index, filter) } }
            }
        } else {
            BandCurve(profile)
            if (profile.compressor.enabled || profile.bands.any { it.enabled }) {
                Text("Also evens out loud and quiet parts, which the curve does not show.", style = MaterialTheme.typography.bodySmall)
            }
        }
        settings.headphones[output]?.let {
            Text("The correction for ${it.name}${it.strengthNote} is added to this.", style = MaterialTheme.typography.bodySmall)
        }
        CompareButton(settings.enabled && !settings.bypassed, store)
    }
}

/** Plays the original sound for as long as it is held. */
@Composable
private fun CompareButton(enabled: Boolean, store: SettingsStore) {
    val touches = remember { MutableInteractionSource() }
    val held by touches.collectIsPressedAsState()
    LaunchedEffect(held) { store.update { it.copy(comparing = held) } }
    // Leaving the page or the app must never leave the effects off.
    LifecycleResumeEffect(Unit) {
        onPauseOrDispose { store.update { it.copy(comparing = false) } }
    }
    OutlinedButton({}, Modifier.fillMaxWidth(), enabled = enabled, interactionSource = touches) {
        Text(if (held) "Playing the original sound" else "Hold to hear the original")
    }
}

/** Runs [action] now, or after asking when it would replace edits made in Advanced. */
@Composable
fun rememberEditGuard(tuning: Tuning): (action: () -> Unit) -> Unit {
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

/** Undo, reset and save, kept in the title bar so they are always in reach. */
@Composable
private fun SoundActions(settings: Settings, tuning: Tuning, store: SettingsStore) {
    val guard = rememberEditGuard(tuning)
    val canUndo by store.canUndo.collectAsStateWithLifecycle()
    var saving by remember { mutableStateOf(false) }
    IconButton(store::undo, enabled = canUndo) { Icon(SonaraIcons.Undo, "Undo") }
    IconButton({ guard { store.tune("reset") { Tuning() } } }, enabled = tuning != Tuning()) { Icon(SonaraIcons.Reset, "Reset sound") }
    IconButton({ saving = true }) { Icon(SonaraIcons.Save, "Save preset") }
    if (saving) {
        SavePresetDialog(settings, { saving = false }) { name ->
            val preset = Preset(name, tuning)
            store.update { it.savePreset(preset) }
            store.choose(preset)
            saving = false
        }
    }
}

@Composable
private fun PresetCard(settings: Settings, tuning: Tuning, store: SettingsStore, open: (Screen) -> Unit) {
    val guard = rememberEditGuard(tuning)
    val current = settings.presets.find { it.name == tuning.presetName }.takeIf { tuning.custom == null }

    HomeCard(
        if (tuning.custom != null) "Preset: Custom" else "Preset: ${tuning.presetName}", SonaraIcons.Presets,
        key = "Preset", foldedByDefault = settings.uiMode == UiMode.ADVANCED,
    ) {
        ChoiceRow(settings.orderedPresets, current, { it.name }) { preset ->
            guard { store.choose(preset) }
        }
        if (settings.schedule.usual != null) {
            Text("On schedule until ${LocalContext.current.timeText(settings.schedule.until)}. Then your usual sound comes back.")
        }
        TextButton({ open(Screen.PRESETS) }) { Text("Manage presets") }
    }
}

@Composable
private fun SimpleContent(tuning: Tuning, store: SettingsStore) {
    val guard = rememberEditGuard(tuning)
    val sliders = tuning.sliders

    @Composable
    fun amount(label: String, control: String, percent: Float, detail: String, change: Sliders.(Float) -> Sliders) {
        ValueSlider(label, percent, 0f..100f, "%", decimals = 0) { v ->
            guard { store.tune(control) { it.copy(sliders = it.sliders.change(v), custom = null) } }
        }
        Text(detail, style = MaterialTheme.typography.bodySmall)
    }

    /** [levelDb] includes what the preset does, so the sliders move when another one is chosen. */
    @Composable
    fun <M : SliderMode> card(
        title: String,
        icon: ImageVector,
        levelDb: Float,
        mode: M,
        modes: List<M>,
        below: String,
        setLevel: Tuning.(Float) -> Sliders,
        setMode: Tuning.(M) -> Sliders,
        pinned: @Composable () -> Unit = {},
        extra: @Composable () -> Unit = {},
    ) = HomeCard(title, icon, pinned = pinned) {
        fun set(control: String, change: Tuning.() -> Sliders) = guard {
            store.tune(control) { it.copy(sliders = it.change(), custom = null) }
        }
        ValueSlider("Level", levelDb, -mode.maxDb..mode.maxDb, " dB", centred = true) { db -> set(title) { setLevel(db) } }
        ChoiceRow(modes, mode, { it.label }) { chosen -> set("$title mode") { setMode(chosen) } }
        Text(if (levelDb < 0) below else mode.detail, style = MaterialTheme.typography.bodySmall)
        extra()
    }

    if (tuning.custom != null) {
        Text("You have a custom sound from Advanced. Changing these asks first, then goes back to ${tuning.presetName} with these settings.")
    }
    card(
        "Bass", SonaraIcons.Bass, tuning.levelDb(Tone.BASS), sliders.bassMode, BassMode.entries, "Less bass",
        { slidersAt(Tone.BASS, it) }, { this.sliders.copy(bassMode = it) },
        extra = {
            amount(
                "Dynamic bass", "Dynamic bass", sliders.dynamicBass,
                "Adds bass when there is little of it, and holds it back before it booms",
            ) { copy(dynamicBass = it) }
        },
    )
    card(
        "Clarity", SonaraIcons.Clarity, tuning.levelDb(Tone.CLARITY), sliders.clarityMode, ClarityMode.entries, "Softer and darker",
        { slidersAt(Tone.CLARITY, it) }, { this.sliders.copy(clarityMode = it) },
    )
    card(
        "Vocals", SonaraIcons.Vocals, tuning.levelDb(Tone.VOCALS), sliders.vocalsMode, VocalsMode.entries, "Moves voices back",
        { slidersAt(Tone.VOCALS, it) }, { this.sliders.copy(vocalsMode = it) },
    )
    card(
        "Loudness", SonaraIcons.Loudness, tuning.loudnessDb, sliders.loudnessMode, LoudnessMode.entries,
        "Only turns the sound down, the same in every mode",
        { slidersAtLoudness(it) }, { slidersAtLoudness(it) },
        pinned = { BoostWarning(tuning) },
    )
    HomeCard("De-esser", SonaraIcons.DeEsser) {
        amount("Amount", "De-esser", sliders.deEsser, "Softens sharp \"s\" sounds and cymbals, only when they stand out") {
            copy(deEsser = it)
        }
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
private fun SavePresetDialog(settings: Settings, onDismiss: () -> Unit, onSave: (String) -> Unit) = PresetNameDialog(
    "Save preset", "Save", "", onDismiss,
    problem = { if (Settings.isValidPresetName(it)) null else "Use up to 40 characters, and not a built-in name." },
    note = { name -> "This replaces your existing preset.".takeIf { settings.userPresets.any { it.name == name } } },
    onConfirm = onSave,
)

/** Asks for a preset name. [problem] says why a name cannot be used; [note] is shown for one that can. */
@Composable
fun PresetNameDialog(
    title: String,
    confirm: String,
    initial: String,
    onDismiss: () -> Unit,
    problem: (String) -> String?,
    note: (String) -> String? = { null },
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    val trimmed = name.trim()
    val wrong = problem(trimmed)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                name, { name = it }, label = { Text("Name") }, singleLine = true,
                isError = trimmed.isNotEmpty() && wrong != null,
                supportingText = { if (trimmed.isNotEmpty()) (wrong ?: note(trimmed))?.let { Text(it) } },
            )
        },
        confirmButton = { TextButton({ onConfirm(trimmed) }, enabled = wrong == null) { Text(confirm) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

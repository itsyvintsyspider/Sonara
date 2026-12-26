package io.github.itsyvintsyspider.sonara.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import io.github.itsyvintsyspider.sonara.SettingsStore
import io.github.itsyvintsyspider.sonara.core.BUILT_IN_PRESETS
import io.github.itsyvintsyspider.sonara.core.Preset
import io.github.itsyvintsyspider.sonara.core.Settings
import io.github.itsyvintsyspider.sonara.core.fileName
import io.github.itsyvintsyspider.sonara.core.presetFromFile
import io.github.itsyvintsyspider.sonara.core.toFileText
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Star, share, rename, reorder and delete presets, or add one from a file. */
@Composable
fun PresetsScreen(settings: Settings, store: SettingsStore, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var renaming by remember { mutableStateOf<Preset?>(null) }
    var deleting by remember { mutableStateOf<Preset?>(null) }
    val add = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val preset = context.readBytes(uri, MAX_PRESET_BYTES)?.decodeToString()?.let(::presetFromFile)
            message = if (preset == null) {
                "That is not a Sonara preset."
            } else {
                val current = store.flow.value
                val named = current.named(preset)
                store.update { it.addPreset(preset) }
                if (named in current.presets) "You already have ${named.name}." else "Added ${named.name}."
            }
        }
    }
    val share: (Preset) -> Unit = { preset ->
        scope.launch { message = if (context.share(preset)) null else "The preset could not be shared." }
    }

    ScreenScaffold("Presets", onBack) {
        Text("Starred presets come first. Star two or more, and Next preset in the notification goes through only those.")
        SectionCard("Your presets", SonaraIcons.Presets) {
            if (settings.userPresets.isEmpty()) Text("Save a sound on the main page, or add a preset someone sent you.")
            settings.userPresets.forEachIndexed { index, preset ->
                key(preset.name) {
                    PresetRow(preset, settings, store, share) { close ->
                        // Stays open, so a preset can be moved several places.
                        DropdownMenuItem({ Text("Move up") }, { store.update { it.movePreset(preset.name, -1) } }, enabled = index > 0)
                        DropdownMenuItem(
                            { Text("Move down") }, { store.update { it.movePreset(preset.name, 1) } },
                            enabled = index < settings.userPresets.lastIndex,
                        )
                        DropdownMenuItem({ Text("Rename") }, { close(); renaming = preset })
                        DropdownMenuItem({ Text("Delete") }, { close(); deleting = preset })
                    }
                }
            }
            OutlinedButton({ add.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) { Text("Add from file") }
            message?.let { Text(it) }
        }
        SectionCard("Built-in presets", SonaraIcons.Presets) {
            BUILT_IN_PRESETS.forEach { preset -> key(preset.name) { PresetRow(preset, settings, store, share) } }
        }
    }

    renaming?.let { preset ->
        PresetNameDialog(
            "Rename preset", "Rename", preset.name, { renaming = null },
            problem = { if (settings.canRename(preset.name, it)) null else "Use up to 40 characters, and a name that is not taken." },
        ) { name ->
            store.renamePreset(preset.name, name)
            renaming = null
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
private fun PresetRow(
    preset: Preset,
    settings: Settings,
    store: SettingsStore,
    onShare: (Preset) -> Unit,
    more: @Composable (close: () -> Unit) -> Unit = {},
) {
    val starred = preset.name in settings.favourites
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ store.update { it.toggleFavourite(preset.name) } }) {
            Icon(
                if (starred) SonaraIcons.Starred else SonaraIcons.Star,
                if (starred) "Unstar ${preset.name}" else "Star ${preset.name}",
                tint = if (starred) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(preset.name, Modifier.weight(1f))
        Box {
            IconButton({ open = true }) { Icon(SonaraIcons.More, "More for ${preset.name}") }
            DropdownMenu(open, { open = false }) {
                DropdownMenuItem({ Text("Share") }, { open = false; onShare(preset) })
                more { open = false }
            }
        }
    }
}

/** Opens Android's share sheet with [preset] as a file. False if that failed. */
private suspend fun Context.share(preset: Preset): Boolean = runCatching {
    val uri = withContext(Dispatchers.IO) {
        val file = File(cacheDir, "shared").apply { mkdirs() }.resolve(preset.fileName)
        file.writeText(preset.toFileText())
        FileProvider.getUriForFile(this@share, "$packageName.files", file)
    }
    val send = Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // The share sheet itself reads the file for its preview, and takes that permission from the clip.
    send.clipData = ClipData.newRawUri(null, uri)
    startActivity(Intent.createChooser(send, null))
}.isSuccess

private const val MAX_PRESET_BYTES = 1_000_000

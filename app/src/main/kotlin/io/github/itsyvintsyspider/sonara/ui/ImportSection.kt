package io.github.itsyvintsyspider.sonara.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.itsyvintsyspider.sonara.SettingsStore
import io.github.itsyvintsyspider.sonara.core.AudioProfile
import io.github.itsyvintsyspider.sonara.core.CurveKind
import io.github.itsyvintsyspider.sonara.core.ImportResult
import io.github.itsyvintsyspider.sonara.core.ImportedCurve
import io.github.itsyvintsyspider.sonara.core.MAX_IMPORT_BYTES
import io.github.itsyvintsyspider.sonara.core.importSounds
import io.github.itsyvintsyspider.sonara.core.toGraphicText
import io.github.itsyvintsyspider.sonara.core.toParametricText
import io.github.itsyvintsyspider.sonara.core.withImport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val STARTER_KIT = "https://github.com/JackHack96/EasyEffects-Presets/archive/HEAD.zip"

@Composable
fun ImportSection(profile: AudioProfile, store: SettingsStore, edit: Edit) {
    val context = LocalContext.current
    fun openPage(address: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, address.toUri())) }
    }
    LibraryCard("ViPER DDC", SonaraIcons.Output, "Headphone corrections from .vdc files.", CurveKind.DDC, profile, store, edit)
    LibraryCard(
        "Impulse response", SonaraIcons.Effects,
        "Tone from .irs or .wav files. Reverb, echo and stereo effects are not included. " +
            "To try some, tap Get starter kit, then add the downloaded .zip here. It comes from JackHack96's EasyEffects-Presets on GitHub.",
        CurveKind.IRS, profile, store, edit,
    ) { OutlinedButton({ openPage(STARTER_KIT) }) { Text("Get starter kit") } }
    LibraryCard(
        "AutoEq", SonaraIcons.Curve,
        "Headphone corrections from AutoEq. Parametric files replace the filters in Parametric EQ; graphic files are listed here.",
        CurveKind.GRAPHIC, profile, store, edit,
    ) { OutlinedButton({ openPage("https://autoeq.app") }) { Text("Get AutoEq") } }
    ExportCard(profile)
}

/** Imported curves of one [kind] to choose from. Any supported file can be added from any card; it goes where it belongs. */
@Composable
private fun LibraryCard(
    title: String,
    icon: ImageVector,
    about: String,
    kind: CurveKind,
    profile: AudioProfile,
    store: SettingsStore,
    edit: Edit,
    moreButtons: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by store.flow.collectAsStateWithLifecycle()
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<ImportedCurve?>(null) }
    val used = profile.imports.find { it.kind == kind && it.enabled }
    // A preset can use a curve that is not in the library, for example one from a backup.
    val curves = settings.library.filter { it.kind == kind }.let { if (used == null || used in it) it else it + used }

    fun use(curve: ImportedCurve?) {
        used?.let { old -> store.update { it.addCurves(listOf(old)) } }
        edit("use $kind ${curve?.name}") {
            if (curve != null) it.withImport(ImportResult.Curve(curve)) else it.copy(imports = it.imports.filter { i -> i.kind != kind })
        }
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            busy = true
            val results = uris.flatMap { context.importFrom(it) }
            val before = store.flow.value.library.size
            val found = results.filterIsInstance<ImportResult.Curve>().map { it.curve }
            store.update { it.addCurves(found) }
            val added = store.flow.value.library.size - before
            val only = results.singleOrNull()
            when {
                only is ImportResult.Curve -> {
                    val curve = store.flow.value.named(only.curve)
                    edit("import ${curve.name}") { it.withImport(ImportResult.Curve(curve)) }
                    message = if (curve.kind == kind) null else "This is a different type of file, so it is in the ${curve.kind.label} card."
                }
                only is ImportResult.Filters -> {
                    edit("import filters") { it.withImport(only) }
                    message = describe(only)
                }
                only is ImportResult.Failed -> message = only.reason
                else -> message = buildString {
                    append("Added $added. Tap one to use it.")
                    if (found.size > added) append(" ${found.size - added} were already listed or did not fit.")
                    val unused = results.size - found.size
                    if (unused > 0) append(" $unused could not be added. Open AutoEq parametric files one at a time.")
                }
            }
            busy = false
        }
    }
    HomeCard(title, icon) {
        Text(about)
        if (curves.isNotEmpty()) {
            Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()).selectableGroup()) {
                CurveRow("None", used == null, { use(null) })
                curves.forEach { curve -> CurveRow(curve.name, curve == used, { use(curve) }, { deleting = curve }) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // These files have no registered type, so every file has to be offered.
            Button({ pick.launch(arrayOf("*/*")) }, enabled = !busy) { Text(if (busy) "Reading…" else "Add files") }
            moreButtons()
        }
        message?.let { Text(it) }
    }
    deleting?.let { curve ->
        ConfirmDialog(
            "Delete ${curve.name}?", "It is removed from this list and the current sound. Presets that use it keep working.", "Delete",
            onDismiss = { deleting = null },
        ) {
            if (curve == used) edit("delete ${curve.name}") { p -> p.copy(imports = p.imports.filter { it.kind != kind }) }
            store.update { it.deleteCurve(curve) }
        }
    }
}

@Composable
private fun CurveRow(name: String, selected: Boolean, onSelect: () -> Unit, onDelete: (() -> Unit)? = null) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected, role = Role.RadioButton, onClick = onSelect),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    RadioButton(selected, onClick = null)
    Text(name, Modifier.weight(1f))
    if (onDelete != null) IconButton(onDelete) { Icon(SonaraIcons.Delete, "Delete $name") }
}

@Composable
private fun ExportCard(profile: AudioProfile) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }

    @Composable
    fun saver(text: () -> String) = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) scope.launch { message = if (context.write(uri, text())) "Saved." else "The file could not be saved." }
    }
    val parametric = saver { profile.toParametricText() }
    val graphic = saver { profile.toGraphicText() }
    HomeCard("Export for AutoEq apps", SonaraIcons.Backup) {
        Text("Parametric keeps your filters. Graphic holds the whole curve, imports included. Neither has compressor or limiter settings.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ parametric.launch("Sonara ParametricEQ.txt") }) { Text("Parametric") }
            OutlinedButton({ graphic.launch("Sonara GraphicEQ.txt") }) { Text("Graphic") }
        }
        message?.let { Text(it) }
    }
}

private fun describe(result: ImportResult.Filters) = buildString {
    append("Loaded ${result.filters.size} filters into Parametric EQ, replacing the ones there.")
    if (result.skipped > 0) append(" ${result.skipped} could not be used.")
}

private suspend fun Context.importFrom(uri: Uri): List<ImportResult> = withContext(Dispatchers.Default) {
    val bytes = readBytes(uri, MAX_IMPORT_BYTES)
        ?: return@withContext listOf(ImportResult.Failed("The file could not be read, or is too large."))
    importSounds(displayName(uri), bytes)
}

private fun Context.displayName(uri: Uri): String = runCatching {
    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    }
}.getOrNull() ?: "Imported"

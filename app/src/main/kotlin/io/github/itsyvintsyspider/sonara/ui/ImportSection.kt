package io.github.itsyvintsyspider.sonara.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import io.github.itsyvintsyspider.sonara.core.AudioProfile
import io.github.itsyvintsyspider.sonara.core.CurveKind
import io.github.itsyvintsyspider.sonara.core.ImportResult
import io.github.itsyvintsyspider.sonara.core.MAX_IMPORT_BYTES
import io.github.itsyvintsyspider.sonara.core.importSound
import io.github.itsyvintsyspider.sonara.core.toGraphicText
import io.github.itsyvintsyspider.sonara.core.toParametricText
import io.github.itsyvintsyspider.sonara.core.withImport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ImportSection(profile: AudioProfile, edit: Edit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            val result = context.importFrom(uri)
            if (result !is ImportResult.Failed) edit("import $uri") { it.withImport(result) }
            message = describe(result)
            busy = false
        }
    }
    HomeCard("Import", SonaraIcons.Backup) {
        Text("Open a ViPER DDC (.vdc), impulse response (.irs or .wav), or AutoEq file. Undo takes it back.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // These files have no registered type, so every file has to be offered.
            Button({ pick.launch(arrayOf("*/*")) }, enabled = !busy) { Text(if (busy) "Reading…" else "Open file") }
            OutlinedButton({
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, "https://autoeq.app".toUri())) }
            }) { Text("Get AutoEq") }
        }
        message?.let { Text(it) }
        profile.imports.forEach { curve ->
            SwitchRow(curve.name, curve.kind.label, curve.enabled) { on ->
                edit("import ${curve.kind}") { p ->
                    p.copy(imports = p.imports.map { if (it.kind == curve.kind) it.copy(enabled = on) else it })
                }
            }
            if (curve.kind == CurveKind.IRS) {
                Text("Tone only. Reverb, echo and stereo effects are not included.", style = MaterialTheme.typography.bodySmall)
            }
            TextButton({ edit("remove ${curve.kind}") { p -> p.copy(imports = p.imports.filter { it.kind != curve.kind }) } }) {
                Text("Remove ${curve.name}")
            }
        }
    }
    ExportCard(profile)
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
    HomeCard("Export for AutoEq apps", SonaraIcons.Curve) {
        Text("Parametric keeps your filters. Graphic holds the whole curve, imports included. Neither has compressor or limiter settings.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ parametric.launch("Sonara ParametricEQ.txt") }) { Text("Parametric") }
            OutlinedButton({ graphic.launch("Sonara GraphicEQ.txt") }) { Text("Graphic") }
        }
        message?.let { Text(it) }
    }
}

private fun describe(result: ImportResult): String = when (result) {
    is ImportResult.Failed -> result.reason
    is ImportResult.Curve -> "Added ${result.curve.name}."
    is ImportResult.Filters -> buildString {
        append("Loaded ${result.filters.size} filters into Parametric EQ, replacing the ones there.")
        if (result.skipped > 0) append(" ${result.skipped} could not be used.")
    }
}

private suspend fun Context.importFrom(uri: Uri): ImportResult = withContext(Dispatchers.Default) {
    val bytes = readBytes(uri, MAX_IMPORT_BYTES) ?: return@withContext ImportResult.Failed("The file could not be read, or is too large.")
    importSound(displayName(uri), bytes)
}

private fun Context.displayName(uri: Uri): String = runCatching {
    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    }
}.getOrNull() ?: "Imported"

package io.github.itsyvintsyspider.sonara.ui

import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.provider.Settings as SystemSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.unit.dp
import io.github.itsyvintsyspider.sonara.core.Mode
import io.github.itsyvintsyspider.sonara.core.Settings
import io.github.itsyvintsyspider.sonara.core.UiMode
import io.github.itsyvintsyspider.sonara.core.quietFilters
import io.github.itsyvintsyspider.sonara.core.widgetChoices
import io.github.itsyvintsyspider.sonara.engine.SonaraService
import io.github.itsyvintsyspider.sonara.sonara
import io.github.itsyvintsyspider.sonara.widget.SmallWidget
import io.github.itsyvintsyspider.sonara.widget.WideWidget
import io.github.itsyvintsyspider.sonara.widget.WidgetPresetsActivity
import io.github.itsyvintsyspider.sonara.widget.wideWidgets
import kotlinx.coroutines.launch

@Composable
fun ChooseViewScreen(onChoose: (UiMode) -> Unit) {
    ScreenScaffold("Choose your view", onBack = null) {
        SectionCard("Simple") {
            Text("Presets and four sliders: bass, clarity, vocals and loudness.")
            Button({ onChoose(UiMode.SIMPLE) }, Modifier.fillMaxWidth()) { Text("Use Simple") }
        }
        SectionCard("Advanced") {
            Text("Parametric and graphic EQ with a draggable curve, compressor, multiband compressor, limiter and exact values.")
            Button({ onChoose(UiMode.ADVANCED) }, Modifier.fillMaxWidth()) { Text("Use Advanced") }
        }
        Text("You can switch at any time in Settings. Your sound stays the same.")
    }
}

@Composable
fun SettingsScreen(
    settings: Settings,
    output: String?,
    update: ((Settings) -> Settings) -> Unit,
    open: (Screen) -> Unit,
    onBack: () -> Unit,
) {
    ScreenScaffold("Settings", onBack) {
        SectionCard("Look and feel", SonaraIcons.Palette) {
            Text("Theme, colours and text")
            Button({ open(Screen.LOOK) }) { Text("Customise") }
        }
        SectionCard("View", SonaraIcons.View) {
            ChoiceRow(UiMode.entries, settings.uiMode, { if (it == UiMode.SIMPLE) "Simple" else "Advanced" }) { mode ->
                update { it.copy(uiMode = mode) }
            }
        }
        WidgetCard(settings)
        ScheduleCard(settings, update)
        SectionCard("Listening tests", SonaraIcons.Hearing) {
            Text("Hearing test makes a preset for your ears and headphones. Blind A/B shows which of two sounds you really prefer.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ open(Screen.HEARING) }) { Text("Hearing test") }
                OutlinedButton({ open(Screen.BLIND) }) { Text("Blind A/B") }
            }
        }
        SectionCard("Mode", SonaraIcons.Route) {
            ChoiceRow(Mode.entries, settings.mode, { if (it == Mode.LEGACY) "Legacy" else "Non-Legacy" }) { mode ->
                update { it.copy(mode = mode) }
            }
            Text(
                if (settings.mode == Mode.LEGACY) {
                    "One effect on all audio. Android has deprecated this and some phones ignore it."
                } else {
                    "Separate effects, only for the apps you add."
                },
            )
        }
        SectionCard("Outputs", SonaraIcons.Output) {
            SwitchRow(
                "Separate sound for each output",
                "Speaker, wired and each Bluetooth device keep their own sound. Now playing through: ${output ?: "unknown"}",
                settings.perOutput,
            ) { on -> update { it.copy(perOutput = on) } }
            OutlinedButton({ open(Screen.HEADPHONES) }) { Text("Headphone correction") }
        }
        QuietCard(settings, update)
        BackupCard(settings, update)
        NotificationCard()
        SectionCard("Help", SonaraIcons.Help) {
            Text("Something not working? Report it from Diagnostics.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ open(Screen.SETUP) }) { Text("Permissions") }
                OutlinedButton({ open(Screen.DIAGNOSTICS) }) { Text("Diagnostics") }
            }
        }
    }
}

/** Android raises the status notification again if the app minimises it, so only the user can. Gone once they have. */
@Composable
private fun NotificationCard() {
    val context = LocalContext.current
    var shown by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        val channel = context.getSystemService(NotificationManager::class.java).getNotificationChannel(SonaraService.CHANNEL)
        shown = channel != null && channel.importance > NotificationManager.IMPORTANCE_MIN
        onPauseOrDispose { }
    }
    if (!shown) return
    SectionCard("Status notification", SonaraIcons.View) {
        Text("Android needs it while effects are on. To keep it out of the way, choose Silent and then Minimise.")
        OutlinedButton({
            val page = Intent(SystemSettings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(SystemSettings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(SystemSettings.EXTRA_CHANNEL_ID, SonaraService.CHANNEL)
            runCatching { context.startActivity(page) }
        }) { Text("Open its settings") }
    }
}

@Composable
private fun WidgetCard(settings: Settings) {
    val context = LocalContext.current
    val widgets = remember { AppWidgetManager.getInstance(context) }
    var wide by remember { mutableStateOf(emptyList<Int>()) }
    LifecycleResumeEffect(Unit) {
        wide = wideWidgets(context)
        onPauseOrDispose { }
    }
    // Some home screens can only add widgets from their own menu.
    val canAdd = widgets?.isRequestPinAppWidgetSupported == true
    if (!canAdd && wide.isEmpty()) return
    fun add(widget: Class<*>) = widgets?.requestPinAppWidget(ComponentName(context, widget), null, null)
    SectionCard("Home screen widget", SonaraIcons.View) {
        Text("Switch presets and turn effects on or off from your home screen.")
        if (canAdd) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ add(SmallWidget::class.java) }) { Text("Add small") }
                OutlinedButton({ add(WideWidget::class.java) }) { Text("Add wide") }
            }
        }
        if (wide.isNotEmpty()) Text("Presets on your wide widgets. Tap to change them.")
        wide.forEach { id ->
            OutlinedButton({ context.startActivity(WidgetPresetsActivity.intent(context, id)) }) {
                Text(settings.widgetChoices(id).joinToString())
            }
        }
    }
}

@Composable
private fun QuietCard(settings: Settings, update: ((Settings) -> Settings) -> Unit) {
    val attenuation by LocalContext.current.sonara.output.attenuationDb.collectAsStateWithLifecycle()
    SectionCard("Quiet listening", SonaraIcons.Loudness) {
        SwitchRow(
            "Fuller sound at low volume",
            "Ears hear less bass and treble when it is quiet. This adds a little back as you turn the volume down.",
            settings.quietListening,
        ) { on -> update { it.copy(quietListening = on) } }
        if (settings.quietListening) {
            val bass = remember(attenuation) { quietFilters(attenuation).firstOrNull()?.gainDb ?: 0f }
            Text(if (bass == 0f) "Nothing added at this volume." else "Bass at this volume: +${formatted(bass, 1)} dB")
        }
    }
}

@Composable
private fun BackupCard(settings: Settings, update: ((Settings) -> Settings) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<Settings?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            message = if (context.write(uri, settings.toJson())) "Backup saved." else "The backup could not be saved."
        }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            pending = context.readBytes(uri, MAX_BACKUP_BYTES)?.decodeToString()?.takeIf(Settings::isBackup)?.let(Settings::fromJson)
            message = if (pending == null) "That is not a Sonara backup." else null
        }
    }
    SectionCard("Backup", SonaraIcons.Backup) {
        Text("Saves your sounds, presets and app choices to a file. It includes app and audio device names.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ save.launch("sonara-backup.json") }) { Text("Back up") }
            OutlinedButton({ load.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) { Text("Restore") }
        }
        message?.let { Text(it) }
    }
    pending?.let { backup ->
        ConfirmDialog(
            "Replace your settings?", "Your current sounds, presets and app choices are replaced by the backup. This cannot be undone.",
            "Replace", { pending = null },
        ) {
            update { it.restoredFrom(backup) }
            message = "Backup restored."
        }
    }
}

private const val MAX_BACKUP_BYTES = 8_000_000

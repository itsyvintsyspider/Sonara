package io.github.itsyvintsyspider.sonara.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.itsyvintsyspider.sonara.Settings
import io.github.itsyvintsyspider.sonara.core.Mode
import io.github.itsyvintsyspider.sonara.core.ToneShape
import io.github.itsyvintsyspider.sonara.setup.PermissionStatus
import io.github.itsyvintsyspider.sonara.sonara
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    settings: Settings,
    permissions: PermissionStatus,
    update: ((Settings) -> Settings) -> Unit,
    open: (Screen) -> Unit,
) {
    val statuses by LocalContext.current.sonara.engine.statuses.collectAsStateWithLifecycle()

    ScreenScaffold("Sonara", onBack = null) {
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

        SectionCard("Effects") {
            SwitchRow("Sonara", if (settings.enabled) "On" else "Off", settings.enabled) { on ->
                update { it.copy(enabled = on, bypassed = false) }
            }
            if (settings.enabled) {
                OutlinedButton({ update { it.copy(bypassed = !it.bypassed) } }) {
                    Text(if (settings.bypassed) "Resume effects" else "Bypass for now")
                }
            }
        }

        SectionCard("Mode") {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Mode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = settings.mode == mode,
                        onClick = { update { it.copy(mode = mode) } },
                        shape = SegmentedButtonDefaults.itemShape(index, Mode.entries.size),
                    ) { Text(if (mode == Mode.LEGACY) "Legacy" else "Non-Legacy") }
                }
            }
            if (settings.mode == Mode.LEGACY) {
                Text("One effect on all audio. Android has deprecated this and some phones ignore it.")
            } else {
                Text("Separate effects, only for the apps you add.")
                Button({ open(Screen.APPS) }) { Text("Choose apps (${settings.selectedApps.size})") }
            }
        }

        SectionCard("Sound check") {
            SwitchRow(
                "Muffle test", "Cuts the treble so you can hear whether effects reach your audio",
                settings.muffleTest,
            ) { on -> update { it.copy(muffleTest = on) } }
            Text("Preamp: ${String.format(LocalConfiguration.current.locales[0], "%.1f", settings.preampDb)} dB")
            Slider(
                value = settings.preampDb,
                onValueChange = { db -> update { it.copy(preampDb = (db * 2).roundToInt() / 2f) } },
                valueRange = ToneShape.MIN_PREAMP_DB..0f,
                modifier = Modifier.semantics { contentDescription = "Preamp in decibels" },
            )
        }

        SectionCard("What is attached") {
            when {
                !settings.enabled -> Text("Nothing. Effects are off.")
                settings.bypassed -> Text("Nothing. Effects are bypassed.")
                statuses.isEmpty() && settings.mode == Mode.NON_LEGACY ->
                    Text("Nothing yet. Start playback in an app you added; some apps need a restart.")
                statuses.isEmpty() -> Text("Nothing yet.")
                else -> StatusList(statuses)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ open(Screen.DIAGNOSTICS) }) { Text("Diagnostics") }
                OutlinedButton({ open(Screen.SETUP) }) { Text("Permissions") }
            }
        }
    }
}

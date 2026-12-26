package io.github.itsyvintsyspider.sonara.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.itsyvintsyspider.sonara.core.HeadphoneEntry
import io.github.itsyvintsyspider.sonara.core.Settings
import io.github.itsyvintsyspider.sonara.core.loadHeadphones
import io.github.itsyvintsyspider.sonara.core.search
import io.github.itsyvintsyspider.sonara.engine.OutputMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Finds the correction for the [connected] headphones, and lists the ones chosen for others. */
@Composable
fun HeadphonesScreen(settings: Settings, connected: String?, update: ((Settings) -> Settings) -> Unit, onBack: () -> Unit) {
    val all by produceState<List<HeadphoneEntry>?>(null) { value = withContext(Dispatchers.IO) { loadHeadphones() } }
    var query by rememberSaveable(connected) { mutableStateOf("") }
    var suggested by rememberSaveable(connected) { mutableStateOf(false) }
    LaunchedEffect(all, connected) {
        // Bluetooth headphones usually call themselves by their model name.
        val list = all ?: return@LaunchedEffect
        if (!suggested && connected != null && query.isEmpty() && list.search(connected).isNotEmpty()) query = connected
        suggested = true
    }
    val found = remember(all, query) { all?.search(query).orEmpty() }
    val remove: (String) -> Unit = { output -> update { it.copy(headphones = it.headphones - output) } }

    ScreenScaffold("Headphones", onBack, scrolls = false) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (connected == null) {
                item { Text("Connect your headphones first, so Sonara knows which ones to correct.") }
            } else {
                item { ConnectedCard(settings, connected, update) { remove(connected) } }
                item {
                    OutlinedTextField(
                        query, { query = it }, Modifier.fillMaxWidth(),
                        label = { Text("Search your headphone model") }, singleLine = true,
                    )
                }
                if (all == null) item { Text("Loading headphones…") }
                if (all != null && query.isNotBlank() && found.isEmpty()) {
                    item { Text("No match. Try only the brand, or only the model number.") }
                }
                items(found.take(MAX_SHOWN)) { entry ->
                    Column(
                        Modifier.fillMaxWidth().clickable(role = Role.Button) {
                            val chosen = entry.load()
                            update { it.copy(headphones = it.headphones + (connected to chosen)) }
                        }.padding(vertical = 8.dp),
                    ) {
                        Text(entry.name)
                        Text("${entry.kind}, measured by ${entry.measuredBy}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (found.size > MAX_SHOWN) item { Text("${found.size - MAX_SHOWN} more. Keep typing to narrow it down.") }
            }
            val others = settings.headphones.filterKeys { it != connected }.toList()
            if (others.isNotEmpty()) {
                item {
                    SectionCard("Not connected now", SonaraIcons.Output) {
                        others.forEach { (output, headphones) ->
                            Text("$output: ${headphones.name}${headphones.strengthNote}")
                            OutlinedButton({ remove(output) }) { Text("Remove") }
                        }
                    }
                }
            }
            item { Text("Corrections from AutoEq by Jaakko Pasanen.", style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun ConnectedCard(settings: Settings, connected: String, update: ((Settings) -> Settings) -> Unit, onRemove: () -> Unit) {
    val correction = settings.headphones[connected]
    SectionCard(connected, SonaraIcons.Output) {
        if (correction == null) {
            Text("Pick your model below to even out its sound. It may play a little quieter, to avoid distortion.")
        } else {
            Text("Corrected as ${correction.name}, measured by ${correction.measuredBy}. This stays on with every preset.")
            ValueSlider("Strength", correction.strength, 0f..100f, "%", decimals = 0) { strength ->
                update { it.copy(headphones = it.headphones + (connected to correction.copy(strength = strength))) }
            }
            OutlinedButton(onRemove) { Text("Remove correction") }
        }
        if (connected == OutputMonitor.WIRED) Text("Android cannot tell wired headphones apart, so all of them share this.")
        SwitchRow(
            "Separate sound for each output", "Keeps its own preset for these headphones, the speaker and every other output.",
            settings.perOutput,
        ) { on -> update { it.copy(perOutput = on) } }
    }
}

/** On the main page while headphones are connected. */
@Composable
fun HeadphonesCard(settings: Settings, connected: String, open: (Screen) -> Unit) {
    val correction = settings.headphones[connected]
    HomeCard("Headphones", SonaraIcons.Output) {
        Text(if (correction == null) connected else "$connected, corrected as ${correction.name}${correction.strengthNote}")
        if (correction == null) {
            Button({ open(Screen.HEADPHONES) }) { Text("Find your model") }
        } else {
            OutlinedButton({ open(Screen.HEADPHONES) }) { Text("Change") }
        }
    }
}

private const val MAX_SHOWN = 50

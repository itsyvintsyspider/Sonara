package io.github.itsyvintsyspider.sonara.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.itsyvintsyspider.sonara.core.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class InstalledApp(val packageName: String, val label: String)

@Composable
fun AppsScreen(settings: Settings, update: ((Settings) -> Settings) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    val initiallySelected = remember { settings.selectedApps }
    val apps by produceState<List<InstalledApp>?>(null) {
        value = withContext(Dispatchers.IO) { context.installedApps() }
            .sortedWith(compareBy({ it.packageName !in initiallySelected }, { it.label.lowercase() }))
    }

    ScreenScaffold("Choose apps", onBack, scrolls = false) {
        OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth(),
            label = { Text("Search apps") }, singleLine = true,
        )
        val shown = apps?.filter {
            it.label.contains(query.trim(), ignoreCase = true) || it.packageName.contains(query.trim(), ignoreCase = true)
        }
        when {
            shown == null -> Text("Loading apps…")
            shown.isEmpty() -> Text("No apps match.")
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                items(shown, key = { it.packageName }) { app ->
                    val pkg = app.packageName
                    Column {
                        SwitchRow(app.label, pkg, pkg in settings.selectedApps, leading = { AppIcon(pkg) }) { on ->
                            update { it.copy(selectedApps = if (on) it.selectedApps + pkg else it.selectedApps - pkg) }
                        }
                        if (pkg in settings.selectedApps) {
                            ChoiceRow(
                                listOf(null) + settings.presets.map { it.name }, settings.appPresets[pkg], { it ?: "Main sound" },
                            ) { name ->
                                update { it.copy(appPresets = if (name == null) it.appPresets - pkg else it.appPresets + (pkg to name)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun Context.installedApps(): List<InstalledApp> =
    packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .map { it.activityInfo.applicationInfo }
        .distinctBy { it.packageName }
        .filter { it.packageName != packageName }
        .map { InstalledApp(it.packageName, it.loadLabel(packageManager).toString()) }

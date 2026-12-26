package io.github.itsyvintsyspider.sonara.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.itsyvintsyspider.sonara.BuildConfig
import io.github.itsyvintsyspider.sonara.core.AttachState
import io.github.itsyvintsyspider.sonara.core.DiagnosticsInput
import io.github.itsyvintsyspider.sonara.core.EffectStatus
import io.github.itsyvintsyspider.sonara.core.ISSUES_URL
import io.github.itsyvintsyspider.sonara.core.Settings
import io.github.itsyvintsyspider.sonara.core.diagnosticsReport
import io.github.itsyvintsyspider.sonara.core.newIssueUrl
import io.github.itsyvintsyspider.sonara.engine.EffectEngine
import io.github.itsyvintsyspider.sonara.setup.PermissionStatus
import io.github.itsyvintsyspider.sonara.sonara

@Composable
fun DiagnosticsScreen(
    settings: Settings,
    permissions: PermissionStatus,
    update: ((Settings) -> Settings) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val engine = context.sonara.engine
    val output by context.sonara.output.current.collectAsStateWithLifecycle()
    val statuses by engine.statuses.collectAsStateWithLifecycle()
    val events by engine.events.collectAsStateWithLifecycle()
    val supported = remember { EffectEngine.isSupported() }
    val report = diagnosticsReport(
        DiagnosticsInput(
            appVersion = BuildConfig.VERSION_NAME,
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidVersion = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            enabled = settings.enabled,
            bypassed = settings.bypassed,
            mode = settings.mode,
            selectedAppCount = settings.selectedApps.size,
            headphoneCorrection = output in settings.headphones,
            quietListening = settings.quietListening,
            permissions = mapOf(
                "DUMP" to permissions.dump,
                "Notifications" to permissions.notifications,
                "Background use" to permissions.battery,
            ),
            dynamicsProcessingAvailable = supported,
            statuses = statuses,
            events = events,
        ),
    )

    ScreenScaffold("Diagnostics", onBack) {
        if (statuses.isNotEmpty()) SectionCard("Attached now") { StatusList(statuses) }
        SectionCard("Sound check") {
            SwitchRow(
                "Muffle test", "Cuts the treble so you can hear whether effects reach your audio. Turns off when Sonara restarts.",
                settings.muffleTest,
            ) { on -> update { it.copy(muffleTest = on) } }
        }
        SectionCard("Found a problem?", SonaraIcons.Help) {
            Text(
                "Opens a new issue on GitHub in your browser, with the report below filled in. Add what went wrong, then submit it. " +
                    "Issues are public, and you need a free GitHub account.",
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ context.reportIssue(report) }) { Text("Report on GitHub") }
                OutlinedButton({ context.openPage(ISSUES_URL) }) { Text("See issues") }
            }
            Text("The report is also copied, in case you need to paste it.", style = MaterialTheme.typography.bodySmall)
        }
        SectionCard("Report") {
            Text("This is exactly what will be shared. App names are left out.")
            SelectionContainer {
                Text(report, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            }
            OutlinedButton({ context.share(report) }) { Text("Share report") }
        }
    }
}

/** Without [showActive], working apps are listed by name alone; problems are always spelled out. */
@Composable
fun StatusList(statuses: List<EffectStatus>, showActive: Boolean = true) {
    val context = LocalContext.current
    statuses.forEach { status ->
        val name = status.target.packageName?.let { pkg -> remember(pkg) { context.appLabel(pkg) } } ?: "All audio"
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            status.target.packageName?.let { AppIcon(it, 24.dp) }
            Text(
                if (status.state == AttachState.ACTIVE && !showActive) name
                else "$name: ${status.state.label}${status.detail?.let { " ($it)" }.orEmpty()}",
                color = if (status.state == AttachState.ACTIVE) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        }
    }
}

fun Context.appLabel(packageName: String) = runCatching {
    packageManager.getApplicationInfo(packageName, 0).loadLabel(packageManager).toString()
}.getOrDefault(packageName)

private fun Context.reportIssue(report: String) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Sonara report", report))
    openPage(newIssueUrl(report))
}

private fun Context.openPage(url: String) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
        .onFailure { Toast.makeText(this, "No browser found", Toast.LENGTH_SHORT).show() }
}

private fun Context.share(report: String) = startActivity(
    Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report), null),
)

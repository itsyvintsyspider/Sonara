package io.github.itsyvintsyspider.sonara.core

enum class AttachState(val label: String) {
    ACTIVE("Active"),
    NOT_CONFIRMED("Attached, but the device did not keep the settings"),
    NO_CONTROL("Another app has control"),
    FAILED("Failed to attach"),
}

data class EffectStatus(val target: Target, val state: AttachState, val detail: String? = null)

data class DiagnosticsInput(
    val appVersion: String,
    val deviceModel: String,
    val androidVersion: String,
    val enabled: Boolean,
    val bypassed: Boolean,
    val mode: Mode,
    val selectedAppCount: Int,
    val headphoneCorrection: Boolean,
    val quietListening: Boolean,
    val permissions: Map<String, Boolean>,
    val dynamicsProcessingAvailable: Boolean,
    val statuses: List<EffectStatus>,
    val events: List<String>,
)

/** Apps are numbered, not named: which apps someone listens with is personal. */
fun diagnosticsReport(input: DiagnosticsInput): String = buildString {
    val appNumbers = input.statuses.mapNotNull { it.target.packageName }.distinct()
        .withIndex().associate { (i, pkg) -> pkg to "App ${i + 1}" }
    appendLine("Sonara ${input.appVersion} diagnostics")
    appendLine("Device: ${input.deviceModel}")
    appendLine("Android: ${input.androidVersion}")
    appendLine("Effects on: ${yesNo(input.enabled)}, bypassed: ${yesNo(input.bypassed)}")
    appendLine("Mode: ${if (input.mode == Mode.LEGACY) "Legacy (session 0)" else "Non-Legacy (per app)"}")
    appendLine("Apps selected: ${input.selectedAppCount}")
    appendLine("Headphone correction: ${yesNo(input.headphoneCorrection)}, quiet listening: ${yesNo(input.quietListening)}")
    appendLine()
    appendLine("Permissions")
    input.permissions.forEach { (name, granted) -> appendLine("- $name: ${if (granted) "granted" else "missing"}") }
    appendLine()
    appendLine("DynamicsProcessing available: ${yesNo(input.dynamicsProcessingAvailable)}")
    appendLine()
    appendLine("Attached effects")
    if (input.statuses.isEmpty()) appendLine("- none")
    input.statuses.forEach { status ->
        val name = status.target.packageName?.let(appNumbers::getValue) ?: "All audio"
        appendLine("- $name, session ${status.target.sessionId}: ${status.state.label}${status.detail?.let { " ($it)" }.orEmpty()}")
    }
    appendLine()
    appendLine("Recent events")
    if (input.events.isEmpty()) appendLine("- none")
    input.events.forEach { appendLine("- $it") }
}

private fun yesNo(value: Boolean) = if (value) "yes" else "no"

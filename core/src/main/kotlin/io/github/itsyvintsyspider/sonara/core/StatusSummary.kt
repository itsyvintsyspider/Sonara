package io.github.itsyvintsyspider.sonara.core

/** What the notification says: a headline, and one line per app when there are several. */
data class StatusSummary(val title: String, val text: String, val lines: List<String> = emptyList())

fun statusSummary(
    settings: Settings,
    output: String?,
    statuses: List<EffectStatus>,
    appLabel: (packageName: String) -> String,
): StatusSummary {
    if (settings.bypassed) return StatusSummary("Effects bypassed", "Your audio is unchanged")
    val apps = statuses.map { status ->
        val name = status.target.packageName?.let(appLabel) ?: "All audio"
        name to if (status.state == AttachState.ACTIVE) {
            "${settings.soundName(output, status.target.packageName)} \u00b7 Active"
        } else {
            status.state.label
        }
    }.distinct()
    return when (apps.size) {
        0 -> StatusSummary(
            "Ready",
            "${settings.soundName(output, null)} \u00b7 " +
                if (settings.mode == Mode.LEGACY) "Nothing attached" else "Waiting for your apps to play",
        )
        1 -> StatusSummary(apps[0].first, apps[0].second)
        else -> StatusSummary(
            apps.map { it.first }.distinct().joinToString(), "Effects on", apps.map { (name, detail) -> "$name: $detail" },
        )
    }
}

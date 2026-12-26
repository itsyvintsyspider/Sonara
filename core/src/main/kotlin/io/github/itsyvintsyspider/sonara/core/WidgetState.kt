package io.github.itsyvintsyspider.sonara.core

/** Everything the home screen widgets show. They are only redrawn when this changes. */
data class WidgetState(
    val ready: Boolean,
    val on: Boolean,
    val bypassed: Boolean,
    val sound: String,
    /** Presets to pick from directly. */
    val choices: List<String>,
    val look: Look,
) {
    val status: String
        get() = when {
            !ready -> "Tap to set up"
            !on -> "Off"
            bypassed -> "Bypassed"
            else -> "On"
        }

    companion object {
        const val CHOICES = 3
    }
}

/** Presets for one widget: those picked for it, or else the first few. */
fun Settings.widgetChoices(widget: Int?): List<String> =
    widgetPresets[widget]?.filter { name -> presets.any { it.name == name } }?.takeIf { it.isNotEmpty() }
        ?: orderedPresets.take(WidgetState.CHOICES).map { it.name }

fun widgetState(settings: Settings, output: String?, widget: Int? = null) = WidgetState(
    ready = settings.setupDone,
    on = settings.enabled,
    bypassed = settings.enabled && settings.bypassed,
    sound = if (settings.setupDone) settings.soundName(output, null) else "Sonara",
    choices = settings.widgetChoices(widget),
    look = settings.look,
)

package io.github.itsyvintsyspider.sonara.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.itsyvintsyspider.sonara.SettingsStore
import io.github.itsyvintsyspider.sonara.core.Mode
import io.github.itsyvintsyspider.sonara.core.Room
import io.github.itsyvintsyspider.sonara.core.Space
import io.github.itsyvintsyspider.sonara.core.Tuning
import io.github.itsyvintsyspider.sonara.sonara

/** The same in Simple and Advanced. */
@Composable
fun SpaceCard(tuning: Tuning, store: SettingsStore) {
    val report by LocalContext.current.sonara.engine.spaceReport.collectAsStateWithLifecycle()
    val legacy = LocalCardFolds.current.settings.mode == Mode.LEGACY
    val space = tuning.profile.space
    fun set(control: String, change: (Space) -> Space) = store.tune(control) { it.withSpace(change(it.profile.space)) }

    HomeCard("Reverb and widening", SonaraIcons.Reverb) {
        ValueSlider("Reverb", space.reverb, 0f..100f, "%", decimals = 0) { v -> set("reverb") { it.copy(reverb = v) } }
        ChoiceRow(Room.entries, space.room, { it.label }) { room -> set("room") { it.copy(room = room) } }
        Text(space.room.detail, style = MaterialTheme.typography.bodySmall)
        Problem(report.reverb)
        ValueSlider("Widening (headphones)", space.width, 0f..100f, "%", decimals = 0) { v -> set("widening") { it.copy(width = v) } }
        Text("Makes music sound wider. Does nothing on speakers.", style = MaterialTheme.typography.bodySmall)
        Problem(if (legacy) ONLY_NON_LEGACY else report.widening)
    }
}

@Composable
private fun Problem(text: String?) {
    if (text != null) Text(text, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
}

private const val ONLY_NON_LEGACY = "Both only work in Non-Legacy mode. You can change the mode in Settings."

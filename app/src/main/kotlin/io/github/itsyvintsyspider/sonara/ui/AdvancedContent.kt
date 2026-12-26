package io.github.itsyvintsyspider.sonara.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import io.github.itsyvintsyspider.sonara.SettingsStore
import io.github.itsyvintsyspider.sonara.core.AudioProfile
import io.github.itsyvintsyspider.sonara.core.Band
import io.github.itsyvintsyspider.sonara.core.Compressor
import io.github.itsyvintsyspider.sonara.core.EqFilter
import io.github.itsyvintsyspider.sonara.core.FilterType
import io.github.itsyvintsyspider.sonara.core.Limiter
import io.github.itsyvintsyspider.sonara.core.Side
import io.github.itsyvintsyspider.sonara.core.Tuning
import io.github.itsyvintsyspider.sonara.core.effectivePreampDb
import kotlin.math.roundToInt

private enum class Section(val label: String) {
    PARAMETRIC("Parametric EQ"), GRAPHIC("Graphic EQ"), LEVELS("Levels"), DYNAMICS("Dynamics"), IMPORT("Import")
}

@Composable
fun AdvancedContent(tuning: Tuning, store: SettingsStore, selected: Int, onSelect: (Int) -> Unit) {
    val profile = tuning.profile
    val edit: (String, (AudioProfile) -> AudioProfile) -> Unit = { control, change ->
        store.tune(control) { it.edited(change) }
    }
    var section by rememberSaveable { mutableStateOf(Section.PARAMETRIC) }

    val added = tuning.sliders.describe()
    if (tuning.custom == null && added.isNotEmpty()) {
        HomeCard("From your Simple sliders", SonaraIcons.Sliders) { added.forEach { Text(it) } }
    }
    ChoiceRow(Section.entries, section, { it.label }) { section = it }
    AnimatedContent(section, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "section") { shown ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (shown) {
                Section.PARAMETRIC ->
                    Parametric(profile, selected.coerceIn(0, maxOf(profile.filters.lastIndex, 0)), onSelect, edit)
                Section.GRAPHIC -> Graphic(profile, edit)
                Section.LEVELS -> {
                    Levels(profile, edit)
                    SpaceCard(tuning, store)
                }
                Section.DYNAMICS -> Dynamics(profile, edit)
                Section.IMPORT -> ImportSection(profile, store, edit)
            }
        }
    }
}

fun AudioProfile.withFilter(index: Int, filter: EqFilter) =
    copy(filters = filters.mapIndexed { i, old -> if (i == index) filter else old })

typealias Edit = (control: String, change: (AudioProfile) -> AudioProfile) -> Unit

@Composable
private fun Parametric(profile: AudioProfile, selected: Int, select: (Int) -> Unit, edit: Edit) {
    HomeCard("Parametric EQ", SonaraIcons.Parametric) {
        ChoiceRow(profile.filters.indices.toList(), selected, { "${it + 1}: ${profile.filters[it].frequencyHz} Hz" }, select)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                {
                    edit("add ${profile.filters.size}") { it.copy(filters = it.filters + EqFilter()) }
                    select(profile.filters.size)
                },
                enabled = profile.filters.size < AudioProfile.MAX_FILTERS,
            ) { Text("Add filter") }
            if (profile.filters.isNotEmpty()) {
                TextButton({
                    edit("remove ${profile.filters.size}") { it.copy(filters = it.filters.filterIndexed { i, _ -> i != selected }) }
                    select(maxOf(selected - 1, 0))
                }) { Text("Remove") }
            }
        }
        val filter = profile.filters.getOrNull(selected)
        if (filter == null) {
            Text("No filters yet. Add one, then drag its point on the curve or use the controls here.")
            return@HomeCard
        }
        val change: (String, EqFilter) -> Unit = { what, new -> edit("$what $selected") { it.withFilter(selected, new) } }
        SwitchRow("Filter ${selected + 1}", null, filter.enabled) { change("enabled", filter.copy(enabled = it)) }
        ChoiceRow(FilterType.entries, filter.type, { it.label }) { change("type", filter.copy(type = it)) }
        ValueSlider(
            "Frequency", filter.frequencyHz.toFloat(), 20f..20000f, " Hz", decimals = 0, logarithmic = true,
        ) { change("frequency", filter.copy(frequencyHz = it.roundToInt())) }
        if (filter.type.hasGain) {
            ValueSlider("Gain", filter.gainDb, EqFilter.GAIN_DB, " dB") { change("gain", filter.copy(gainDb = it)) }
        }
        ValueSlider("Q (higher is narrower)", filter.q, EqFilter.Q, "", decimals = 2, logarithmic = true) {
            change("q", filter.copy(q = it))
        }
        ChoiceRow(Side.entries, filter.side, { it.label }) { change("side", filter.copy(side = it)) }
    }
}

@Composable
private fun Graphic(profile: AudioProfile, edit: Edit) = HomeCard("Graphic EQ", SonaraIcons.Graphic) {
    AudioProfile.GRAPHIC_HZ.forEachIndexed { band, hz ->
        ValueSlider(if (hz < 1000) "$hz Hz" else "${hz / 1000} kHz", profile.graphicDb[band], AudioProfile.GRAPHIC_DB, " dB") { gain ->
            edit("graphic $band") { p -> p.copy(graphicDb = p.graphicDb.mapIndexed { i, old -> if (i == band) gain else old }) }
        }
    }
}

@Composable
private fun Levels(profile: AudioProfile, edit: Edit) {
    HomeCard("Preamp", SonaraIcons.Levels) {
        ValueSlider("Preamp", profile.preampDb, AudioProfile.PREAMP_DB, " dB") { v -> edit("preamp") { it.copy(preampDb = v) } }
        SwitchRow(
            "Auto headroom", "Lowers the preamp to match EQ boosts, so they do not distort. " +
                "Applied now: ${formatted(profile.effectivePreampDb, 1)} dB",
            profile.autoHeadroom,
        ) { on -> edit("headroom") { it.copy(autoHeadroom = on) } }
    }
    HomeCard("Balance", SonaraIcons.Balance) {
        ValueSlider("Left to right", profile.balance * 100, -100f..100f, "%", decimals = 0) { v ->
            edit("balance") { it.copy(balance = v / 100) }
        }
    }
}

@Composable
private fun Dynamics(profile: AudioProfile, edit: Edit) {
    val compressor = profile.compressor
    val setCompressor: (String, Compressor) -> Unit = { what, new -> edit("compressor $what") { it.copy(compressor = new) } }
    HomeCard("Compressor", SonaraIcons.Compressor) {
        SwitchRow("Compressor", "Evens out loud and quiet parts", compressor.enabled) {
            setCompressor("on", compressor.copy(enabled = it))
        }
        CompressorSliders(compressor, setCompressor)
    }
    MultibandCard(profile, edit)

    val limiter = profile.limiter
    val setLimiter: (String, Limiter) -> Unit = { what, new -> edit("limiter $what") { it.copy(limiter = new) } }
    HomeCard(
        "Limiter", SonaraIcons.Limiter,
        pinned = {
            if (!limiter.enabled) {
                Text("Without the limiter, boosts can distort or get suddenly loud.", color = MaterialTheme.colorScheme.error)
            }
        },
    ) {
        SwitchRow("Limiter", "Catches peaks before they distort. Best left on.", limiter.enabled) {
            setLimiter("on", limiter.copy(enabled = it))
        }
        ValueSlider("Threshold", limiter.thresholdDb, Limiter.THRESHOLD_DB, " dB") {
            setLimiter("threshold", limiter.copy(thresholdDb = it))
        }
        ValueSlider("Ratio", limiter.ratio, Limiter.RATIO, ":1") { setLimiter("ratio", limiter.copy(ratio = it)) }
        ValueSlider("Attack", limiter.attackMs, Limiter.ATTACK_MS, " ms", logarithmic = true) {
            setLimiter("attack", limiter.copy(attackMs = it))
        }
        ValueSlider("Release", limiter.releaseMs, Limiter.RELEASE_MS, " ms", decimals = 0, logarithmic = true) {
            setLimiter("release", limiter.copy(releaseMs = it))
        }
        ValueSlider("Output gain", limiter.gainDb, Limiter.GAIN_DB, " dB") { setLimiter("gain", limiter.copy(gainDb = it)) }
        Text(
            "Android processes sound in blocks of about 40 ms, so shorter attack times act the same.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** The same controls as the full range compressor, for one part of the sound at a time. */
@Composable
private fun MultibandCard(profile: AudioProfile, edit: Edit) = HomeCard("Multiband compressor", SonaraIcons.Multiband) {
    var band by rememberSaveable { mutableStateOf(Band.BASS) }
    val compressor = profile.bands[band.ordinal]
    val set: (String, Compressor) -> Unit = { what, new ->
        edit("${band.label} $what") { p -> p.copy(bands = p.bands.mapIndexed { i, old -> if (i == band.ordinal) new else old }) }
    }
    ChoiceRow(Band.entries, band, { if (profile.bands[it.ordinal].enabled) "${it.label}: on" else it.label }) { band = it }
    val from = if (band.ordinal == 0) 20 else Band.entries[band.ordinal - 1].upToHz.toInt()
    SwitchRow("Compress ${band.label.lowercase()}", "$from to ${minOf(band.upToHz.toInt(), 20000)} Hz", compressor.enabled) {
        set("on", compressor.copy(enabled = it))
    }
    CompressorSliders(compressor, set)
    if (profile.compressor.enabled && profile.bands.any { it.enabled }) {
        Text(
            "Android has one compressor per band, so the full range one above is worked into each band and may sound a little different.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun CompressorSliders(compressor: Compressor, set: (String, Compressor) -> Unit) {
    ValueSlider("Threshold", compressor.thresholdDb, Compressor.THRESHOLD_DB, " dB") {
        set("threshold", compressor.copy(thresholdDb = it))
    }
    ValueSlider("Ratio", compressor.ratio, Compressor.RATIO, ":1") { set("ratio", compressor.copy(ratio = it)) }
    ValueSlider("Knee", compressor.kneeDb, Compressor.KNEE_DB, " dB") { set("knee", compressor.copy(kneeDb = it)) }
    ValueSlider("Attack", compressor.attackMs, Compressor.ATTACK_MS, " ms", logarithmic = true) {
        set("attack", compressor.copy(attackMs = it))
    }
    ValueSlider("Release", compressor.releaseMs, Compressor.RELEASE_MS, " ms", decimals = 0, logarithmic = true) {
        set("release", compressor.copy(releaseMs = it))
    }
    ValueSlider("Gain", compressor.gainDb, Compressor.GAIN_DB, " dB") { set("gain", compressor.copy(gainDb = it)) }
}

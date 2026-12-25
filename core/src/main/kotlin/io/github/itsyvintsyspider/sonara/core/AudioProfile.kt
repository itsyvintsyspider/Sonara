package io.github.itsyvintsyspider.sonara.core

import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

@Serializable
data class Compressor(
    val enabled: Boolean = false,
    val attackMs: Float = 20f,
    val releaseMs: Float = 200f,
    val ratio: Float = 2f,
    val thresholdDb: Float = -20f,
    val kneeDb: Float = 6f,
    val gainDb: Float = 0f,
) {
    fun sanitized() = copy(
        attackMs = attackMs.within(ATTACK_MS, 20f),
        releaseMs = releaseMs.within(RELEASE_MS, 200f),
        ratio = ratio.within(RATIO, 2f),
        thresholdDb = thresholdDb.within(THRESHOLD_DB, -20f),
        kneeDb = kneeDb.within(KNEE_DB, 6f),
        gainDb = gainDb.within(GAIN_DB, 0f),
    )

    companion object {
        val ATTACK_MS = 1f..200f
        val RELEASE_MS = 10f..1000f
        val RATIO = 1f..20f
        val THRESHOLD_DB = -60f..0f
        val KNEE_DB = 0f..24f
        val GAIN_DB = 0f..12f
    }
}

@Serializable
data class Limiter(
    val enabled: Boolean = true,
    val attackMs: Float = 1f,
    val releaseMs: Float = 60f,
    val ratio: Float = 10f,
    val thresholdDb: Float = -1f,
    val gainDb: Float = 0f,
) {
    fun sanitized() = copy(
        attackMs = attackMs.within(ATTACK_MS, 1f),
        releaseMs = releaseMs.within(RELEASE_MS, 60f),
        ratio = ratio.within(RATIO, 10f),
        thresholdDb = thresholdDb.within(THRESHOLD_DB, -1f),
        gainDb = gainDb.within(GAIN_DB, 0f),
    )

    companion object {
        val ATTACK_MS = 1f..50f
        val RELEASE_MS = 10f..500f
        val RATIO = 2f..50f
        val THRESHOLD_DB = -24f..0f

        /** Applied after limiting, so it only cuts: a boost here would clip. */
        val GAIN_DB = -12f..0f
    }
}

/** A complete sound: everything a preset holds. */
@Serializable
data class AudioProfile(
    val preampDb: Float = 0f,
    val autoHeadroom: Boolean = true,
    /** -1 is fully left, 1 is fully right. */
    val balance: Float = 0f,
    val graphicDb: List<Float> = GRAPHIC_HZ.map { 0f },
    val filters: List<EqFilter> = emptyList(),
    val compressor: Compressor = Compressor(),
    val limiter: Limiter = Limiter(),
    /** At most one of each kind. */
    val imports: List<ImportedCurve> = emptyList(),
) {
    fun sanitized() = AudioProfile(
        preampDb.within(PREAMP_DB, 0f),
        autoHeadroom,
        balance.within(-1f..1f, 0f),
        List(GRAPHIC_HZ.size) { (graphicDb.getOrNull(it) ?: 0f).within(GRAPHIC_DB, 0f) },
        filters.take(MAX_FILTERS).map { it.sanitized() },
        compressor.sanitized(),
        limiter.sanitized(),
        imports.mapNotNull { it.sanitized() }.distinctBy { it.kind },
    )

    companion object {
        val PREAMP_DB = -24f..12f
        val GRAPHIC_DB = -12f..12f
        val GRAPHIC_HZ = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
        const val MAX_FILTERS = 32
    }
}

/** The Simple screen's sliders, each 0 to 100. */
@Serializable
data class Sliders(val bass: Int = 0, val clarity: Int = 0, val vocals: Int = 0, val loudness: Int = 0) {
    fun sanitized() = Sliders(
        bass.coerceIn(0, 100), clarity.coerceIn(0, 100), vocals.coerceIn(0, 100), loudness.coerceIn(0, 100),
    )

    private fun filters() = listOf(
        EqFilter(FilterType.LOW_SHELF, 100, share(bass, 9f), 0.7f),
        EqFilter(FilterType.HIGH_SHELF, 6000, share(clarity, 6f), 0.7f),
        EqFilter(FilterType.PEAK, 250, share(vocals, -2f), 1f),
        EqFilter(FilterType.PEAK, 2200, share(vocals, 5f), 0.8f),
    ).filter { it.gainDb != 0f }

    private fun compressor() = Compressor(
        enabled = true, ratio = 1f + share(loudness, 2f), thresholdDb = -24f, kneeDb = 10f, gainDb = share(loudness, 8f),
    )

    fun applyTo(base: AudioProfile) = base.copy(
        filters = (base.filters + filters()).take(AudioProfile.MAX_FILTERS),
        compressor = if (loudness > 0) compressor() else base.compressor,
    )

    /** What the sliders added, in Advanced terms. */
    fun describe(): List<String> = filters().map {
        "${it.type.label} at ${it.frequencyHz} Hz, ${if (it.gainDb > 0) "+" else ""}${it.gainDb} dB"
    } + listOfNotNull(
        compressor().takeIf { loudness > 0 }?.let { "Compressor at ${it.ratio}:1 with +${it.gainDb} dB gain" },
    )

    private fun share(value: Int, max: Float) = (value * max / 10).roundToInt() / 10f
}

@Serializable
data class Preset(val name: String, val profile: AudioProfile)

val BUILT_IN_PRESETS: List<Preset> = listOf(
    Preset("Flat", AudioProfile()),
    Preset("Warm", graphic(2f, 3f, 2.5f, 1.5f, 0f, 0f, -0.5f, -1f, -1.5f, -2f)),
    Preset("Bright", graphic(0f, 0f, -0.5f, -1f, 0f, 0f, 1f, 2f, 3f, 3f)),
    Preset("Deep bass", graphic(6f, 5f, 3f, 0f, -1f, 0f, 0f, 0f, 0f, 0f)),
    Preset("Spoken word", graphic(-8f, -6f, -3f, -1f, 0f, 2f, 3f, 2f, 0f, -2f)),
    Preset(
        "Late night",
        AudioProfile(compressor = Compressor(enabled = true, ratio = 4f, thresholdDb = -30f, kneeDb = 10f, gainDb = 6f)),
    ),
)

private fun graphic(vararg gains: Float) = AudioProfile(graphicDb = gains.toList())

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

/** A character for one of the Simple sliders. [maxDb] is its main boost at the top of the slider. */
interface SliderMode {
    val label: String
    val detail: String
    val maxDb: Float
}

/** [filters] are the gains at the top of the slider. */
@Serializable
enum class BassMode(override val label: String, override val detail: String, internal val filters: List<EqFilter>) : SliderMode {
    NATURAL("Natural", "Deeper, fuller low end", listOf(EqFilter(FilterType.LOW_SHELF, 100, 9f, 0.7f))),
    PUNCHY(
        "Punchy", "Strong, tight kick with less mud",
        listOf(EqFilter(FilterType.PEAK, 70, 13f, 0.9f), EqFilter(FilterType.PEAK, 300, -3f, 1f)),
    ),
    SUBWOOFER("Subwoofer", "Heavy rumble in the deepest bass", listOf(EqFilter(FilterType.LOW_SHELF, 65, 15f, 0.8f)));

    override val maxDb get() = filters.maxOf { it.gainDb }
}

/** [filters] are the gains at the top of the slider. */
@Serializable
enum class ClarityMode(override val label: String, override val detail: String, internal val filters: List<EqFilter>) : SliderMode {
    NATURAL("Natural", "More sparkle and detail", listOf(EqFilter(FilterType.HIGH_SHELF, 6000, 6f, 0.7f))),
    CRISP(
        "Crisp", "Sharp, forward detail",
        listOf(EqFilter(FilterType.PEAK, 3500, 4f, 1f), EqFilter(FilterType.HIGH_SHELF, 6000, 9f, 0.7f)),
    ),
    AIRY("Airy", "Strong shimmer at the very top", listOf(EqFilter(FilterType.HIGH_SHELF, 10000, 12f, 0.7f)));

    override val maxDb get() = filters.maxOf { it.gainDb }
}

/** [filters] are the gains at the top of the slider. */
@Serializable
enum class VocalsMode(override val label: String, override val detail: String, internal val filters: List<EqFilter>) : SliderMode {
    NATURAL(
        "Natural", "Brings voices forward",
        listOf(EqFilter(FilterType.PEAK, 250, -2f, 1f), EqFilter(FilterType.PEAK, 2200, 5f, 0.8f)),
    ),
    CLEAR(
        "Clear", "Sharper words, good for speech",
        listOf(EqFilter(FilterType.PEAK, 250, -4f, 0.9f), EqFilter(FilterType.PEAK, 3000, 8f, 0.9f)),
    ),
    SPOTLIGHT(
        "Spotlight", "Lifts voices and turns down the bass and treble around them",
        listOf(
            EqFilter(FilterType.LOW_SHELF, 120, -6f, 0.7f), EqFilter(FilterType.PEAK, 1800, 6f, 0.7f),
            EqFilter(FilterType.HIGH_SHELF, 9000, -5f, 0.7f),
        ),
    );

    override val maxDb get() = filters.maxOf { it.gainDb }
}

/** [compressor] is the setting at the top of the slider. */
@Serializable
enum class LoudnessMode(override val label: String, override val detail: String, internal val compressor: Compressor) : SliderMode {
    NATURAL(
        "Natural", "Makes quiet parts easier to hear",
        Compressor(enabled = true, ratio = 3f, thresholdDb = -24f, kneeDb = 10f, gainDb = 8f),
    ),
    LOUD(
        "Loud", "Fuller and louder overall",
        Compressor(enabled = true, releaseMs = 120f, ratio = 4f, thresholdDb = -20f, kneeDb = 6f, gainDb = 12f),
    ),
    NIGHT(
        "Night", "Quiet parts come up, loud parts come down",
        Compressor(enabled = true, attackMs = 10f, releaseMs = 400f, ratio = 6f, thresholdDb = -34f, kneeDb = 10f, gainDb = 12f),
    );

    override val maxDb get() = compressor.gainDb
}

/** The Simple screen's sliders, each 0 to 100 percent of its mode's full strength. */
@Serializable
data class Sliders(
    val bass: Float = 0f,
    val clarity: Float = 0f,
    val vocals: Float = 0f,
    val loudness: Float = 0f,
    val bassMode: BassMode = BassMode.NATURAL,
    val clarityMode: ClarityMode = ClarityMode.NATURAL,
    val vocalsMode: VocalsMode = VocalsMode.NATURAL,
    val loudnessMode: LoudnessMode = LoudnessMode.NATURAL,
) {
    fun sanitized() = copy(
        bass = bass.within(0f..100f, 0f), clarity = clarity.within(0f..100f, 0f),
        vocals = vocals.within(0f..100f, 0f), loudness = loudness.within(0f..100f, 0f),
    )

    private fun filters(): List<EqFilter> =
        listOf(bass to bassMode.filters, clarity to clarityMode.filters, vocals to vocalsMode.filters)
            .flatMap { (percent, filters) -> filters.map { it.copy(gainDb = share(percent, it.gainDb)) } }
            .filter { it.gainDb != 0f }

    private fun compressor() = loudnessMode.compressor.let {
        it.copy(ratio = 1f + share(loudness, it.ratio - 1), gainDb = share(loudness, it.gainDb))
    }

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

    private fun share(percent: Float, max: Float) = (percent * max / 10).roundToInt() / 10f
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
) + SPEAKER_PRESETS

private fun graphic(vararg gains: Float) = AudioProfile(graphicDb = gains.toList())

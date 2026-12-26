package io.github.itsyvintsyspider.sonara.core

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.serialization.SerialName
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
    /** A compressor for each [Band], next to the full range one above. */
    val bands: List<Compressor> = Band.entries.map { it.default },
    /** At most one of each kind. */
    val imports: List<ImportedCurve> = emptyList(),
    val space: Space = Space(),
) {
    fun sanitized() = AudioProfile(
        preampDb.within(PREAMP_DB, 0f),
        autoHeadroom,
        balance.within(-1f..1f, 0f),
        List(GRAPHIC_HZ.size) { (graphicDb.getOrNull(it) ?: 0f).within(GRAPHIC_DB, 0f) },
        filters.take(MAX_FILTERS).map { it.sanitized() },
        compressor.sanitized(),
        limiter.sanitized(),
        Band.entries.map { bands.getOrElse(it.ordinal) { _ -> it.default }.sanitized() },
        imports.mapNotNull { it.sanitized() }.distinctBy { it.kind },
        space.sanitized(),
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
    // Two wide shelves that add up to a steady climb, like sharpening a picture.
    NATURAL(
        "Natural", "Sharpens detail, more the higher it gets",
        listOf(EqFilter(FilterType.HIGH_SHELF, 2500, 4f, 0.5f), EqFilter(FilterType.HIGH_SHELF, 8000, 9f, 0.5f)),
    ),

    // The saved names are those of the modes these two replaced.
    @SerialName("AIRY")
    OZONE(
        "Ozone", "Open and airy at the very top, voices stay as they are",
        listOf(EqFilter(FilterType.HIGH_SHELF, 9000, 13f, 0.8f)),
    ),

    @SerialName("CRISP")
    HI_FI(
        "Hi-Fi", "Bright and lively, with a little extra bass to balance it",
        listOf(
            EqFilter(FilterType.LOW_SHELF, 110, 3f, 0.7f), EqFilter(FilterType.PEAK, 4000, 3f, 0.8f),
            EqFilter(FilterType.HIGH_SHELF, 7000, 11f, 0.6f),
        ),
    );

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

/** [compressor], or [bands] with one for each [Band], is the setting at the top of the slider. */
@Serializable
enum class LoudnessMode(
    override val label: String,
    override val detail: String,
    internal val compressor: Compressor,
    internal val bands: List<Compressor> = emptyList(),
) : SliderMode {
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
    ),
    SPEECH(
        "Speech", "Lifts quiet voices and holds back booming bass, for films at night",
        Compressor(),
        listOf(
            Compressor(enabled = true, releaseMs = 300f, ratio = 6f, thresholdDb = -38f, kneeDb = 10f, gainDb = 6f),
            Compressor(enabled = true, attackMs = 10f, releaseMs = 300f, ratio = 5f, thresholdDb = -36f, kneeDb = 10f, gainDb = 12f),
            Compressor(enabled = true, attackMs = 5f, releaseMs = 200f, ratio = 5f, thresholdDb = -44f, kneeDb = 10f, gainDb = 9f),
            Compressor(enabled = true, attackMs = 5f, releaseMs = 200f, ratio = 5f, thresholdDb = -50f, kneeDb = 10f, gainDb = 6f),
        ),
    );

    override val maxDb get() = maxOf(compressor.gainDb, bands.maxOfOrNull { it.gainDb } ?: 0f)
}

/**
 * What the Simple screen's sliders add to a preset, in percent of their mode's full strength. Below zero they take away
 * what the mode would add, and loudness only turns the sound down. Tones reach 200, as a preset can start at one end
 * of the slider and be moved to the other.
 */
@Serializable
data class Sliders(
    /** In dB, unlike the rest. */
    val gain: Float = 0f,
    val bass: Float = 0f,
    val clarity: Float = 0f,
    val vocals: Float = 0f,
    val loudness: Float = 0f,
    /** The preset has a compressor of its own, and the loudness slider was moved down to where it does nothing. */
    val loudnessOff: Boolean = false,
    val dynamicBass: Float = 0f,
    val deEsser: Float = 0f,
    val bassMode: BassMode = BassMode.NATURAL,
    val clarityMode: ClarityMode = ClarityMode.NATURAL,
    val vocalsMode: VocalsMode = VocalsMode.NATURAL,
    val loudnessMode: LoudnessMode = LoudnessMode.NATURAL,
    /** Null keeps the reverb and widening of the preset. */
    val space: Space? = null,
) {
    fun sanitized() = copy(
        gain = gain.within(-36f..36f, 0f), bass = bass.within(TONE, 0f), clarity = clarity.within(TONE, 0f),
        vocals = vocals.within(TONE, 0f), loudness = loudness.within(-100f..100f, 0f),
        dynamicBass = dynamicBass.within(0f..100f, 0f), deEsser = deEsser.within(0f..100f, 0f),
        space = space?.sanitized(),
    )

    private fun filters(): List<EqFilter> =
        listOf(bass to bassMode.filters, clarity to clarityMode.filters, vocals to vocalsMode.filters)
            .flatMap { (percent, filters) ->
                // Going down only cuts, so that less of one thing never means more of another.
                filters.filter { percent > 0 || it.gainDb > 0 }.map { it.copy(gainDb = share(percent, it.gainDb).within(EqFilter.GAIN_DB, 0f)) }
            }
            .filter { it.gainDb != 0f }

    private fun Compressor.scaled(percent: Float) = copy(ratio = 1f + share(percent, ratio - 1), gainDb = share(percent, gainDb))

    private fun bands(): List<Pair<Band, Compressor>> = buildList {
        if (loudness > 0) Band.entries.zip(loudnessMode.bands) { band, c -> add(band to c.scaled(loudness)) }
        if (dynamicBass > 0) add(Band.BASS to DYNAMIC_BASS.scaled(dynamicBass))
        // Turning it up also catches softer "s" sounds.
        if (deEsser > 0) add(Band.TREBLE to DE_ESSER.scaled(deEsser).copy(thresholdDb = -20f - share(deEsser, 10f)))
    }

    private val quieterDb: Float get() = if (loudness < 0) abs(share(loudness, loudnessMode.maxDb)) else 0f

    fun applyTo(base: AudioProfile): AudioProfile = base.copy(
        preampDb = (base.preampDb + gain).within(AudioProfile.PREAMP_DB, 0f),
        filters = (base.filters + filters()).take(AudioProfile.MAX_FILTERS),
        compressor = when {
            loudness > 0 -> loudnessMode.compressor.scaled(loudness)
            loudnessOff -> base.compressor.copy(enabled = false)
            else -> base.compressor
        },
        bands = bands().fold(base.bands) { all, (band, compressor) -> all.with(band, compressor) },
        space = space ?: base.space,
    ).let { if (quieterDb > 0) it.quieter(quieterDb.toDouble()) else it }

    /** What the sliders added, in Advanced terms. */
    fun describe(): List<String> = filters().map {
        "${it.type.label} at ${it.frequencyHz} Hz, ${if (it.gainDb > 0) "+" else ""}${it.gainDb} dB"
    } + listOfNotNull(
        "Preamp, ${if (gain > 0) "+" else ""}$gain dB".takeIf { gain != 0f },
        "Volume, -$quieterDb dB".takeIf { quieterDb > 0 },
        "Compressor of the preset turned off".takeIf { loudnessOff && loudness <= 0 },
        loudnessMode.compressor.scaled(loudness).takeIf { loudness > 0 && it.enabled }?.let { "Compressor at ${it.describe()}" },
    ) + bands().map { (band, compressor) -> "${band.label} compressor at ${compressor.describe()}" } +
        space?.describe().orEmpty()

    private fun Compressor.describe() = "$ratio:1" + if (gainDb > 0) " with +$gainDb dB gain" else ""

    private fun share(percent: Float, max: Float) = (percent * max / 10).roundToInt() / 10f

    companion object {
        /** For the slider. A preset with a preamp of its own may need more to get there. */
        val GAIN_DB = -12f..12f
        private val TONE = -200f..200f

        /** Adds bass to quiet music, and nothing to bass that is already strong. */
        private val DYNAMIC_BASS = Compressor(enabled = true, releaseMs = 250f, ratio = 1.8f, thresholdDb = -32f, kneeDb = 8f, gainDb = 8f)
        private val DE_ESSER = Compressor(enabled = true, attackMs = 1f, releaseMs = 60f, ratio = 6f, kneeDb = 6f)
    }
}

@Serializable
data class Preset(val name: String, val profile: AudioProfile, val simple: SimpleSound? = null) {
    constructor(name: String, tuning: Tuning) :
        this(name, tuning.profile, SimpleSound(tuning.base, tuning.sliders).takeIf { tuning.custom == null && tuning.sliders != Sliders() })

    fun sanitized() = Preset(name, profile.sanitized(), simple?.sanitized())
}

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

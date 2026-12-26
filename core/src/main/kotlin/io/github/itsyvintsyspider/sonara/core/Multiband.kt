package io.github.itsyvintsyspider.sonara.core

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** The parts of the sound that can be compressed on their own. [default] is where a band starts in Advanced. */
enum class Band(val label: String, val upToHz: Float, internal val default: Compressor) {
    BASS("Bass", 150f, Compressor(thresholdDb = -24f)),
    MIDS("Mids", 4500f, Compressor(thresholdDb = -20f)),
    TREBLE("Treble", 10000f, Compressor(thresholdDb = -30f, attackMs = 5f, releaseMs = 100f)),
    AIR("Air", 24000f, Compressor(thresholdDb = -36f, attackMs = 5f, releaseMs = 100f));

    /** How much quieter than the whole typical music is in this band alone, in dB. */
    internal val shareDb: Float by lazy {
        val from = if (ordinal == 0) 0f else entries[ordinal - 1].upToHz
        val weights = ImportedCurve.GRID_HZ.associateWith(::musicWeight)
        val inside = weights.filterKeys { it > from && it <= upToHz }.values.sum()
        (10 * log10(inside / weights.values.sum())).toFloat()
    }
}

/** Power of typical music around [hz], on a scale that is evenly spaced by ear. */
internal fun musicWeight(hz: Double) = 1 / (1 + (120 / hz).pow(4)) / (1 + (hz / 6000).pow(2))

/** Level that a full scale sound comes out at, relative to full scale. */
internal val Compressor.fullScaleDb: Float get() = if (enabled) thresholdDb - thresholdDb / ratio + gainDb else 0f

/**
 * One compressor that stands in for this one followed by [next], as Android has only one per band. It is never louder
 * than the two in a row would be for a full scale sound, or than their gains added up for a quiet one.
 */
internal fun Compressor.then(next: Compressor): Compressor {
    if (!enabled) return next
    if (!next.enabled) return this
    val threshold = min(thresholdDb, next.thresholdDb)
    val steepest = max(ratio, next.ratio)
    val level = fullScaleDb
    val both = level - max(0f, level - next.thresholdDb) * (1 - 1 / next.ratio) + next.gainDb
    val gain = min(gainDb + next.gainDb, both - (threshold - threshold / steepest))
    return next.copy(
        ratio = steepest, thresholdDb = threshold, kneeDb = max(kneeDb, next.kneeDb),
        gainDb = gain.within(Compressor.GAIN_DB, 0f),
    )
}

internal fun List<Compressor>.with(band: Band, compressor: Compressor) =
    mapIndexed { index, old -> if (index == band.ordinal) old.then(compressor) else old }

/** What each band's compressor does. Not [split] means the first one covers the whole range and the others do nothing. */
data class DynamicsParams(val split: Boolean, val bands: List<CompressorParams>) {
    fun edgeHz(band: Int) = if (split) Band.entries[band].upToHz else Band.AIR.upToHz

    /** The same bands, passing the sound through unchanged. */
    fun idle() = copy(bands = bands.map { it.copy(ratio = 1f, gainDb = 0f) })

    /**
     * Android forgets how loud the sound was when bands move, and lets the next moment through uncompressed. So
     * between split and not split this fades to idle, holds that for the middle fifth of the way, and fades back in.
     */
    fun towards(t: DynamicsParams, f: Float): DynamicsParams = when {
        split == t.split -> DynamicsParams(split, bands.zip(t.bands) { a, b -> a.towards(b, f) })
        f < FADED_OUT -> towards(idle(), f / FADED_OUT)
        f <= FADING_IN -> t.idle()
        else -> t.idle().towards(t, (f - FADING_IN) / (1 - FADING_IN))
    }

    private companion object {
        const val FADED_OUT = 0.4f
        const val FADING_IN = 0.6f
    }
}

internal fun AudioProfile.dynamics(): DynamicsParams {
    if (bands.none { it.enabled }) {
        val rest = Band.entries.drop(1).map { it.default.toParams() }
        return DynamicsParams(false, listOf(compressor.toParams()) + rest)
    }
    return DynamicsParams(
        true,
        // A band holds only part of the sound, so the full range compressor has to react earlier there.
        Band.entries.map { band ->
            compressor.copy(thresholdDb = compressor.thresholdDb + band.shareDb).then(bands[band.ordinal]).toParams()
        },
    )
}

private fun Compressor.toParams() =
    CompressorParams(attackMs, releaseMs, if (enabled) ratio else 1f, thresholdDb, kneeDb, if (enabled) gainDb else 0f)

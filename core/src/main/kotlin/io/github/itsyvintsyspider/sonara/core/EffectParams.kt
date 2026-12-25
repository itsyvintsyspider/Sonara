package io.github.itsyvintsyspider.sonara.core

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

data class ChannelParams(val gainDb: Float, val bandsDb: List<Float>) {
    fun towards(target: ChannelParams, f: Float) =
        ChannelParams(lerp(gainDb, target.gainDb, f), bandsDb.zip(target.bandsDb) { a, b -> lerp(a, b, f) })
}

data class CompressorParams(
    val attackMs: Float, val releaseMs: Float, val ratio: Float,
    val thresholdDb: Float, val kneeDb: Float, val gainDb: Float,
) {
    fun towards(t: CompressorParams, f: Float) = CompressorParams(
        lerp(attackMs, t.attackMs, f), lerp(releaseMs, t.releaseMs, f), lerp(ratio, t.ratio, f),
        lerp(thresholdDb, t.thresholdDb, f), lerp(kneeDb, t.kneeDb, f), lerp(gainDb, t.gainDb, f),
    )
}

data class LimiterParams(
    val attackMs: Float, val releaseMs: Float, val ratio: Float, val thresholdDb: Float, val gainDb: Float,
) {
    fun towards(t: LimiterParams, f: Float) = LimiterParams(
        lerp(attackMs, t.attackMs, f), lerp(releaseMs, t.releaseMs, f), lerp(ratio, t.ratio, f),
        lerp(thresholdDb, t.thresholdDb, f), lerp(gainDb, t.gainDb, f),
    )
}

/** Exactly what the engine sends to an effect. "Off" is a 1:1 ratio, so switching a stage can be ramped. */
data class EffectParams(
    val left: ChannelParams,
    val right: ChannelParams,
    val compressor: CompressorParams,
    val limiter: LimiterParams,
) {
    /** Mono and surround channels get the average of left and right. */
    fun channel(index: Int, count: Int): ChannelParams = when {
        count >= 2 && index == 0 -> left
        count >= 2 && index == 1 -> right
        else -> left.towards(right, 0.5f)
    }

    fun towards(target: EffectParams, fraction: Float): EffectParams {
        val f = fraction.coerceIn(0f, 1f)
        if (f == 1f) return target
        return EffectParams(
            left.towards(target.left, f), right.towards(target.right, f),
            compressor.towards(target.compressor, f), limiter.towards(target.limiter, f),
        )
    }

    companion object {
        /** AOSP's engine allows 128. */
        const val BAND_COUNT = 127

        /** Frame length to request. AOSP rounds it to 2048 samples at 44.1 and 48 kHz, about 23 Hz per step. */
        const val FRAME_MS = 40f

        /** Upper edge of each band: one FFT step apart in the bass, then evenly spaced by ear. */
        val BAND_EDGES_HZ: List<Float> = bandEdges()

        val BAND_CENTRES_HZ: List<Double> = BAND_EDGES_HZ.mapIndexed { i, edge ->
            if (i == 0) edge / 2.0 else sqrt(BAND_EDGES_HZ[i - 1].toDouble() * edge)
        }

        val NEUTRAL = AudioProfile().toParams()

        private fun bandEdges(): List<Float> {
            fun edges(ratio: Double) = generateSequence(35.0) { max(it + 23.5, it * ratio) }.take(BAND_COUNT).toList()
            var low = 1.0
            var high = 2.0
            repeat(60) {
                val mid = (low + high) / 2
                if (edges(mid).last() < 20000) low = mid else high = mid
            }
            return edges(high).map { it.toFloat() }
        }
    }
}

private const val BAND_LIMIT_DB = 24.0
private const val SILENT_DB = -40f
private const val MUFFLE_ABOVE_HZ = 1420

/** Largest boost the EQ makes, in dB, never negative. */
fun AudioProfile.eqPeakDb(): Float = EqCurve(this).let { curve ->
    EffectParams.BAND_CENTRES_HZ.maxOf { max(curve.db(it, Side.LEFT), curve.db(it, Side.RIGHT)) }
}.coerceIn(0.0, BAND_LIMIT_DB).toFloat()

val AudioProfile.effectivePreampDb: Float get() = preampDb - if (autoHeadroom) eqPeakDb() else 0f

/** How far the loudest possible peak is pushed above the original, before the limiter. */
val AudioProfile.boostDb: Float
    get() = effectivePreampDb + eqPeakDb() + if (compressor.enabled) compressor.gainDb else 0f

const val BIG_BOOST_DB = 6f

/** [muffle] is an obvious treble cut used to hear whether effects reach the audio. */
fun AudioProfile.toParams(muffle: Boolean = false): EffectParams {
    val curve = EqCurve(this)
    val preamp = effectivePreampDb
    fun channel(side: Side): ChannelParams {
        val share = if (side == Side.LEFT) 1 - max(balance, 0f) else 1 + minOf(balance, 0f)
        val cut = if (share <= 0.01f) SILENT_DB else 20 * log10(share)
        return ChannelParams(
            preamp + cut,
            EffectParams.BAND_CENTRES_HZ.map { hz ->
                val extra = if (muffle && hz > MUFFLE_ABOVE_HZ) -18.0 else 0.0
                (curve.db(hz, side) + extra).coerceIn(-BAND_LIMIT_DB, BAND_LIMIT_DB).toFloat()
            },
        )
    }
    return EffectParams(
        channel(Side.LEFT), channel(Side.RIGHT),
        compressor.run {
            if (enabled) CompressorParams(attackMs, releaseMs, ratio, thresholdDb, kneeDb, gainDb)
            else CompressorParams(attackMs, releaseMs, 1f, thresholdDb, kneeDb, 0f)
        },
        limiter.run {
            if (enabled) LimiterParams(attackMs, releaseMs, ratio, thresholdDb, gainDb)
            else LimiterParams(attackMs, releaseMs, 1f, 0f, 0f)
        },
    )
}

private fun lerp(a: Float, b: Float, f: Float) = a + (b - a) * f

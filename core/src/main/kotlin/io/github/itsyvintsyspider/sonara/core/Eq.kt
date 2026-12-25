package io.github.itsyvintsyspider.sonara.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.serialization.Serializable

@Serializable
enum class FilterType(val label: String, val hasGain: Boolean) {
    PEAK("Peak", true),
    LOW_SHELF("Low shelf", true),
    HIGH_SHELF("High shelf", true),
    HIGH_PASS("High pass", false),
    LOW_PASS("Low pass", false),
}

@Serializable
enum class Side(val label: String) { BOTH("Both"), LEFT("Left"), RIGHT("Right") }

@Serializable
data class EqFilter(
    val type: FilterType = FilterType.PEAK,
    val frequencyHz: Int = 1000,
    val gainDb: Float = 0f,
    val q: Float = 1f,
    val side: Side = Side.BOTH,
    val enabled: Boolean = true,
) {
    fun sanitized() = copy(
        frequencyHz = frequencyHz.coerceIn(FREQUENCY_HZ),
        gainDb = gainDb.within(GAIN_DB, 0f),
        q = q.within(Q, 1f),
    )

    companion object {
        val FREQUENCY_HZ = 20..20000
        val GAIN_DB = -15f..15f
        val Q = 0.1f..10f
    }
}

/** Second-order filter with a0 normalised to 1. */
data class Biquad(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {
    fun magnitudeDb(frequencyHz: Double, sampleRate: Double = DESIGN_RATE): Double {
        val w = 2 * PI * frequencyHz / sampleRate
        fun power(c0: Double, c1: Double, c2: Double): Double {
            val re = c0 + c1 * cos(w) + c2 * cos(2 * w)
            val im = c1 * sin(w) + c2 * sin(2 * w)
            return re * re + im * im
        }
        return 10 * log10((power(b0, b1, b2) / power(1.0, a1, a2)).coerceAtLeast(1e-12))
    }

    companion object {
        const val DESIGN_RATE = 48000.0

        /** Standard Audio EQ Cookbook (Robert Bristow-Johnson) designs. */
        fun of(filter: EqFilter): Biquad {
            val a = 10.0.pow(filter.gainDb / 40.0)
            val w = 2 * PI * filter.frequencyHz / DESIGN_RATE
            val c = cos(w)
            val alpha = sin(w) / (2 * filter.q)
            val s = 2 * sqrt(a) * alpha
            fun make(b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) =
                Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
            return when (filter.type) {
                FilterType.PEAK ->
                    make(1 + alpha * a, -2 * c, 1 - alpha * a, 1 + alpha / a, -2 * c, 1 - alpha / a)
                FilterType.LOW_SHELF -> make(
                    a * ((a + 1) - (a - 1) * c + s), 2 * a * ((a - 1) - (a + 1) * c), a * ((a + 1) - (a - 1) * c - s),
                    (a + 1) + (a - 1) * c + s, -2 * ((a - 1) + (a + 1) * c), (a + 1) + (a - 1) * c - s,
                )
                FilterType.HIGH_SHELF -> make(
                    a * ((a + 1) + (a - 1) * c + s), -2 * a * ((a - 1) + (a + 1) * c), a * ((a + 1) + (a - 1) * c - s),
                    (a + 1) - (a - 1) * c + s, 2 * ((a - 1) - (a + 1) * c), (a + 1) - (a - 1) * c - s,
                )
                FilterType.LOW_PASS ->
                    make((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + alpha, -2 * c, 1 - alpha)
                FilterType.HIGH_PASS ->
                    make((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + alpha, -2 * c, 1 - alpha)
            }
        }
    }
}

/** Combined response of a profile's graphic EQ, parametric EQ and imported curves, before preamp and balance. */
class EqCurve(profile: AudioProfile) {
    private val imports = profile.imports.filter { it.enabled }
    private val filters = (profile.graphicFilters() + profile.filters)
        .filter { it.enabled && (!it.type.hasGain || it.gainDb != 0f) }
        .map { it.side to Biquad.of(it) }

    /** [side] must be LEFT or RIGHT. */
    fun db(frequencyHz: Double, side: Side): Double =
        filters.sumOf { (s, biquad) -> if (s == Side.BOTH || s == side) biquad.magnitudeDb(frequencyHz) else 0.0 } +
            imports.sumOf { it.db(frequencyHz, side) }
}

private const val GRAPHIC_Q = 1.41f

internal fun AudioProfile.graphicFilters() =
    graphicDb.mapIndexed { i, gain -> EqFilter(FilterType.PEAK, AudioProfile.GRAPHIC_HZ[i], gain, GRAPHIC_Q) }

/** EQ response in dB, left and right averaged, with [stepsPerBand] points from each graphic EQ band to the next. */
fun AudioProfile.bandResponse(stepsPerBand: Int): List<Float> {
    val curve = EqCurve(this)
    fun at(hz: Double) = ((curve.db(hz, Side.LEFT) + curve.db(hz, Side.RIGHT)) / 2).toFloat()
    val bands = AudioProfile.GRAPHIC_HZ
    return bands.zipWithNext().flatMap { (low, high) ->
        List(stepsPerBand) { at(low * (high.toDouble() / low).pow(it.toDouble() / stepsPerBand)) }
    } + at(bands.last().toDouble())
}

internal fun Float.within(range: ClosedFloatingPointRange<Float>, fallback: Float) =
    if (isFinite()) coerceIn(range) else fallback

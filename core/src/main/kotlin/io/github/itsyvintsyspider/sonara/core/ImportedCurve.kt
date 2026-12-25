package io.github.itsyvintsyspider.sonara.core

import kotlin.math.ln
import kotlin.math.pow
import kotlinx.serialization.Serializable

@Serializable
enum class CurveKind(val label: String) { DDC("ViPER DDC"), IRS("Impulse response"), GRAPHIC("AutoEq graphic") }

/** Loudness by frequency taken from a file, in dB at [GRID_HZ]. */
@Serializable
data class ImportedCurve(
    val kind: CurveKind,
    val name: String,
    val left: List<Float>,
    val right: List<Float> = left,
    val enabled: Boolean = true,
) {
    fun db(frequencyHz: Double, side: Side): Double {
        val points = if (side == Side.RIGHT) right else left
        val at = (ln(frequencyHz / GRID_HZ.first()) / STEP).coerceIn(0.0, points.lastIndex.toDouble())
        val low = at.toInt().coerceAtMost(points.lastIndex - 1)
        return points[low] + (points[low + 1] - points[low]) * (at - low)
    }

    /** Null when the points do not fit the grid, which only a damaged backup can cause. */
    fun sanitized(): ImportedCurve? {
        if (left.size != POINTS || right.size != POINTS) return null
        fun clean(points: List<Float>) = points.map { it.within(LIMIT_DB, 0f) }
        return copy(name = name.take(MAX_NAME), left = clean(left), right = clean(right))
    }

    companion object {
        const val POINTS = 200
        const val MAX_NAME = 60
        val LIMIT_DB = -24f..24f
        private val STEP = ln(1000.0) / (POINTS - 1)

        /** 20 Hz to 20 kHz, evenly spaced by ear. */
        val GRID_HZ: List<Double> = List(POINTS) { 20 * 1000.0.pow(it / (POINTS - 1.0)) }

        fun sample(db: (Double) -> Double): List<Float> =
            GRID_HZ.map { db(it).toFloat().within(LIMIT_DB, 0f) }
    }
}

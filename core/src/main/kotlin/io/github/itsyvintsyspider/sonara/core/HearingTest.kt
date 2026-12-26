package io.github.itsyvintsyspider.sonara.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Quietest level heard for one tone, in dB below full scale. [heard] is false when even the loudest was missed. */
data class Threshold(val side: Side, val frequencyHz: Int, val levelDb: Int, val heard: Boolean)

/**
 * Finds the quietest tone heard at each pitch, one ear at a time: 10 dB down after a tone is heard, 5 dB up after
 * a miss, until the same level is heard twice on the way up.
 */
class HearingTest {
    private val steps = listOf(Side.LEFT, Side.RIGHT).flatMap { side -> TEST_ORDER_HZ.map { side to it } }
    private val found = mutableListOf<Threshold>()
    private val risingHits = mutableMapOf<Int, Int>()
    private var lastMissed = false
    private var trials = 0
    private var missesAtMax = 0

    val thresholds: List<Threshold> get() = found
    val isDone get() = found.size == steps.size
    val progress get() = found.size / steps.size.toFloat()
    val side get() = steps[found.size.coerceAtMost(steps.lastIndex)].first
    val frequencyHz get() = steps[found.size.coerceAtMost(steps.lastIndex)].second
    var levelDb = START_DB
        private set

    fun answer(heard: Boolean) {
        check(!isDone)
        trials++
        if (heard) {
            val hits = if (lastMissed) (risingHits[levelDb] ?: 0) + 1 else 0
            if (hits > 0) risingHits[levelDb] = hits
            if (hits == 2 || levelDb == MIN_DB) return finish(levelDb, true)
        } else if (levelDb == MAX_DB && ++missesAtMax == 2) {
            return finish(MAX_DB, false)
        }
        // Answers that never settle: take the quietest level heard on the way up.
        if (trials >= MAX_TRIALS) return finish(risingHits.keys.minOrNull() ?: levelDb, risingHits.isNotEmpty())
        lastMissed = !heard
        levelDb = (levelDb + if (heard) -10 else 5).coerceIn(MIN_DB, MAX_DB)
    }

    private fun finish(level: Int, heard: Boolean) {
        val before = frequencyHz
        val sameSide = side
        found += Threshold(side, before, level, heard)
        risingHits.clear()
        lastMissed = false
        trials = 0
        missesAtMax = 0
        if (isDone) return
        // Starts a little above where a typical ear would hear the next tone, which saves several steps.
        val expected = if (side == sameSide) level + NORMAL_DB.getValue(frequencyHz) - NORMAL_DB.getValue(before) else START_DB.toDouble()
        levelDb = ((expected + 10) / 5).roundToInt() * 5
        levelDb = levelDb.coerceIn(MIN_DB, MAX_DB)
    }

    companion object {
        const val START_DB = -40
        const val MIN_DB = -80

        /** Kept well below full scale, so no tone is startling at a normal volume. */
        const val MAX_DB = -15
        private const val MAX_TRIALS = 20

        /** Starts with the pitches that are easiest to hear. */
        val TEST_ORDER_HZ = listOf(1000, 2000, 4000, 8000, 12000, 500, 250, 125)

        /** Quietest tone a typical young ear hears, in dB SPL (ISO 226:2003; 12 kHz taken from 12.5 kHz). */
        internal val NORMAL_DB = mapOf(
            125 to 22.1, 250 to 11.4, 500 to 4.4, 1000 to 2.4, 2000 to -1.3, 4000 to -5.4, 8000 to 12.6, 12000 to 12.3,
        )
    }
}

/** Null when too few tones were heard to say anything useful. */
fun hearingProfile(thresholds: List<Threshold>): AudioProfile? {
    if (thresholds.count { !it.heard } > thresholds.size / 4) return null
    fun loss(t: Threshold) = t.levelDb - HearingTest.NORMAL_DB.getValue(t.frequencyHz)
    // The volume setting is unknown, so everything is relative to the middle pitches of both ears together.
    val usual = thresholds.filter { it.frequencyHz in 500..4000 }.map(::loss).average()
    val filters = thresholds.sortedWith(compareBy({ it.side }, { it.frequencyHz })).mapNotNull { t ->
        // Room noise and earbud fit hide quiet bass, so bass results are trusted less.
        val limit = if (t.frequencyHz < 500) 3.0 else 6.0
        val gain = ((loss(t) - usual) * CORRECTION_SHARE).coerceIn(-limit, limit)
        val rounded = (gain * 10).roundToInt() / 10f
        EqFilter(FilterType.PEAK, t.frequencyHz, rounded, 1.41f, t.side).takeIf { abs(rounded) >= 0.5f }
    }
    return AudioProfile(filters = filters)
}

/** Correcting a loss fully sounds harsh, because loud sounds are heard almost normally. */
private const val CORRECTION_SHARE = 0.35

/** Three soft-edged beeps in one ear, or both, as interleaved stereo samples. */
fun beeps(frequencyHz: Int, levelDb: Int, side: Side, sampleRate: Int = 48000): FloatArray {
    val beep = sampleRate * 220 / 1000
    val gap = sampleRate * 120 / 1000
    val fade = sampleRate * 30 / 1000
    val amplitude = 10.0.pow(levelDb / 20.0)
    val out = FloatArray((3 * beep + 2 * gap) * 2)
    repeat(3) { n ->
        val start = n * (beep + gap)
        for (i in 0 until beep) {
            val edge = minOf(i, beep - 1 - i, fade) / fade.toDouble()
            val sample = (amplitude * (1 - cos(PI * edge)) / 2 * sin(2 * PI * frequencyHz * i / sampleRate)).toFloat()
            if (side != Side.RIGHT) out[(start + i) * 2] = sample
            if (side != Side.LEFT) out[(start + i) * 2 + 1] = sample
        }
    }
    return out
}

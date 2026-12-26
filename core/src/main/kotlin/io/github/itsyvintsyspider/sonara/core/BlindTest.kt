package io.github.itsyvintsyspider.sonara.core

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.random.Random

enum class Choice { A, B, SAME }

/** Ten rounds in which A and B are the two sounds in a hidden, random order. */
class BlindTest(first: AudioProfile, second: AudioProfile, random: Random = Random.Default) {
    private val sounds = matchLoudness(first, second)

    /** Each sound is A equally often, so always picking A cannot look like a preference. */
    private val firstIsA = List(ROUNDS) { it % 2 == 0 }.shuffled(random)
    private val picks = mutableListOf<Boolean?>()

    val round get() = picks.size
    val isDone get() = picks.size == ROUNDS
    val firstCount get() = picks.count { it == true }
    val secondCount get() = picks.count { it == false }
    val sameCount get() = picks.count { it == null }

    fun sound(choice: Choice): AudioProfile =
        if ((choice == Choice.A) == firstIsA[round.coerceAtMost(ROUNDS - 1)]) sounds.first else sounds.second

    fun choose(choice: Choice) {
        check(!isDone)
        picks += if (choice == Choice.SAME) null else (choice == Choice.A) == firstIsA[round]
    }

    /** How often pure guessing would give a result at least this one-sided, from 0 to 1. */
    fun chance(): Double {
        val n = firstCount + secondCount
        val most = max(firstCount, secondCount)
        var ways = 1.0
        var total = 0.0
        for (k in 0..n) {
            if (k >= most) total += ways
            ways = ways * (n - k) / (k + 1)
        }
        return (2 * total / 2.0.pow(n)).coerceAtMost(1.0)
    }

    companion object {
        const val ROUNDS = 10
        const val UNLIKELY = 0.05
    }
}

/** Turns the louder sound down, because the louder of two sounds nearly always seems better. */
fun matchLoudness(first: AudioProfile, second: AudioProfile): Pair<AudioProfile, AudioProfile> {
    val difference = first.loudnessChangeDb() - second.loudnessChangeDb()
    return if (difference > 0) first.quieter(difference) to second else first to second.quieter(-difference)
}

/** Roughly how much louder typical music gets. Calculated from the settings, not measured. */
internal fun AudioProfile.loudnessChangeDb(): Double {
    val params = toParams()
    val curve = EqCurve(this)
    val dynamics = params.dynamics
    /** Power in each compressor band after the EQ, where 1 is all of the original music. */
    fun side(side: Side, channel: ChannelParams): DoubleArray {
        var total = 0.0
        val changed = DoubleArray(dynamics.bands.size)
        // The grid is evenly spaced by ear, where music has about equal power in each step.
        ImportedCurve.GRID_HZ.forEach { hz ->
            val weight = musicWeight(hz)
            total += weight
            val band = changed.indices.first { hz <= dynamics.edgeHz(it) }
            changed[band] += weight * 10.0.pow(curve.db(hz, side) / 10)
        }
        return DoubleArray(changed.size) { changed[it] / total * 10.0.pow(channel.gainDb / 10.0) }
    }
    val left = side(Side.LEFT, params.left)
    val right = side(Side.RIGHT, params.right)
    val power = dynamics.bands.indices.filter { left[it] + right[it] > 0 }.sumOf {
        val band = dynamics.bands[it]
        val eq = 10 * log10((left[it] + right[it]) / 2)
        val over = max(0.0, MUSIC_DB + eq - band.thresholdDb)
        10.0.pow((eq - over * (1 - 1 / band.ratio) + band.gainDb) / 10)
    }
    return 10 * log10(power) + params.limiter.gainDb
}

/** Average level of modern music, in dB below full scale. */
private const val MUSIC_DB = -14.0

/** Cuts after the limiter, so the compressor and limiter keep working as before. */
internal fun AudioProfile.quieter(db: Double): AudioProfile {
    // A switched-off limiter ignores its gain; at 0 dB it only acts on what would clip anyway.
    val stage = if (limiter.enabled) limiter else Limiter(thresholdDb = 0f, gainDb = 0f)
    val after = db.toFloat().coerceAtMost(stage.gainDb - Limiter.GAIN_DB.start)
    val cut = copy(limiter = stage.copy(gainDb = stage.gainDb - after))
    if (after >= db.toFloat()) return cut
    // The rest comes off the preamp, where the compressor undoes part of it, so the amount has to be searched for.
    val target = loudnessChangeDb() - db
    var low = 0f
    var high = 60f
    repeat(16) {
        val middle = (low + high) / 2
        if (cut.copy(preampDb = preampDb - middle).loudnessChangeDb() > target) low = middle else high = middle
    }
    return cut.copy(preampDb = preampDb - high)
}

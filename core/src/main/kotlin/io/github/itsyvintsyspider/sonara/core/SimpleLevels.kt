package io.github.itsyvintsyspider.sonara.core

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

/** What a preset saved from the Simple view was made of, so that its sliders come back as they were. */
@Serializable
data class SimpleSound(val base: AudioProfile, val sliders: Sliders) {
    fun sanitized() = SimpleSound(base.sanitized(), sliders.sanitized())
}

/** The Simple sliders that shape tone, with the frequencies where each is read off a preset's curve. */
enum class Tone(internal vararg val atHz: Double) {
    BASS(40.0, 50.0, 60.0),
    CLARITY(7000.0, 10000.0, 14000.0),
    VOCALS(1500.0, 2300.0, 3500.0),
}

/** How far this sound lifts or lowers [tone], in dB. Too little to matter counts as nothing. */
internal fun AudioProfile.levelDb(tone: Tone): Float {
    val curve = EqCurve(this)
    val db = tone.atHz.map { (curve.db(it, Side.LEFT) + curve.db(it, Side.RIGHT)) / 2 }.average()
    return if (abs(db) < 0.25) 0f else (db * 10).roundToInt() / 10f
}

private fun Sliders.percent(tone: Tone) = when (tone) {
    Tone.BASS -> bass
    Tone.CLARITY -> clarity
    Tone.VOCALS -> vocals
}

private fun Sliders.maxDb(tone: Tone) = when (tone) {
    Tone.BASS -> bassMode.maxDb
    Tone.CLARITY -> clarityMode.maxDb
    Tone.VOCALS -> vocalsMode.maxDb
}

/** Where the slider for [tone] stands: what the preset does, plus what the slider added to it. */
fun Tuning.levelDb(tone: Tone): Float {
    val max = sliders.maxDb(tone)
    val own = (custom ?: base).levelDb(tone).coerceIn(-max, max)
    return if (custom != null) own else (own + sliders.percent(tone) * max / 100).coerceIn(-max, max)
}

/** The sliders that bring [tone] to [db] on top of the preset. */
fun Tuning.slidersAt(tone: Tone, db: Float): Sliders {
    val max = sliders.maxDb(tone)
    val percent = (db - base.levelDb(tone).coerceIn(-max, max)) * 100 / max
    return when (tone) {
        Tone.BASS -> sliders.copy(bass = percent)
        Tone.CLARITY -> sliders.copy(clarity = percent)
        Tone.VOCALS -> sliders.copy(vocals = percent)
    }
}

/** The loudness slider in percent. A preset's own compressor counts until the slider is moved. */
private val Tuning.loudnessPercent: Float
    get() {
        if (custom == null && (sliders.loudness != 0f || sliders.loudnessOff)) return sliders.loudness
        val compressor = (custom ?: base).compressor
        return if (compressor.enabled) (compressor.gainDb * 100 / sliders.loudnessMode.maxDb).coerceAtMost(100f) else 0f
    }

val Tuning.loudnessDb: Float get() = loudnessPercent * sliders.loudnessMode.maxDb / 100

fun Tuning.slidersAtLoudness(db: Float): Sliders = slidersAtLoudness(db * 100 / sliders.loudnessMode.maxDb, sliders.loudnessMode)

/** The same strength in another [mode]. */
fun Tuning.slidersAtLoudness(mode: LoudnessMode): Sliders = slidersAtLoudness(copy(custom = null).loudnessPercent, mode)

private fun Tuning.slidersAtLoudness(percent: Float, mode: LoudnessMode) =
    sliders.copy(loudness = percent, loudnessMode = mode, loudnessOff = percent <= 0 && base.compressor.enabled)

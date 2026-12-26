@file:Suppress("DEPRECATION") // Virtualizer, since Android 15. There is no replacement that widens stereo music.

package io.github.itsyvintsyspider.sonara.engine

import android.media.audiofx.AudioEffect
import android.media.audiofx.EnvironmentalReverb
import android.media.audiofx.Virtualizer
import io.github.itsyvintsyspider.sonara.core.Room
import io.github.itsyvintsyspider.sonara.core.Space
import kotlinx.coroutines.delay

/** Why reverb or widening cannot be heard right now, for the user. Null when there is nothing to say. */
data class SpaceReport(val reverb: String? = null, val widening: String? = null)

/**
 * Reverb and widening for one session, created only once they are wanted. Only for [EffectEngine], which attaches its
 * limiter first: Android then runs both of these before it, so the limiter still catches their peaks.
 */
internal class SpaceEffects(private val session: Int, private val log: (String) -> Unit) {
    private var reverb: EnvironmentalReverb? = null
    private var room: Room? = null
    private var level = SILENT_MB
    private var virtualizer: Virtualizer? = null
    private var width = 0f

    /** Not tried again on this session, so that a phone without the effect does not fail over and over. */
    private var reverbFailed = false
    private var wideningFailed = false

    /** Cancelling is safe: the next call continues from the levels reached. */
    suspend fun apply(space: Space): SpaceReport {
        if (!reverbFailed && (reverb != null || space.reverb > 0)) {
            attempt("Reverb", { applyReverb(space) }) {
                reverbFailed = true
                reverb?.let(::release)
                reverb = null
            }
        }
        var unused = false
        if (!wideningFailed && (virtualizer != null || space.width > 0)) {
            attempt("Widening", { unused = !applyWidening(space.width) }) {
                wideningFailed = true
                virtualizer?.let(::release)
                virtualizer = null
            }
        }
        return SpaceReport(
            "Reverb does not work here.".takeIf { reverbFailed && space.reverb > 0 },
            when {
                space.width == 0f -> null
                wideningFailed -> "Widening does not work here."
                unused -> "Connect headphones to hear this. Android does not widen the sound on this output."
                else -> null
            },
        )
    }

    fun release() {
        listOfNotNull(reverb, virtualizer).forEach(::release)
        reverb = null
        virtualizer = null
    }

    private suspend fun applyReverb(space: Space) {
        val on = space.reverb > 0
        val effect = reverb ?: EnvironmentalReverb(PRIORITY, session).also {
            reverb = it
            it.roomLevel = SILENT_MB.toInt().toShort()
            log("Added reverb to session $session")
        }
        if (!effect.hasControl()) return
        fun set(value: Float) {
            effect.roomLevel = value.toInt().toShort()
            level = value
        }
        if (on && room != space.room) {
            // Changing the room while it can be heard would click.
            fade(level, SILENT_MB, ::set)
            effect.roomHFLevel = 0
            effect.decayTime = space.room.decayMs
            effect.decayHFRatio = space.room.brightness
            effect.reverbLevel = 0
            effect.reverbDelay = space.room.delayMs
            effect.diffusion = 1000
            effect.density = space.room.density
            room = space.room
        }
        if (on) enable(effect)
        fade(level, if (on) QUIETEST_MB + space.reverb * (LOUDEST_MB - QUIETEST_MB) / 100 else SILENT_MB, ::set)
        if (!on && effect.enabled) effect.enabled = false
    }

    /** False when Android leaves the effect out on the current output. */
    private suspend fun applyWidening(percent: Float): Boolean {
        val on = percent > 0
        val effect = virtualizer ?: Virtualizer(PRIORITY, session).also {
            virtualizer = it
            it.setStrength(0)
            log("Added widening to session $session")
        }
        if (!effect.hasControl()) return true
        if (on) enable(effect)
        fade(width, percent) {
            effect.setStrength((it * 10).toInt().toShort())
            width = it
        }
        if (!on && effect.enabled) effect.enabled = false
        return !on || runCatching { effect.virtualizationMode }.getOrNull() != Virtualizer.VIRTUALIZATION_MODE_OFF
    }

    private fun enable(effect: AudioEffect) {
        if (!effect.enabled) check(effect.setEnabled(true) == AudioEffect.SUCCESS) { "could not be enabled" }
    }

    private suspend fun fade(from: Float, to: Float, set: (Float) -> Unit) {
        if (from == to) return
        for (step in 1..STEPS) {
            set(from + (to - from) * step / STEPS)
            delay(STEP_MS)
        }
    }

    private inline fun attempt(name: String, block: () -> Unit, onFailure: () -> Unit) {
        try {
            block()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            log("$name on session $session failed: ${e.javaClass.simpleName}: ${e.message}")
            onFailure()
        }
    }

    private fun release(effect: AudioEffect) {
        runCatching { effect.enabled = false }
        effect.release()
    }

    private companion object {
        const val PRIORITY = 100
        const val SILENT_MB = -6000f
        const val QUIETEST_MB = -3000f
        const val LOUDEST_MB = -300f
        const val STEPS = 10
        const val STEP_MS = 20L
    }
}

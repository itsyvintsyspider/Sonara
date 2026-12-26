package io.github.itsyvintsyspider.sonara.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MultibandTest {
    private val loudModes = LoudnessMode.entries.map { Sliders(loudness = 100f, loudnessMode = it) }

    /** Level after a compressor, as Android computes it without the knee. */
    private fun CompressorParams.out(level: Float) = level - max(0f, level - thresholdDb) * (1 - 1 / ratio) + gainDb

    @Test
    fun `without multiband effects the single compressor still does all the work`() {
        BUILT_IN_PRESETS.map { it.profile }.forEach { profile ->
            val dynamics = profile.toParams().dynamics
            assertFalse(dynamics.split)
            assertTrue(Band.entries.indices.all { dynamics.edgeHz(it) == 24000f })
            assertEquals(if (profile.compressor.enabled) profile.compressor.gainDb else 0f, dynamics.bands[0].gainDb)
            assertTrue(dynamics.bands.drop(1).all { it.ratio == 1f && it.gainDb == 0f })
        }
    }

    @Test
    fun `sounds saved before this version load unchanged`() {
        val old = Settings.fromJson("""{"userPresets":[{"name":"Mine","profile":{"compressor":{"enabled":true,"gainDb":5}}}]}""")!!
        assertEquals(AudioProfile(compressor = Compressor(enabled = true, gainDb = 5f)), old.userPresets.single().profile)
        assertEquals(4, AudioProfile(bands = emptyList()).sanitized().bands.size)
        assertEquals(4, AudioProfile(bands = List(9) { Compressor(ratio = Float.NaN) }).sanitized().bands.size)
    }

    @Test
    fun `no combination of sliders pushes a full scale sound over the top`() {
        val amounts = listOf(0f, 1f, 35f, 100f)
        for (mode in LoudnessMode.entries) for (loud in amounts) for (bass in amounts) for (ess in amounts) {
            val sliders = Sliders(loudness = loud, loudnessMode = mode, dynamicBass = bass, deEsser = ess)
            BUILT_IN_PRESETS.forEach { preset ->
                val profile = sliders.applyTo(preset.profile)
                assertEquals(profile, profile.sanitized(), "$sliders on ${preset.name}")
                val alone = max(0f, preset.profile.compressor.fullScaleDb)
                profile.toParams().dynamics.bands.forEach { assertTrue(it.out(0f) <= alone + 0.3f, "$sliders on ${preset.name}: $it") }
            }
        }
    }

    @Test
    fun `each effect reaches only its own band`() {
        fun touched(sliders: Sliders) = sliders.applyTo(AudioProfile()).toParams().dynamics.bands.map { it.ratio > 1f }
        assertEquals(listOf(true, false, false, false), touched(Sliders(dynamicBass = 50f)))
        assertEquals(listOf(false, false, true, false), touched(Sliders(deEsser = 50f)))
        assertEquals(List(4) { true }, touched(Sliders(loudness = 50f, loudnessMode = LoudnessMode.SPEECH)))
        loudModes.forEach { assertEquals(List(4) { true }, touched(it.copy(deEsser = 50f))) }
    }

    @Test
    fun `dynamic bass lifts quiet bass and leaves strong bass alone`() {
        val bass = Sliders(dynamicBass = 100f).applyTo(AudioProfile()).toParams().dynamics.bands[0]
        assertEquals(8f, bass.out(-45f) + 45f)
        assertTrue(abs(bass.out(-14f) + 14f) < 0.1f)
        assertTrue(bass.out(0f) < -5f)
    }

    @Test
    fun `the de-esser only ever turns down, and more when turned up`() {
        fun cut(percent: Float) = Sliders(deEsser = percent).applyTo(AudioProfile()).toParams().dynamics.bands[2].out(-15f) + 15f
        assertTrue(cut(100f) < cut(50f) && cut(50f) < cut(10f) && cut(10f) < 0f)
        val gentle = Sliders(deEsser = 100f).applyTo(AudioProfile()).toParams().dynamics.bands[2]
        assertEquals(-40f, gentle.out(-40f))
    }

    @Test
    fun `bands only move while the compressor is idle`() {
        val single = Sliders(loudness = 100f).applyTo(AudioProfile()).toParams()
        val split = Sliders(loudness = 100f, deEsser = 100f).applyTo(AudioProfile()).toParams()
        listOf(single to split, split to single).forEach { (from, to) ->
            val steps = (0..100).map { from.towards(to, it / 100f).dynamics }
            assertEquals(from.dynamics, steps.first())
            assertEquals(to.dynamics, steps.last())
            steps.zipWithNext { a, b ->
                if (a.split != b.split) assertTrue(b.bands.all { it.ratio == 1f && it.gainDb == 0f } && a.bands.all { it.gainDb < 0.5f })
                a.bands.zip(b.bands) { x, y -> assertTrue(abs(x.gainDb - y.gainDb) < 0.5f) }
            }
            // The engine moves at most a fifth of the way at once, so it cannot step over the idle part.
            assertTrue((40..60).all { steps[it].bands.all { band -> band.ratio == 1f && band.gainDb == 0f } })
        }
    }

    @Test
    fun `an interrupted change carries on from where it was`() {
        val split = Sliders(deEsser = 100f).applyTo(AudioProfile()).toParams()
        val halfway = EffectParams.NEUTRAL.towards(split, 0.8f)
        assertEquals(halfway.dynamics, halfway.towards(EffectParams.NEUTRAL, 0f).dynamics)
        assertEquals(EffectParams.NEUTRAL, halfway.towards(EffectParams.NEUTRAL, 1f))
    }

    @Test
    fun `level matching accounts for the bands`() {
        val speech = Sliders(loudness = 100f, loudnessMode = LoudnessMode.SPEECH).applyTo(AudioProfile())
        val (a, b) = matchLoudness(speech, AudioProfile())
        assertEquals(a.loudnessChangeDb(), b.loudnessChangeDb(), 0.1)
        val (c, d) = matchLoudness(Sliders(dynamicBass = 100f, deEsser = 100f).applyTo(AudioProfile()), speech)
        assertEquals(c.loudnessChangeDb(), d.loudnessChangeDb(), 0.1)
    }

    @Test
    fun `the parts of the sound add up to the whole`() {
        assertEquals(1.0, Band.entries.sumOf { Math.pow(10.0, it.shareDb / 10.0) }, 0.001)
    }
}

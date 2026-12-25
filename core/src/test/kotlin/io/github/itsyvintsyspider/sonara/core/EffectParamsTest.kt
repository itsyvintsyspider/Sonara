package io.github.itsyvintsyspider.sonara.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EffectParamsTest {
    private val boosted = AudioProfile(filters = listOf(EqFilter(FilterType.PEAK, 1000, 9f, 0.7f)))

    @Test
    fun `a flat profile changes nothing but keeps the limiter`() {
        val params = AudioProfile().toParams()
        assertEquals(0f, params.left.gainDb)
        assertTrue(params.left.bandsDb.all { it == 0f })
        assertEquals(1f, params.compressor.ratio)
        assertEquals(10f, params.limiter.ratio)
    }

    @Test
    fun `auto headroom keeps every band at or below the original level`() {
        val params = boosted.toParams()
        assertEquals(0f, params.left.bandsDb.max() + params.left.gainDb, 0.001f)
        assertTrue(params.left.gainDb < -8.5f)
        assertEquals(0f, boosted.copy(autoHeadroom = false).toParams().left.gainDb)
    }

    @Test
    fun `big boosts are measured before the limiter`() {
        assertEquals(0f, boosted.boostDb, 0.001f)
        assertTrue(boosted.copy(autoHeadroom = false).boostDb > BIG_BOOST_DB)
    }

    @Test
    fun `balance only turns the far side down`() {
        val right = AudioProfile(balance = 0.5f).toParams()
        assertEquals(-6.02f, right.left.gainDb, 0.01f)
        assertEquals(0f, right.right.gainDb)
        assertEquals(-40f, AudioProfile(balance = -1f).toParams().right.gainDb)
        assertEquals(-3.01f, right.channel(0, 1).gainDb, 0.01f)
    }

    @Test
    fun `interpolates and lands exactly on the target`() {
        val target = boosted.toParams(muffle = true)
        assertEquals(target.left.gainDb / 2, EffectParams.NEUTRAL.towards(target, 0.5f).left.gainDb, 0.001f)
        assertEquals(target, EffectParams.NEUTRAL.towards(target, 1f))
        assertEquals(-18f, target.left.bandsDb.last(), 0.2f)
    }

    @Test
    fun `sliders at zero change nothing and describe what they add`() {
        assertEquals(AudioProfile(), Sliders().applyTo(AudioProfile()))
        assertEquals(emptyList(), Sliders().describe())
        assertEquals(listOf("Low shelf at 100 Hz, +9.0 dB"), Sliders(bass = 100f).describe())
        val loud = Sliders(loudness = 100f).applyTo(AudioProfile())
        assertTrue(loud.compressor.enabled)
        assertEquals(8f, loud.compressor.gainDb)
    }

    @Test
    fun `every mode is silent at zero and safe at full strength`() {
        val off = BassMode.entries.map { Sliders(bassMode = it) } + ClarityMode.entries.map { Sliders(clarityMode = it) } +
            VocalsMode.entries.map { Sliders(vocalsMode = it) } + LoudnessMode.entries.map { Sliders(loudnessMode = it) }
        off.forEach { sliders ->
            assertEquals(AudioProfile(), sliders.applyTo(AudioProfile()))
            assertEquals("Flat", Settings(tunings = mapOf(Settings.MAIN to Tuning(sliders = sliders))).soundName(null, null))
            val full = sliders.copy(bass = 100f, clarity = 100f, vocals = 100f).applyTo(AudioProfile())
            assertTrue(full.eqPeakDb() < 20f)
            assertEquals(0f, full.boostDb, 0.01f)
            // Saving a preset must not change the sound.
            val loud = sliders.copy(loudness = 100f).applyTo(AudioProfile())
            assertEquals(loud, loud.sanitized())
        }
    }

    @Test
    fun `loudness never pushes a full scale signal over the top`() {
        for (mode in LoudnessMode.entries) for (percent in 1..100) {
            val c = Sliders(loudness = percent.toFloat(), loudnessMode = mode).applyTo(AudioProfile()).compressor
            assertTrue(c.thresholdDb - c.thresholdDb / c.ratio + c.gainDb <= 0.3f, "$mode at $percent")
        }
    }

    @Test
    fun `the modes differ where they should`() {
        fun db(sliders: Sliders, hz: Double) = EqCurve(sliders.applyTo(AudioProfile())).db(hz, Side.LEFT)
        fun bass(mode: BassMode, hz: Double) = db(Sliders(bass = 100f, bassMode = mode), hz)
        assertTrue(bass(BassMode.SUBWOOFER, 30.0) > bass(BassMode.NATURAL, 30.0) + 4)
        assertTrue(bass(BassMode.PUNCHY, 70.0) > bass(BassMode.NATURAL, 70.0) + 4)
        val spotlight = Sliders(vocals = 100f, vocalsMode = VocalsMode.SPOTLIGHT)
        assertTrue(db(spotlight, 1800.0) > 4 && db(spotlight, 40.0) < -4 && db(spotlight, 16000.0) < -2)
    }

    @Test
    fun `sliders saved as whole percentages without modes keep their sound`() {
        val json = Settings(tunings = mapOf(Settings.MAIN to Tuning(sliders = Sliders(bass = 40f, clarity = 30f)))).toJson()
        val old = json.replace(Regex(""",\s*"\w+Mode":\s*"NATURAL""""), "").replace("40.0", "40").replace("30.0", "30")
        assertTrue("bassMode" !in old && Regex(""""bass":\s*40\b(?!\.)""").containsMatchIn(old))
        assertEquals(Sliders(bass = 40f, clarity = 30f), Settings.fromJson(old)!!.tuning(null).sliders)
    }
}

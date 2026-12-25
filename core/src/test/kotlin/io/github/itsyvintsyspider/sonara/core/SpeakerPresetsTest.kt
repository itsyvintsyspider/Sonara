package io.github.itsyvintsyspider.sonara.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SpeakerPresetsTest {
    @Test
    fun `speaker presets cut deep bass, lift the low mids and never boost past full scale`() {
        SPEAKER_PRESETS.forEach { (name, profile) ->
            val curve = EqCurve(profile)
            assertTrue(curve.db(40.0, Side.LEFT) < -12, name)
            assertTrue((180..350 step 10).maxOf { curve.db(it.toDouble(), Side.LEFT) } > 1.5, name)
            assertEquals(0f, profile.copy(compressor = Compressor()).boostDb, 0.01f, name)
            val c = profile.compressor
            if (c.enabled) assertTrue(c.thresholdDb - c.thresholdDb / c.ratio + c.gainDb <= 0f, name)
            assertEquals(profile, profile.sanitized())
        }
    }

    @Test
    fun `speaker clean tames harshness and warms the low mids`() {
        val curve = EqCurve(SPEAKER_PRESETS.first { it.name == "Speaker Clean" }.profile)
        listOf(3000.0, 3700.0, 4500.0).forEach { assertTrue(curve.db(it, Side.LEFT) < -3, "$it Hz") }
        assertTrue(curve.db(350.0, Side.LEFT) > 2)
        assertTrue(curve.db(130.0, Side.LEFT) < -2)
        assertEquals(0.0, curve.db(12000.0, Side.LEFT), 1.0)
    }

    @Test
    fun `loud and clear is punchy and airy while keeping peaks under full scale`() {
        val profile = SPEAKER_PRESETS.first { it.name == "Speaker Loud & Clear" }.profile
        val curve = EqCurve(profile)
        assertTrue(curve.db(200.0, Side.LEFT) > 2)
        assertTrue(curve.db(12000.0, Side.LEFT) > 2.5)
        assertTrue(curve.db(500.0, Side.LEFT) < -1 && curve.db(3600.0, Side.LEFT) < -1)
        val c = profile.compressor
        assertTrue(c.thresholdDb - c.thresholdDb / c.ratio + c.gainDb <= -3f)
        assertTrue(profile.limiter.enabled && profile.limiter.thresholdDb <= -3f)
    }
}

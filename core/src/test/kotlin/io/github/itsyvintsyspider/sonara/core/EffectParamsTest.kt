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
        assertEquals(listOf("Low shelf at 100 Hz, +9.0 dB"), Sliders(bass = 100).describe())
        val loud = Sliders(loudness = 100).applyTo(AudioProfile())
        assertTrue(loud.compressor.enabled)
        assertEquals(8f, loud.compressor.gainDb)
    }
}

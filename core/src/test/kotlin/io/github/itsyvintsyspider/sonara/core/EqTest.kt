package io.github.itsyvintsyspider.sonara.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EqTest {
    private fun db(type: FilterType, hz: Int, gain: Float, q: Float, at: Double) =
        Biquad.of(EqFilter(type, hz, gain, q)).magnitudeDb(at)

    @Test
    fun `peak reaches its gain at its frequency and fades away from it`() {
        assertEquals(6.0, db(FilterType.PEAK, 1000, 6f, 1f, 1000.0), 0.001)
        assertEquals(0.0, db(FilterType.PEAK, 1000, 6f, 1f, 20.0), 0.05)
        assertEquals(-6.0, db(FilterType.PEAK, 1000, -6f, 1f, 1000.0), 0.001)
    }

    @Test
    fun `shelves reach full gain on their side and half at the corner`() {
        assertEquals(8.0, db(FilterType.LOW_SHELF, 200, 8f, 0.7071f, 5.0), 0.05)
        assertEquals(4.0, db(FilterType.LOW_SHELF, 200, 8f, 0.7071f, 200.0), 0.05)
        assertEquals(0.0, db(FilterType.LOW_SHELF, 200, 8f, 0.7071f, 10000.0), 0.05)
        assertEquals(8.0, db(FilterType.HIGH_SHELF, 5000, 8f, 0.7071f, 23000.0), 0.1)
        assertEquals(0.0, db(FilterType.HIGH_SHELF, 5000, 8f, 0.7071f, 50.0), 0.05)
    }

    @Test
    fun `pass filters are 3 dB down at the corner and fall 12 dB per octave`() {
        assertEquals(-3.01, db(FilterType.HIGH_PASS, 1000, 0f, 0.7071f, 1000.0), 0.05)
        assertEquals(-3.01, db(FilterType.LOW_PASS, 1000, 0f, 0.7071f, 1000.0), 0.05)
        val octave = db(FilterType.HIGH_PASS, 1000, 0f, 0.7071f, 125.0) - db(FilterType.HIGH_PASS, 1000, 0f, 0.7071f, 62.5)
        assertEquals(12.0, octave, 0.1)
    }

    @Test
    fun `curve respects side and disabled filters`() {
        val curve = EqCurve(
            AudioProfile(
                filters = listOf(
                    EqFilter(frequencyHz = 1000, gainDb = 6f, side = Side.LEFT),
                    EqFilter(frequencyHz = 1000, gainDb = 9f, enabled = false),
                ),
            ),
        )
        assertEquals(6.0, curve.db(1000.0, Side.LEFT), 0.001)
        assertEquals(0.0, curve.db(1000.0, Side.RIGHT), 0.001)
    }

    @Test
    fun `band response lands on each band and includes the sliders`() {
        assertTrue(AudioProfile().bandResponse(6).all { it == 0f })
        val peak = AudioProfile(filters = listOf(EqFilter(frequencyHz = 1000, gainDb = 6f))).bandResponse(6)
        assertEquals(55, peak.size)
        assertEquals(6f, peak[5 * 6], 0.001f)
        assertTrue(Sliders(bass = 100f).applyTo(AudioProfile()).bandResponse(6).first() > 8f)
    }

    @Test
    fun `bands rise in order, cover the range and are never finer than the engine`() {
        val edges = EffectParams.BAND_EDGES_HZ
        assertEquals(127, edges.size)
        assertEquals(20000f, edges.last(), 1f)
        assertTrue(edges.zipWithNext().all { (a, b) -> b - a > 23.4f })
    }
}

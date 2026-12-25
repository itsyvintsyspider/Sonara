package io.github.itsyvintsyspider.sonara.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ToneShapeTest {
    @Test
    fun `interpolates and lands exactly on the target`() {
        val target = ToneShape.of(-6f, muffle = true)
        assertEquals(-3f, ToneShape.FLAT.towards(target, 0.5f).preampDb)
        assertEquals(-9f, ToneShape.FLAT.towards(target, 0.5f).bandGainsDb.last())
        assertEquals(target, ToneShape.FLAT.towards(target, 1f))
    }

    @Test
    fun `never boosts`() {
        val shape = ToneShape.of(20f, muffle = true)
        assertEquals(0f, shape.preampDb)
        assertTrue(shape.bandGainsDb.all { it <= 0f })
        assertEquals(ToneShape.MIN_PREAMP_DB, ToneShape.of(-90f, false).preampDb)
    }
}

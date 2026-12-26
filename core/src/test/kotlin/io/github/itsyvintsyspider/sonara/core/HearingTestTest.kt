package io.github.itsyvintsyspider.sonara.core

import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HearingTestTest {
    /** Plays the whole test to someone who hears tones at or above [threshold]. Returns it with the number of tones. */
    private fun run(threshold: (Side, Int) -> Double): Pair<HearingTest, Int> {
        val test = HearingTest()
        var tones = 0
        while (!test.isDone) {
            assertTrue(test.levelDb in HearingTest.MIN_DB..HearingTest.MAX_DB)
            test.answer(test.levelDb >= threshold(test.side, test.frequencyHz))
            tones++
        }
        return test to tones
    }

    private fun normal(hz: Int) = HearingTest.NORMAL_DB.getValue(hz) - 65

    @Test
    fun `finds each threshold within one step`() {
        val (test, tones) = run { side, hz -> normal(hz) + if (side == Side.LEFT && hz == 4000) 25 else 0 }
        assertEquals(16, test.thresholds.size)
        test.thresholds.forEach { t ->
            val real = normal(t.frequencyHz) + if (t.side == Side.LEFT && t.frequencyHz == 4000) 25 else 0
            assertTrue(t.heard && t.levelDb - real in 0.0..5.0, "$t against $real")
        }
        assertTrue(tones < 140, "$tones tones")
    }

    @Test
    fun `typical hearing at any volume needs almost no correction`() {
        listOf(-10, 0, 10).forEach { volume ->
            val profile = assertNotNull(hearingProfile(run { _, hz -> normal(hz) + volume }.first.thresholds))
            profile.filters.forEach { assertTrue(abs(it.gainDb) <= 2f, "$it") }
        }
    }

    @Test
    fun `a weak ear gets a gentle, capped lift on its own side`() {
        val profile = assertNotNull(
            hearingProfile(run { side, hz -> normal(hz) + if (side == Side.RIGHT && hz >= 8000) 40 else 0 }.first.thresholds),
        )
        val lifted = profile.filters.filter { it.gainDb > 2 }
        assertEquals(setOf(8000, 12000), lifted.map { it.frequencyHz }.toSet())
        assertTrue(lifted.all { it.side == Side.RIGHT && it.gainDb <= 6f })
        assertEquals(profile, profile.sanitized())
        assertEquals(0f, profile.boostDb, 0.01f)
    }

    @Test
    fun `hearing nothing gives no profile, and random answers still finish`() {
        assertNull(hearingProfile(run { _, _ -> 100.0 }.first.thresholds))
        repeat(200) { seed ->
            val random = Random(seed)
            val test = HearingTest()
            var tones = 0
            while (!test.isDone) {
                test.answer(random.nextBoolean())
                tones++
            }
            assertTrue(tones <= 16 * 20)
            hearingProfile(test.thresholds)?.filters?.forEach { assertTrue(abs(it.gainDb) <= 6f) }
        }
    }

    @Test
    fun `beeps play in one ear at the right level without clicks`() {
        val left = beeps(1000, -20, Side.LEFT)
        assertEquals(0.1f, left.max(), 0.001f)
        assertTrue(left.filterIndexed { i, _ -> i % 2 == 1 }.all { it == 0f })
        assertTrue(abs(left[2]) < 0.0001f && abs(left[left.size - 2]) < 0.0001f)
        val both = beeps(1000, -20, Side.BOTH)
        assertTrue(both.indices.step(2).all { both[it] == both[it + 1] })
    }
}

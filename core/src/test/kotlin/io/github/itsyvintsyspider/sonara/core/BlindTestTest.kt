package io.github.itsyvintsyspider.sonara.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BlindTestTest {
    private val warm = AudioProfile(graphicDb = listOf(6f, 5f, 3f) + List(7) { 0f })

    @Test
    fun `counts the sound rather than the letter`() {
        repeat(20) { seed ->
            val test = BlindTest(warm, AudioProfile(), Random(seed))
            var wasA = 0
            while (!test.isDone) {
                val warmIsA = test.sound(Choice.A).graphicDb == warm.graphicDb
                assertTrue(warmIsA != (test.sound(Choice.B).graphicDb == warm.graphicDb))
                if (warmIsA) wasA++
                test.choose(if (test.round == 0) Choice.SAME else if (warmIsA) Choice.A else Choice.B)
            }
            assertEquals(5, wasA)
            assertEquals(listOf(9, 0, 1), listOf(test.firstCount, test.secondCount, test.sameCount))
            assertTrue(test.chance() < BlindTest.UNLIKELY)
        }
    }

    @Test
    fun `chance matches coin flips`() {
        fun chance(first: Int, second: Int): Double {
            val test = BlindTest(warm, AudioProfile(), Random(1))
            repeat(BlindTest.ROUNDS) { n ->
                val firstLetter = if (test.sound(Choice.A).graphicDb == warm.graphicDb) Choice.A else Choice.B
                val other = if (firstLetter == Choice.A) Choice.B else Choice.A
                test.choose(if (n < first) firstLetter else if (n < first + second) other else Choice.SAME)
            }
            return test.chance()
        }
        assertEquals(1.0, chance(5, 5))
        assertEquals(1.0, chance(0, 0))
        assertEquals(2 / 1024.0, chance(10, 0), 1e-9)
        assertEquals(22 / 1024.0, chance(1, 9), 1e-9)
        assertEquals(112 / 1024.0, chance(8, 2), 1e-9)
    }

    @Test
    fun `every pair of presets ends up equally loud, only by turning one down`() {
        val sounds = BUILT_IN_PRESETS.map { it.profile } + AudioProfile(preampDb = -20f) + warm.copy(limiter = Limiter(enabled = false))
        for (first in sounds) for (second in sounds) {
            val (a, b) = matchLoudness(first, second)
            assertEquals(a.loudnessChangeDb(), b.loudnessChangeDb(), 0.3)
            assertTrue(a.loudnessChangeDb() <= first.loudnessChangeDb() + 0.01 && b.loudnessChangeDb() <= second.loudnessChangeDb() + 0.01)
            assertTrue(a.limiter.gainDb >= -12.01f && b.limiter.gainDb >= -12.01f)
        }
    }

    @Test
    fun `loudness follows the settings`() {
        assertEquals(0.0, AudioProfile().loudnessChangeDb(), 0.01)
        assertEquals(-6.0, AudioProfile(preampDb = -6f).loudnessChangeDb(), 0.01)
        assertTrue(Sliders(loudness = 100f).applyTo(AudioProfile()).loudnessChangeDb() > 0)
    }
}

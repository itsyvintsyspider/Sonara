package io.github.itsyvintsyspider.sonara.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SimpleLevelsTest {
    private fun preset(name: String) = Tuning(BUILT_IN_PRESETS.first { it.name == name })
    private fun Tuning.moved(tone: Tone, db: Float) = copy(sliders = slidersAt(tone, db))

    @Test
    fun `sliders follow the preset, and choosing one does not change its sound`() {
        BUILT_IN_PRESETS.forEach { assertEquals(it.profile, Tuning(it).profile) }
        assertTrue(Tone.entries.all { preset("Flat").levelDb(it) == 0f })
        assertTrue(preset("Deep bass").levelDb(Tone.BASS) in 3f..7f)
        assertTrue(preset("Bright").levelDb(Tone.CLARITY) in 2f..4f)
        assertTrue(preset("Spoken word").run { levelDb(Tone.BASS) < -3f && levelDb(Tone.VOCALS) > 1.5f })
        assertEquals(6f, preset("Late night").loudnessDb, 0.01f)
    }

    @Test
    fun `a slider stays where it is put, whatever the preset`() {
        for (preset in BUILT_IN_PRESETS) for (tone in Tone.entries) for (db in listOf(-5f, -0.5f, 0f, 2f, 5f)) {
            val moved = Tuning(preset).moved(tone, db)
            assertEquals(db, moved.levelDb(tone), 0.01f, "${preset.name} $tone")
            assertEquals(moved, moved.sanitized())
            assertEquals(moved.profile, moved.profile.sanitized())
        }
    }

    @Test
    fun `turning a preset's bass down to the middle really takes it away`() {
        val flat = preset("Deep bass").moved(Tone.BASS, 0f)
        listOf(40.0, 50.0, 70.0).forEach { assertEquals(0.0, EqCurve(flat.profile).db(it, Side.LEFT), 1.5, "$it Hz") }
        val back = flat.moved(Tone.BASS, preset("Deep bass").levelDb(Tone.BASS))
        assertEquals(preset("Deep bass"), back)
    }

    @Test
    fun `loudness starts from the preset's compressor and can switch it off`() {
        val late = preset("Late night")
        val off = late.copy(sliders = late.slidersAtLoudness(0f))
        assertEquals(0f, off.loudnessDb)
        assertFalse(off.profile.compressor.enabled)
        val quieter = late.copy(sliders = late.slidersAtLoudness(-4f))
        assertEquals(-4.0, quieter.profile.loudnessChangeDb(), 0.1)
        val other = late.copy(sliders = late.slidersAtLoudness(LoudnessMode.SPEECH))
        assertEquals(75f, other.sliders.loudness, 0.1f)
        assertFalse(preset("Flat").slidersAtLoudness(0f).loudnessOff)
    }

    @Test
    fun `gain shows and replaces the preset's preamp`() {
        val tuning = Tuning(Preset("Quiet", AudioProfile(preampDb = -6f)))
        assertEquals(-6f, tuning.gainDb)
        assertEquals(12f, tuning.withGain(12f).sanitized().profile.preampDb)
        assertEquals(tuning, tuning.withGain(-6f))
    }

    @Test
    fun `a preset saved from Simple brings its sliders back, also after saving and sharing`() {
        val made = preset("Warm").copy(
            sliders = Sliders(gain = -2f, bass = 37f, bassMode = BassMode.PUNCHY, loudness = -20f, dynamicBass = 30f, deEsser = 10f),
        )
        val mine = Preset("Mine", made)
        val settings = Settings.fromJson(Settings().savePreset(mine).toJson())!!
        listOf(mine, settings.userPresets.single(), presetFromFile(mine.toFileText())!!).forEach {
            assertEquals(made.copy(presetName = "Mine"), Tuning(it))
            assertEquals(made.profile, Tuning(it).profile)
        }
        val chosen = settings.copy(tunings = mapOf(Settings.MAIN to Tuning(mine)))
        assertEquals("Mine", chosen.soundName(null, null))
        assertEquals("Mine, adjusted", chosen.copy(tunings = mapOf(Settings.MAIN to Tuning(mine).moved(Tone.VOCALS, 4f))).soundName(null, null))
    }

    @Test
    fun `the saved sound wins when it no longer matches the saved sliders`() {
        val old = Preset("Old", AudioProfile(preampDb = -3f), SimpleSound(AudioProfile(), Sliders(clarity = 50f)))
        assertEquals(AudioProfile(preampDb = -3f), Tuning(old).profile)
        assertEquals(Sliders(), Tuning(old).sliders)
    }

    @Test
    fun `edits from Advanced are shown as they sound`() {
        val edited = preset("Flat").edited { it.copy(filters = listOf(EqFilter(FilterType.LOW_SHELF, 200, 6f, 0.7f))) }
        assertTrue(edited.levelDb(Tone.BASS) in 5f..6.5f)
    }
}

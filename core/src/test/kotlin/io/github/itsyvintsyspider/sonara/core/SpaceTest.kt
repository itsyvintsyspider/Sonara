package io.github.itsyvintsyspider.sonara.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SpaceTest {
    private val hall = Space(Room.HALL, reverb = 30f, width = 50f)
    private val preset = Preset("Live", AudioProfile(space = hall))

    @Test
    fun `nothing is added unless asked for, and comparing removes it`() {
        assertTrue(BUILT_IN_PRESETS.all { it.profile.toParams().space == Space() })
        assertEquals(Space(), EffectParams.NEUTRAL.space)
        assertEquals(hall, preset.profile.toParams().space)
        assertEquals(hall, EffectParams.NEUTRAL.towards(preset.profile.toParams(), 0.1f).space)
    }

    @Test
    fun `it is saved, shared and kept in range`() {
        val settings = Settings().savePreset(preset).copy(tunings = mapOf(Settings.MAIN to Tuning().withSpace(hall)))
        assertEquals(settings, Settings.fromJson(settings.toJson()))
        assertEquals(preset, presetFromFile(preset.toFileText()))
        assertEquals(Space(Room.PLATE, 100f, 0f), AudioProfile(space = Space(Room.PLATE, 500f, Float.NaN)).sanitized().space)
    }

    @Test
    fun `changing it keeps the preset, the sliders and edits from Advanced`() {
        val simple = Tuning(preset).copy(sliders = Sliders(bass = 40f)).withSpace(hall.copy(reverb = 0f))
        assertEquals(0f, simple.profile.space.reverb)
        assertEquals(40f, simple.sliders.bass)
        assertNull(simple.withSpace(hall).sliders.space)
        val edited = Tuning().edited { it.copy(balance = 0.5f) }.withSpace(hall)
        assertEquals(AudioProfile(balance = 0.5f, space = hall), edited.profile)
    }

    @Test
    fun `the sliders say what they added`() {
        assertEquals(listOf("Hall reverb at 30%", "Widening at 50%"), Tuning().withSpace(hall).sliders.describe())
        assertTrue(Tuning().withSpace(Space(Room.HALL)).sliders.describe().isEmpty())
    }
}

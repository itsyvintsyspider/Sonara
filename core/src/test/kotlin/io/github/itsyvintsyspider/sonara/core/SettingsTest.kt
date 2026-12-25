package io.github.itsyvintsyspider.sonara.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SettingsTest {
    private val mine = Preset("Mine", AudioProfile(preampDb = -3f))

    @Test
    fun `survives a round trip without the muffle test`() {
        val settings = Settings(
            enabled = true, selectedApps = setOf("a"), appPresets = mapOf("a" to "Mine"), uiMode = UiMode.ADVANCED,
            tunings = mapOf(Settings.MAIN to Tuning(sliders = Sliders(bass = 20)).edited { it.copy(balance = 0.2f) }),
            userPresets = listOf(mine),
        )
        assertEquals(settings, Settings.fromJson(settings.copy(muffleTest = true).toJson()))
        assertTrue(Settings.isBackup(settings.toJson()))
    }

    @Test
    fun `rejects other files and clamps wild values`() {
        assertNull(Settings.fromJson("not json"))
        assertFalse(Settings.isBackup("{}"))
        val wild = Settings.fromJson(
            """{"mode":"NEW","tunings":{"main":{"base":{"preampDb":900,"graphicDb":[99],"filters":[{"frequencyHz":-5,"q":0}]}}},
               "userPresets":[{"name":"flat","profile":{}}]}""",
        )!!
        val profile = wild.tuning(null).profile
        assertEquals(Mode.LEGACY, wild.mode)
        assertEquals(12f, profile.preampDb)
        assertEquals(listOf(12f) + List(9) { 0f }, profile.graphicDb)
        assertEquals(EqFilter(frequencyHz = 20, q = 0.1f), profile.filters.single())
        assertEquals(emptyList(), wild.userPresets)
    }

    @Test
    fun `app preset wins, then the output's own sound, then the main one`() {
        val settings = Settings(
            perOutput = true,
            tunings = mapOf(Settings.MAIN to Tuning(BUILT_IN_PRESETS[1]), "Buds" to Tuning(BUILT_IN_PRESETS[2])),
            userPresets = listOf(mine), appPresets = mapOf("music" to "Mine"),
        )
        assertEquals(mine.profile, settings.profileFor("Buds", "music"))
        assertEquals(BUILT_IN_PRESETS[2].profile, settings.profileFor("Buds", "game"))
        assertEquals(BUILT_IN_PRESETS[1].profile, settings.profileFor("Car", null))
        assertEquals(BUILT_IN_PRESETS[1].profile, settings.copy(perOutput = false).profileFor("Buds", null))
    }

    @Test
    fun `deleting a preset frees the apps that used it`() {
        val settings = Settings().savePreset(mine).copy(appPresets = mapOf("music" to "Mine")).deletePreset("Mine")
        assertEquals(emptyMap(), settings.appPresets)
        assertFailsWith<IllegalArgumentException> { Settings().savePreset(Preset("FLAT", AudioProfile())) }
    }

    @Test
    fun `restoring keeps effects as they are now`() {
        val restored = Settings(enabled = false, setupDone = true).restoredFrom(Settings(enabled = true, userPresets = listOf(mine)))
        assertFalse(restored.enabled)
        assertTrue(restored.setupDone)
        assertEquals(listOf(mine), restored.userPresets)
    }

    @Test
    fun `advanced edits replace the sliders without losing them`() {
        val edited = Tuning(sliders = Sliders(bass = 50)).edited { it.copy(preampDb = -2f) }
        assertEquals(1, edited.profile.filters.size)
        assertEquals(50, edited.sliders.bass)
        assertEquals(-2f, edited.profile.preampDb)
    }
}

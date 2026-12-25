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
            tunings = mapOf(Settings.MAIN to Tuning(sliders = Sliders(bass = 20f)).edited { it.copy(balance = 0.2f) }),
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
        assertEquals(listOf("flat 2"), wild.userPresets.map { it.name })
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
        val edited = Tuning(sliders = Sliders(bass = 50f)).edited { it.copy(preampDb = -2f) }
        assertEquals(1, edited.profile.filters.size)
        assertEquals(50f, edited.sliders.bass)
        assertEquals(-2f, edited.profile.preampDb)
    }

    @Test
    fun `a saved preset that clashes with a new built-in one is renamed, not lost`() {
        val mine = AudioProfile(balance = 0.5f)
        val old = Settings(
            userPresets = listOf(Preset("Speaker Boosted", mine), Preset("Speaker Boosted 2", AudioProfile())), appPresets = mapOf("game" to "Speaker Boosted"),
            tunings = mapOf(Settings.MAIN to Tuning("Speaker Boosted", mine)),
        )
        val loaded = Settings.fromJson(old.toJson())!!
        assertEquals(listOf("Speaker Boosted 3", "Speaker Boosted 2"), loaded.userPresets.map { it.name })
        assertEquals(mine, loaded.profileFor(null, "game"))
        assertEquals("Speaker Boosted 3", loaded.soundName(null, null))
        assertEquals(loaded, Settings.fromJson(loaded.toJson()))
    }

    @Test
    fun `library keeps one of each sound, never two with the same name, and survives a backup`() {
        fun curve(name: String, db: Float, kind: CurveKind = CurveKind.DDC) = ImportedCurve(kind, name, List(ImportedCurve.POINTS) { db })
        val settings = Settings().addCurves(listOf(curve("A", 1f), curve("A", 1f), curve("A", 2f), curve("A", 1f, CurveKind.IRS)))
        assertEquals(listOf("A", "A 2", "A"), settings.library.map { it.name })
        assertEquals("A 2", settings.named(curve("A", 2f)).name)
        assertEquals(settings, Settings.fromJson(settings.toJson()))
        // An older backup has no library; restoring it must not empty the list.
        assertEquals(settings.library, settings.restoredFrom(Settings()).library)
        assertEquals(1, settings.deleteCurve(settings.library[0]).library.count { it.kind == CurveKind.DDC })
        val many = Settings().addCurves(List(Settings.MAX_LIBRARY + 5) { curve("$it", 1f + it / 100f) })
        assertEquals(Settings.MAX_LIBRARY, many.library.size)
    }
}

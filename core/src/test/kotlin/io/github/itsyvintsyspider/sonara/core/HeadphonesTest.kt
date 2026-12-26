package io.github.itsyvintsyspider.sonara.core

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HeadphonesTest {
    private val list = loadHeadphones()
    private val fix = list.search("Nothing ear (a)").first().load()

    @Test
    fun `every bundled headphone loads within the allowed ranges`() {
        assertTrue(list.size > 6000)
        list.forEach { entry ->
            val headphones = entry.load()
            assertEquals(Headphones.FILTERS, headphones.filters.size, entry.name)
            assertEquals(headphones, headphones.sanitized(), entry.name)
        }
    }

    @Test
    fun `search ignores case, spaces and punctuation and puts the closest first`() {
        assertEquals("Nothing ear (a)", list.search("nothing EAR a").first().name)
        assertTrue(list.search("sony wh1000xm4").all { "WH-1000XM4" in it.name })
        assertTrue(list.search("sony wh1000xm4").isNotEmpty())
        assertEquals("Sennheiser HD 600", list.search("sennheiser hd600").first().name)
        assertTrue(list.search(" - ").isEmpty())
        assertTrue(list.search("no such headphone").isEmpty())
    }

    @Test
    fun `a correction stays when the preset changes and only affects its own output`() {
        val settings = Settings(headphones = mapOf("Buds" to fix), appPresets = mapOf("music" to "Warm"))
        val warm = BUILT_IN_PRESETS.first { it.name == "Warm" }.profile
        assertEquals(fix.filters, settings.profileFor("Buds", null).filters)
        assertEquals(warm.withLayer(fix.filters), settings.profileFor("Buds", "music"))
        assertEquals(AudioProfile(), settings.profileFor("Phone speaker", null))
        assertEquals(warm, settings.profileFor(null, "music"))
        assertEquals(settings, Settings.fromJson(settings.toJson()))
    }

    @Test
    fun `a layer never makes any preset louder than the original allows`() {
        val layers = listOf(fix.filters, quietFilters(60f), quietFilters(60f) + fix.filters)
        layers.forEach { layer ->
            assertTrue(AudioProfile().withLayer(layer).boostDb <= 0.05f)
            BUILT_IN_PRESETS.forEach { preset ->
                assertTrue(preset.profile.withLayer(layer).boostDb <= preset.profile.boostDb.coerceAtLeast(0f) + 0.05f, preset.name)
            }
            val manual = AudioProfile(autoHeadroom = false)
            assertTrue(manual.withLayer(layer).boostDb <= 0.05f)
        }
    }

    @Test
    fun `quiet listening grows smoothly as the volume drops, and stops at its limit`() {
        fun bass(db: Float) = quietFilters(db).firstOrNull()?.gainDb ?: 0f
        assertEquals(0f, bass(0f))
        assertEquals(0f, bass(10f))
        assertEquals(3f, bass(25f))
        assertEquals(6f, bass(40f))
        assertEquals(6f, bass(1000f))
        assertEquals(0f, bass(Float.NaN))
        (0..80).map { bass(it.toFloat()) }.zipWithNext { a, b -> assertTrue(b - a in 0f..0.5f) }
        assertTrue(quietFilters(40f).all { it == it.sanitized() })
    }

    @Test
    fun `damaged saved corrections are brought into range`() {
        val odd = Headphones("x".repeat(500), "y", List(40) { EqFilter(FilterType.PEAK, 999999, Float.NaN, 900f) }).sanitized()
        assertEquals(Headphones.FILTERS, odd.filters.size)
        assertTrue(odd.filters.all { it == it.sanitized() })
        assertContains(odd.name, "xxx")
        assertTrue(odd.name.length < 200)
    }

    @Test
    fun `strength scales the correction, from nothing to all of it`() {
        fun profile(strength: Float) = Settings(headphones = mapOf("Buds" to fix.copy(strength = strength))).profileFor("Buds", null)
        assertEquals(AudioProfile(), profile(0f))
        assertEquals(fix.filters, profile(100f).filters)
        fix.filters.zip(profile(50f).filters) { full, half -> assertEquals(full.gainDb / 2, half.gainDb, 0.001f) }
        assertTrue(profile(50f).boostDb <= 0.05f)
        // Saved before strength existed.
        val old = Settings.fromJson("""{"headphones":{"Buds":{"name":"A","measuredBy":"B","filters":[]}}}""")!!
        assertEquals(100f, old.headphones.getValue("Buds").strength)
        assertEquals(100f, fix.copy(strength = Float.NaN).sanitized().strength)
    }
}

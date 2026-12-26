package io.github.itsyvintsyspider.sonara.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class WidgetStateTest {
    private val running = Settings(enabled = true, setupDone = true)

    @Test
    fun `status says what is heard`() {
        assertEquals("Tap to set up", widgetState(Settings(), null).status)
        assertEquals("On", widgetState(running, null).status)
        assertEquals("Bypassed", widgetState(running.copy(bypassed = true), null).status)
        val off = widgetState(running.copy(enabled = false, bypassed = true), null)
        assertEquals("Off", off.status)
        assertFalse(off.bypassed)
    }

    @Test
    fun `it shows the sound of the current output and offers starred presets first`() {
        val settings = running.copy(
            perOutput = true, tunings = mapOf("Buds" to Tuning(BUILT_IN_PRESETS[1])), favourites = setOf("Late night"),
        )
        assertEquals("Warm", widgetState(settings, "Buds").sound)
        assertEquals("Flat", widgetState(settings, "Phone speaker").sound)
        assertEquals(listOf("Late night", "Flat", "Warm"), widgetState(settings, null).choices)
    }

    @Test
    fun `dragging a slider redraws it once, not for every step`() {
        fun at(bass: Float) = widgetState(running.copy(tunings = mapOf(Settings.MAIN to Tuning(sliders = Sliders(bass = bass)))), null)
        assertEquals("Flat, adjusted", at(10f).sound)
        assertEquals(at(10f), at(60f))
    }

    @Test
    fun `each widget can have its own presets`() {
        val settings = running.copy(widgetPresets = mapOf(7 to listOf("Late night", "Gone", "Bright"), 8 to listOf("Gone")))
        assertEquals(listOf("Late night", "Bright"), widgetState(settings, null, 7).choices)
        assertEquals(listOf("Flat", "Warm", "Bright"), widgetState(settings, null, 8).choices)
        // They belong to this phone's home screen, so a backup does not replace them.
        assertEquals(settings.widgetPresets, settings.restoredFrom(Settings(widgetPresets = mapOf(9 to listOf("Flat")))).widgetPresets)
    }
}

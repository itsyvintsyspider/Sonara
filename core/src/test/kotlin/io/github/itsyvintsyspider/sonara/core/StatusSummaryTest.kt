package io.github.itsyvintsyspider.sonara.core

import kotlin.test.Test
import kotlin.test.assertEquals

class StatusSummaryTest {
    private val settings = Settings(
        mode = Mode.NON_LEGACY, tunings = mapOf(Settings.MAIN to Tuning(BUILT_IN_PRESETS[1])), appPresets = mapOf("game" to "Bright"),
    )

    private fun status(session: Int, pkg: String?, state: AttachState = AttachState.ACTIVE) = EffectStatus(Target(session, pkg), state)

    private fun summary(settings: Settings, vararg statuses: EffectStatus) =
        statusSummary(settings, null, statuses.toList()) { it.uppercase() }

    @Test
    fun `one app shows its sound`() {
        assertEquals(StatusSummary("MUSIC", "Warm \u00b7 Active"), summary(settings, status(1, "music"), status(2, "music")))
        assertEquals(StatusSummary("All audio", "Warm \u00b7 Active"), summary(settings, status(0, null)))
    }

    @Test
    fun `several apps get a line each with their own preset or problem`() {
        assertEquals(
            listOf("MUSIC: Another app has control", "GAME: Bright \u00b7 Active"),
            summary(settings, status(1, "music", AttachState.NO_CONTROL), status(2, "game")).lines,
        )
    }

    @Test
    fun `bypass wins and edits are named`() {
        assertEquals("Effects bypassed", summary(settings.copy(bypassed = true), status(1, "music")).title)
        assertEquals("Custom", Settings(tunings = mapOf(Settings.MAIN to Tuning().edited { it })).soundName(null, null))
        assertEquals("Flat, adjusted", Settings(tunings = mapOf(Settings.MAIN to Tuning(sliders = Sliders(5f)))).soundName(null, null))
    }
}

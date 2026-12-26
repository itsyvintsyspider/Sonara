package io.github.itsyvintsyspider.sonara.core

import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ScheduleTest {
    private val night = 23 * 60
    private val day = 12 * 60
    private fun tuning(name: String) = Tuning(BUILT_IN_PRESETS.first { it.name == name })
    private val usual = mapOf(Settings.MAIN to tuning("Warm"), "Buds" to tuning("Bright").copy(sliders = Sliders(bass = 20f)))
    private val settings = Settings(tunings = usual, perOutput = true, schedule = Schedule(on = true))

    @Test
    fun `it changes every output at night and brings each one back`() {
        assertSame(settings, settings.scheduled(day))
        val late = settings.scheduled(night)
        assertEquals("Late night", late.soundName(null, null))
        assertEquals("Late night", late.soundName("Buds", null))
        assertSame(late, late.scheduled(2 * 60))
        assertEquals(settings, late.scheduled(7 * 60))
    }

    @Test
    fun `a sound picked by hand stays until the next scheduled time`() {
        val late = settings.scheduled(night)
        val picked = late.copy(tunings = late.tunings + ("Buds" to tuning("Deep bass")) + ("Car" to tuning("Bright")))
        assertSame(picked, picked.scheduled(night + 30))
        val morning = picked.scheduled(day)
        assertEquals(usual.getValue("Buds"), morning.tuning("Buds"))
        assertEquals("Bright", morning.soundName("Car", null))
    }

    @Test
    fun `a sound never touched before goes back to flat`() {
        val fresh = Settings(schedule = Schedule(on = true))
        assertEquals(fresh, fresh.scheduled(night).scheduled(day))
    }

    @Test
    fun `it is remembered after a restart and does not disturb a listening test`() {
        val late = Settings.fromJson(settings.scheduled(night).toJson())!!
        assertEquals(settings.scheduled(night), late)
        assertEquals(settings, late.scheduled(day))
        assertSame(late.paused, false)
        val testing = settings.copy(trial = AudioProfile())
        assertSame(testing, testing.scheduled(night))
    }

    @Test
    fun `changing the schedule counts at once`() {
        val late = settings.scheduled(night)
        assertEquals("Spoken word", late.reschedule(night) { it.copy(preset = "Spoken word") }.soundName(null, null))
        assertEquals(usual, late.reschedule(night) { it.copy(on = false) }.tunings)
        assertEquals(usual, late.reschedule(night) { it.copy(from = 23 * 60 + 30) }.tunings)
        assertEquals("Late night", settings.copy(schedule = Schedule()).reschedule(night) { it.copy(on = true) }.soundName(null, null))
    }

    @Test
    fun `renaming and deleting presets reaches the schedule and the widgets`() {
        val mine = settings.savePreset(Preset("Mine", AudioProfile(preampDb = -3f)))
            .copy(tunings = mapOf(Settings.MAIN to Tuning("Mine")), widgetPresets = mapOf(7 to listOf("Mine", "Flat")))
            .reschedule(day) { it.copy(preset = "Mine") }.scheduled(night)
        val renamed = mine.renamePreset("Mine", "Yours")
        assertEquals("Yours", renamed.schedule.preset)
        assertEquals("Yours", renamed.schedule.usual!!.getValue(Settings.MAIN).presetName)
        assertEquals(listOf("Yours", "Flat"), renamed.widgetPresets[7])
        val deleted = renamed.deletePreset("Yours")
        assertFalse(deleted.schedule.on)
        assertEquals(listOf("Flat"), deleted.widgetPresets[7])
        assertNull(deleted.scheduled(night).schedule.usual)
    }

    @Test
    fun `times may cross midnight or not`() {
        val overnight = Schedule(from = 1320, until = 420)
        assertTrue(overnight.covers(1320) && overnight.covers(0) && overnight.covers(419))
        assertFalse(overnight.covers(420) || overnight.covers(1319))
        val office = Schedule(from = 540, until = 1020)
        assertTrue(office.covers(540) && !office.covers(1020) && !office.covers(0))
        assertFalse(Schedule(from = 60, until = 60).covers(60))
    }

    @Test
    fun `the next change is always ahead, also when the clocks change`() {
        val schedule = Schedule(on = true)
        fun next(now: String) = schedule.nextChange(ZonedDateTime.parse(now)).toString()
        assertEquals("2026-12-26T22:00+05:00", next("2026-12-26T07:00:00+05:00"))
        assertEquals("2026-12-27T07:00+05:00", next("2026-12-26T22:00:00+05:00"))
        // Germany skips from 02:00 to 03:00 in this night.
        assertEquals("2026-03-29T07:00+02:00[Europe/Berlin]", next("2026-03-28T23:00:00+01:00[Europe/Berlin]"))
        assertNull(Schedule().nextChange(ZonedDateTime.now()))
        assertNull(Schedule(on = true, from = 5, until = 5).nextChange(ZonedDateTime.now()))
    }
}

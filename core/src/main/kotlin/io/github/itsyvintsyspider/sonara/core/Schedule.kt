package io.github.itsyvintsyspider.sonara.core

import java.time.ZonedDateTime
import kotlinx.serialization.Serializable

/** Uses [preset] every day between two times, given in minutes after midnight. */
@Serializable
data class Schedule(
    val on: Boolean = false,
    val from: Int = 22 * 60,
    val until: Int = 7 * 60,
    val preset: String = "Late night",
    /** The sounds to go back to, kept while the preset is in use. */
    val usual: Map<String, Tuning>? = null,
) {
    fun covers(minute: Int) = if (from <= until) minute in from until until else minute >= from || minute < until

    /** When the sound changes next, in the time zone of [now]. */
    fun nextChange(now: ZonedDateTime): ZonedDateTime? {
        if (!on || from == until) return null
        return listOf(from, until).minOf { minute ->
            val today = now.toLocalDate().atTime(minute / 60, minute % 60)
            today.atZone(now.zone).takeIf { it > now } ?: today.plusDays(1).atZone(now.zone)
        }
    }

    fun sanitized() = copy(
        from = from.coerceIn(0, LAST_MINUTE), until = until.coerceIn(0, LAST_MINUTE), usual = usual?.mapValues { it.value.sanitized() },
    )

    private companion object {
        const val LAST_MINUTE = 24 * 60 - 1
    }
}

/**
 * These settings as the schedule wants them at [minute] of the day. Changes the sound only when a scheduled time has
 * passed, however late this is called, so a sound picked by hand stays until the next one.
 */
fun Settings.scheduled(minute: Int): Settings {
    if (paused || comparing || trial != null) return this
    val found = presets.find { it.name == schedule.preset }
    val wanted = schedule.on && found != null && schedule.covers(minute)
    return when {
        wanted && schedule.usual == null -> copy(
            tunings = (tunings.keys + Settings.MAIN).associateWith { Tuning(found) }, schedule = schedule.copy(usual = tunings),
        )
        !wanted -> usualSound()
        else -> this
    }
}

/** Changes the schedule itself. A new preset or time counts at once. */
fun Settings.reschedule(minute: Int, change: (Schedule) -> Schedule): Settings =
    usualSound().let { it.copy(schedule = change(it.schedule)) }.scheduled(minute)

/** Ends the scheduled sound. Outputs first used in the meantime have no usual sound, so they keep what they have. */
private fun Settings.usualSound(): Settings {
    val usual = schedule.usual ?: return this
    return copy(tunings = tunings - Settings.MAIN + usual, schedule = schedule.copy(usual = null))
}

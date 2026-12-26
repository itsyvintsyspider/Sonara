package io.github.itsyvintsyspider.sonara.engine

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.itsyvintsyspider.sonara.SettingsStore
import io.github.itsyvintsyspider.sonara.core.scheduled
import io.github.itsyvintsyspider.sonara.sonara
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

fun minuteOfDay() = LocalTime.now().toSecondOfDay() / 60

/** Applies the preset schedule on time while Sonara runs, and soon after the phone wakes otherwise. */
class PresetSchedule(private val context: Context, private val store: SettingsStore) {
    fun check() = store.update { it.scheduled(minuteOfDay()) }

    suspend fun run() = store.flow.map { listOf(it.schedule, it.paused, it.comparing, it.trial != null) }.distinctUntilChanged().collectLatest {
        while (true) {
            check()
            val now = ZonedDateTime.now()
            val next = store.flow.value.schedule.nextChange(now)
            setAlarm(next)
            if (next == null) break
            // Stands still while the phone sleeps, which is what the alarm is for.
            delay(Duration.between(now, next).toMillis() + 1)
        }
    }

    /** Does not wake the phone: while it sleeps, nothing is playing. */
    private fun setAlarm(time: ZonedDateTime?) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(
            context, 0, Intent(context, ScheduleReceiver::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        if (time == null) alarms.cancel(intent) else alarms.setWindow(AlarmManager.RTC, time.toInstant().toEpochMilli(), WINDOW_MS, intent)
    }

    private companion object {
        /** The shortest that Android allows without a permission for exact alarms. */
        const val WINDOW_MS = 10 * 60 * 1000L
    }
}

/**
 * Runs at scheduled times, and when the clock or time zone is changed. The action is not checked, because every one
 * means the same: look at the time again. Other apps cannot reach it.
 */
@SuppressLint("UnsafeProtectedBroadcastReceiver")
class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = context.sonara.restartSchedule()
}

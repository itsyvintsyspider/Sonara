package io.github.itsyvintsyspider.sonara.ui

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.itsyvintsyspider.sonara.core.Schedule
import io.github.itsyvintsyspider.sonara.core.Settings
import io.github.itsyvintsyspider.sonara.core.reschedule
import io.github.itsyvintsyspider.sonara.engine.minuteOfDay
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** A minute of the day, the way the phone shows times. */
fun Context.timeText(minute: Int): String = LocalTime.of(minute / 60, minute % 60)
    .format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(this)) "HH:mm" else "h:mm a"))

@Composable
fun ScheduleCard(settings: Settings, update: ((Settings) -> Settings) -> Unit) {
    val context = LocalContext.current
    val schedule = settings.schedule
    var picking by remember { mutableStateOf<Picking?>(null) }
    fun change(change: (Schedule) -> Schedule) = update { it.reschedule(minuteOfDay(), change) }

    SectionCard("Preset schedule", SonaraIcons.Theme) {
        SwitchRow("Change preset by time", "Uses one preset between two times, every day. Then your usual sound comes back.", schedule.on) { on ->
            // The chosen preset may have been deleted since.
            change { it.copy(on = on, preset = if (settings.presets.any { p -> p.name == it.preset }) it.preset else Schedule().preset) }
        }
        if (schedule.on) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ picking = Picking.FROM }) { Text("From ${context.timeText(schedule.from)}") }
                OutlinedButton({ picking = Picking.UNTIL }) { Text("Until ${context.timeText(schedule.until)}") }
            }
            ChoiceRow(settings.orderedPresets.map { it.name }, schedule.preset, { it }) { name -> change { it.copy(preset = name) } }
            Text(
                if (schedule.from == schedule.until) {
                    "Pick two different times."
                } else {
                    "If you choose another sound in between, it stays until the next time. Apps with their own preset keep it."
                },
            )
        }
    }
    picking?.let { which ->
        TimeDialog(if (which == Picking.FROM) schedule.from else schedule.until, { picking = null }) { minute ->
            change { if (which == Picking.FROM) it.copy(from = minute) else it.copy(until = minute) }
        }
    }
}

private enum class Picking { FROM, UNTIL }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(minute: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(minute / 60, minute % 60, DateFormat.is24HourFormat(LocalContext.current))
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { TimePicker(state) },
        confirmButton = {
            TextButton({
                onDismiss()
                onPick(state.hour * 60 + state.minute)
            }) { Text("Set") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

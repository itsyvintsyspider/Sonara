package io.github.itsyvintsyspider.sonara.widget

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.itsyvintsyspider.sonara.engine.SonaraService
import io.github.itsyvintsyspider.sonara.sonara

fun Context.togglePower() {
    val store = sonara.settings
    val on = !store.flow.value.enabled
    store.update { it.copy(enabled = on, bypassed = false) }
    // Android allows this after a tap on a widget or shortcut. If a phone refuses, do not claim that effects are on.
    if (on) runCatching { SonaraService.start(this) }.onFailure { store.update { it.copy(enabled = false) } }
}

/** Taps on the widgets' buttons. */
class WidgetActions : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val store = context.sonara.settings
        when (intent.action) {
            POWER -> context.togglePower()
            BYPASS -> store.update { it.copy(bypassed = !it.bypassed) }
            NEXT -> store.nextPreset()
            CHOOSE -> store.flow.value.presets.find { it.name == intent.identifier }?.let(store::choose)
        }
        refreshWidgets(context)
    }

    companion object {
        const val POWER = "io.github.itsyvintsyspider.sonara.widget.POWER"
        const val BYPASS = "io.github.itsyvintsyspider.sonara.widget.BYPASS"
        const val NEXT = "io.github.itsyvintsyspider.sonara.widget.NEXT"
        const val CHOOSE = "io.github.itsyvintsyspider.sonara.widget.CHOOSE"

        /** [preset] goes in the identifier because, unlike extras, it keeps the intents for different presets apart. */
        fun intent(context: Context, action: String, preset: String? = null): PendingIntent = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, WidgetActions::class.java).setAction(action).setIdentifier(preset)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
            PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

package io.github.itsyvintsyspider.sonara.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.itsyvintsyspider.sonara.sonara

class RestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val expected = intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        if (expected && context.sonara.settings.flow.value.enabled) SonaraService.start(context)
    }
}

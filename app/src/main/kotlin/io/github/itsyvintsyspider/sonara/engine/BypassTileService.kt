package io.github.itsyvintsyspider.sonara.engine

import android.app.PendingIntent
import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.itsyvintsyspider.sonara.R
import io.github.itsyvintsyspider.sonara.sonara
import io.github.itsyvintsyspider.sonara.ui.MainActivity

/** Panic bypass. Opens the app when effects are switched off altogether. */
class BypassTileService : TileService() {
    override fun onStartListening() = refresh()

    override fun onClick() {
        if (sonara.settings.flow.value.enabled) {
            sonara.settings.update { it.copy(bypassed = !it.bypassed) }
            refresh()
        } else {
            startActivityAndCollapse(
                PendingIntent.getActivity(
                    this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
                ),
            )
        }
    }

    private fun refresh() {
        val settings = sonara.settings.flow.value
        qsTile?.apply {
            state = if (settings.enabled && !settings.bypassed) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = getString(R.string.app_name)
            subtitle = when {
                !settings.enabled -> "Off"
                settings.bypassed -> "Bypassed"
                else -> "On"
            }
            updateTile()
        }
    }
}

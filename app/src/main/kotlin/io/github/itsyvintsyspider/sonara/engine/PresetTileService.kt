package io.github.itsyvintsyspider.sonara.engine

import android.app.AlertDialog
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.view.ContextThemeWrapper
import io.github.itsyvintsyspider.sonara.sonara

/** Shows the current preset, and lists all of them when tapped. */
class PresetTileService : TileService() {
    override fun onStartListening() = refresh()

    override fun onClick() {
        if (isLocked) unlockAndRun(::choose) else choose()
    }

    private fun choose() {
        val settings = sonara.settings.flow.value
        val presets = settings.orderedPresets
        val tuning = settings.tuning(sonara.output.current.value)
        val current = if (tuning.custom == null) presets.indexOfFirst { it.name == tuning.presetName } else -1
        showDialog(
            AlertDialog.Builder(ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_DayNight))
                .setTitle("Preset")
                .setSingleChoiceItems(presets.map { it.name }.toTypedArray(), current) { dialog, index ->
                    sonara.settings.choose(presets[index])
                    refresh()
                    dialog.dismiss()
                }
                .setNegativeButton("Cancel", null)
                .create(),
        )
    }

    private fun refresh() {
        val settings = sonara.settings.flow.value
        qsTile?.apply {
            state = if (settings.enabled && !settings.bypassed) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            subtitle = settings.soundName(sonara.output.current.value, null)
            updateTile()
        }
    }
}

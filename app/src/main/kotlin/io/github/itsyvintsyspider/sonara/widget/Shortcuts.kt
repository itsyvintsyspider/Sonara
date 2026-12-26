package io.github.itsyvintsyspider.sonara.widget

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Bundle
import android.widget.Toast
import io.github.itsyvintsyspider.sonara.R
import io.github.itsyvintsyspider.sonara.sonara
import io.github.itsyvintsyspider.sonara.ui.MainActivity

/** Fills the menu shown when the app's icon is held, with things that the widgets do not offer. */
fun setShortcuts(context: Context) {
    fun shortcut(id: String, label: String, icon: Int, intent: Intent, rank: Int) = ShortcutInfo.Builder(context, id)
        .setShortLabel(label).setIcon(Icon.createWithResource(context, icon)).setIntent(intent).setRank(rank).build()

    fun action(name: String) = Intent(context, ShortcutActivity::class.java).setAction(name)
    val shortcuts = listOf(
        shortcut("power", "Effects on or off", R.drawable.shortcut_power, action(ShortcutActivity.POWER), 0),
        shortcut("quiet", "Quiet listening on or off", R.drawable.shortcut_quiet, action(ShortcutActivity.QUIET), 1),
        shortcut("headphones", "Headphones", R.drawable.shortcut_headphones, MainActivity.headphones(context), 2),
        shortcut("blind", "Blind A/B", R.drawable.shortcut_blind, MainActivity.blindTest(context), 3),
    )
    // Some phones have no home screen that supports them.
    runCatching { context.getSystemService(ShortcutManager::class.java).dynamicShortcuts = shortcuts }
}

/** Shortcuts can only open an activity, so this one switches something without showing a page. */
class ShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = sonara.settings
        val message = when (intent.action) {
            POWER -> {
                togglePower()
                if (store.flow.value.enabled) "Effects on" else "Effects off"
            }
            QUIET -> {
                store.update { it.copy(quietListening = !it.quietListening) }
                val settings = store.flow.value
                when {
                    !settings.quietListening -> "Quiet listening off"
                    !settings.enabled -> "Quiet listening on. Effects are off."
                    else -> "Quiet listening on"
                }
            }
            else -> null
        }
        if (message != null) Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        finish()
    }

    companion object {
        const val POWER = "io.github.itsyvintsyspider.sonara.shortcut.POWER"
        const val QUIET = "io.github.itsyvintsyspider.sonara.shortcut.QUIET"
    }
}

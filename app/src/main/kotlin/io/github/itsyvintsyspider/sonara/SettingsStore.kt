package io.github.itsyvintsyspider.sonara

import android.content.Context
import androidx.core.content.edit
import io.github.itsyvintsyspider.sonara.core.Mode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Settings(
    val enabled: Boolean = false,
    val bypassed: Boolean = false,
    val mode: Mode = Mode.LEGACY,
    val selectedApps: Set<String> = emptySet(),
    val preampDb: Float = 0f,
    val muffleTest: Boolean = false,
    val setupDone: Boolean = false,
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(load())
    val flow: StateFlow<Settings> = state.asStateFlow()

    @Synchronized
    fun update(change: (Settings) -> Settings) {
        val next = change(state.value)
        if (next == state.value) return
        prefs.edit {
            putBoolean("enabled", next.enabled)
            putBoolean("bypassed", next.bypassed)
            putString("mode", next.mode.name)
            putStringSet("selectedApps", next.selectedApps)
            putFloat("preampDb", next.preampDb)
            putBoolean("muffleTest", next.muffleTest)
            putBoolean("setupDone", next.setupDone)
        }
        state.value = next
    }

    private fun load() = Settings(
        enabled = prefs.getBoolean("enabled", false),
        bypassed = prefs.getBoolean("bypassed", false),
        mode = Mode.entries.find { it.name == prefs.getString("mode", null) } ?: Mode.LEGACY,
        selectedApps = prefs.getStringSet("selectedApps", null)?.toSet().orEmpty(),
        preampDb = prefs.getFloat("preampDb", 0f),
        muffleTest = prefs.getBoolean("muffleTest", false),
        setupDone = prefs.getBoolean("setupDone", false),
    )
}

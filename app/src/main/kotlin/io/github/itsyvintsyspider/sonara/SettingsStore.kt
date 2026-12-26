package io.github.itsyvintsyspider.sonara

import android.content.Context
import android.os.SystemClock
import androidx.core.content.edit
import io.github.itsyvintsyspider.sonara.core.Mode
import io.github.itsyvintsyspider.sonara.core.Preset
import io.github.itsyvintsyspider.sonara.core.Settings
import io.github.itsyvintsyspider.sonara.core.Tuning
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsStore(context: Context, private val output: StateFlow<String?>) {
    private class Undo(val key: String, val tuning: Tuning)

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(load())
    val flow: StateFlow<Settings> = state.asStateFlow()

    private val undoStack = ArrayDeque<Undo>()
    private var lastControl: String? = null
    private var lastTuneAt = 0L
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    @Synchronized
    fun update(change: (Settings) -> Settings) {
        val next = change(state.value)
        if (next == state.value) return
        prefs.edit {
            putString(KEY, next.copy(library = emptyList()).toJson())
            // Kept apart because it is large and other settings change many times a second while a slider moves.
            if (next.library != state.value.library) putString(LIBRARY_KEY, Settings(library = next.library).toJson())
        }
        state.value = next
    }

    /**
     * Changes the sound for the current output and remembers the old one for undo. Quick repeats from the
     * same [control], such as dragging a slider, count as one step.
     */
    @Synchronized
    fun tune(control: String, change: (Tuning) -> Tuning) {
        val settings = state.value
        val key = settings.tuningKey(output.value)
        val before = settings.tuning(output.value)
        val after = change(before)
        if (after == before) return
        val now = SystemClock.elapsedRealtime()
        if (control != lastControl || now - lastTuneAt > SAME_STEP_MS || undoStack.lastOrNull()?.key != key) {
            undoStack.addLast(Undo(key, before))
            if (undoStack.size > MAX_UNDO) undoStack.removeFirst()
            _canUndo.value = true
        }
        lastControl = control
        lastTuneAt = now
        update { it.copy(tunings = it.tunings + (key to after)) }
    }

    /** A preset always starts from its own sound, without earlier slider moves or edits. Undo brings those back. */
    fun choose(preset: Preset) = tune("preset") { Tuning(preset) }

    @Synchronized
    fun nextPreset() = choose(state.value.nextPreset(output.value))

    @Synchronized
    fun renamePreset(from: String, to: String) {
        update { it.renamePreset(from, to) }
        // So that undo does not bring back a name that no longer exists.
        undoStack.replaceAll { step ->
            if (step.tuning.presetName == from) Undo(step.key, step.tuning.copy(presetName = to)) else step
        }
    }

    @Synchronized
    fun undo() {
        val step = undoStack.removeLastOrNull() ?: return
        _canUndo.value = undoStack.isNotEmpty()
        lastControl = null
        update { it.copy(tunings = it.tunings + (step.key to step.tuning)) }
    }

    private fun load(): Settings {
        val library = prefs.getString(LIBRARY_KEY, null)?.let(Settings::fromJson)?.library.orEmpty()
        prefs.getString(KEY, null)?.let { return (Settings.fromJson(it) ?: Settings()).copy(library = library) }
        // Version 0.1.0 stored separate values.
        return Settings(
            enabled = prefs.getBoolean("enabled", false),
            mode = Mode.entries.find { it.name == prefs.getString("mode", null) } ?: Mode.LEGACY,
            selectedApps = prefs.getStringSet("selectedApps", null)?.toSet().orEmpty(),
            setupDone = prefs.getBoolean("setupDone", false),
        )
    }

    private companion object {
        const val KEY = "json"
        const val LIBRARY_KEY = "library"
        const val SAME_STEP_MS = 1000L
        const val MAX_UNDO = 50
    }
}

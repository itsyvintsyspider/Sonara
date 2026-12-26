package io.github.itsyvintsyspider.sonara

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import io.github.itsyvintsyspider.sonara.core.widgetState
import io.github.itsyvintsyspider.sonara.engine.EffectEngine
import io.github.itsyvintsyspider.sonara.engine.OutputMonitor
import io.github.itsyvintsyspider.sonara.engine.PresetSchedule
import io.github.itsyvintsyspider.sonara.widget.refreshWidgets
import io.github.itsyvintsyspider.sonara.widget.setShortcuts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SonaraApp : Application() {
    val output by lazy { OutputMonitor(this) }
    val settings by lazy { SettingsStore(this, output.current) }
    val engine by lazy { EffectEngine() }
    val schedule by lazy { PresetSchedule(this, settings) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var scheduleJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        restartSchedule()
        scope.launch {
            combine(settings.flow, output.current) { s, output -> widgetState(s, output) to s.widgetPresets }
                .distinctUntilChanged().collect { refreshWidgets(this@SonaraApp) }
        }
        scope.launch {
            settings.flow.first { it.setupDone }
            setShortcuts(this@SonaraApp)
        }
    }

    /** Works out the next scheduled time again, for example after the clock was changed. Main thread only. */
    fun restartSchedule() {
        scheduleJob?.cancel()
        schedule.check()
        scheduleJob = scope.launch { schedule.run() }
    }

    /** Also called when the wallpaper's colours change. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        refreshWidgets(this)
    }
}

val Context.sonara: SonaraApp get() = applicationContext as SonaraApp

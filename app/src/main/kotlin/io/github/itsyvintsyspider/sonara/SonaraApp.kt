package io.github.itsyvintsyspider.sonara

import android.app.Application
import android.content.Context
import io.github.itsyvintsyspider.sonara.engine.EffectEngine
import io.github.itsyvintsyspider.sonara.engine.OutputMonitor

class SonaraApp : Application() {
    val output by lazy { OutputMonitor(this) }
    val settings by lazy { SettingsStore(this, output.current) }
    val engine by lazy { EffectEngine() }
}

val Context.sonara: SonaraApp get() = applicationContext as SonaraApp

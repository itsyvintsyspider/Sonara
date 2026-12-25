package io.github.itsyvintsyspider.sonara

import android.app.Application
import android.content.Context
import io.github.itsyvintsyspider.sonara.engine.EffectEngine

class SonaraApp : Application() {
    val settings by lazy { SettingsStore(this) }
    val engine by lazy { EffectEngine() }
}

val Context.sonara: SonaraApp get() = applicationContext as SonaraApp

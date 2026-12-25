package io.github.itsyvintsyspider.sonara.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json

@Serializable
enum class UiMode { SIMPLE, ADVANCED }

/** A preset plus the Simple sliders, or [custom] once anything was edited in Advanced. */
@Serializable
data class Tuning(
    val presetName: String = "Flat",
    val base: AudioProfile = AudioProfile(),
    val sliders: Sliders = Sliders(),
    val custom: AudioProfile? = null,
) {
    constructor(preset: Preset) : this(preset.name, preset.profile)

    val profile: AudioProfile get() = custom ?: sliders.applyTo(base)

    fun edited(change: (AudioProfile) -> AudioProfile) = copy(custom = change(profile))

    fun sanitized() = Tuning(presetName, base.sanitized(), sliders.sanitized(), custom?.sanitized())
}

@Serializable
data class Settings(
    val enabled: Boolean = false,
    val bypassed: Boolean = false,
    val mode: Mode = Mode.LEGACY,
    val selectedApps: Set<String> = emptySet(),
    /** Package name to preset name; apps not listed use the main sound. */
    val appPresets: Map<String, String> = emptyMap(),
    val setupDone: Boolean = false,
    /** Null until the user has chosen. */
    val uiMode: UiMode? = null,
    val look: Look = Look(),
    /** Main page cards the user has folded (true) or opened (false); others use their default. */
    val foldedCards: Map<String, Boolean> = emptyMap(),
    val perOutput: Boolean = false,
    /** Keyed by output device name, or [MAIN]. */
    val tunings: Map<String, Tuning> = emptyMap(),
    val userPresets: List<Preset> = emptyList(),
    /** Not saved, so a forgotten test cannot leave the sound dull after a restart. */
    @Transient val muffleTest: Boolean = false,
) {
    val presets: List<Preset> get() = BUILT_IN_PRESETS + userPresets

    fun tuningKey(output: String?) = if (perOutput && output != null) output else MAIN

    /** An output without its own sound yet starts from the main one. */
    fun tuning(output: String?): Tuning = tunings[tuningKey(output)] ?: tunings[MAIN] ?: Tuning()

    fun profileFor(output: String?, packageName: String?): AudioProfile =
        appPresets[packageName]?.let { name -> presets.find { it.name == name } }?.profile ?: tuning(output).profile

    /** Short name for what an app is hearing. */
    fun soundName(output: String?, packageName: String?): String {
        appPresets[packageName]?.takeIf { name -> presets.any { it.name == name } }?.let { return it }
        val tuning = tuning(output)
        return when {
            tuning.custom != null -> "Custom"
            tuning.sliders != Sliders() -> "${tuning.presetName}, adjusted"
            else -> tuning.presetName
        }
    }

    fun savePreset(preset: Preset): Settings {
        require(isValidPresetName(preset.name))
        return copy(userPresets = userPresets.filter { it.name != preset.name } + preset)
    }

    fun deletePreset(name: String) = copy(
        userPresets = userPresets.filter { it.name != name },
        appPresets = appPresets.filterValues { it != name },
    )

    fun toJson(): String = JSON.encodeToString(serializer(), this)

    /** Takes sounds, presets and app choices from [backup], but not whether effects are running. */
    fun restoredFrom(backup: Settings) = backup.copy(
        enabled = enabled, bypassed = bypassed, setupDone = setupDone, uiMode = backup.uiMode ?: uiMode,
    )

    private fun sanitized() = copy(
        tunings = tunings.mapValues { it.value.sanitized() },
        userPresets = userPresets.filter { isValidPresetName(it.name) }.distinctBy { it.name }
            .map { it.copy(profile = it.profile.sanitized()) },
    )

    companion object {
        const val MAIN = "main"
        private const val MAX_NAME = 40
        private val JSON = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true }

        fun isValidPresetName(name: String) =
            name.isNotBlank() && name.length <= MAX_NAME && BUILT_IN_PRESETS.none { it.name.equals(name, ignoreCase = true) }

        /** Null when [text] is not a Sonara settings file. Values outside the allowed ranges are clamped. */
        fun fromJson(text: String): Settings? =
            runCatching { JSON.decodeFromString(serializer(), text).sanitized() }.getOrNull()

        /** Every valid file has these, so an unrelated JSON file is not mistaken for an empty backup. */
        fun isBackup(text: String) = "\"tunings\"" in text && "\"userPresets\"" in text && fromJson(text) != null
    }
}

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
    private constructor(name: String, sound: SimpleSound) : this(name, sound.base, sound.sliders)

    /** The saved profile is what counts: if a newer version's sliders sound different, it is used on its own. */
    constructor(preset: Preset) : this(
        preset.name,
        preset.simple?.takeIf { it.sliders.applyTo(it.base) == preset.profile } ?: SimpleSound(preset.profile, Sliders()),
    )

    val profile: AudioProfile get() = custom ?: sliders.applyTo(base)

    fun edited(change: (AudioProfile) -> AudioProfile) = copy(custom = change(profile))

    /** Overall level in dB. Edits from Advanced are kept, as they have the same control in their preamp. */
    val gainDb: Float get() = (custom?.preampDb ?: (base.preampDb + sliders.gain)).coerceIn(Sliders.GAIN_DB)

    fun withGain(db: Float) =
        if (custom == null) copy(sliders = sliders.copy(gain = db - base.preampDb)) else copy(custom = custom.copy(preampDb = db))

    /** Works in both views, so like [withGain] this keeps edits from Advanced. */
    fun withSpace(space: Space) =
        if (custom == null) copy(sliders = sliders.copy(space = space.takeIf { it != base.space })) else copy(custom = custom.copy(space = space))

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
    /** Headphone corrections, keyed by output device name. */
    val headphones: Map<String, Headphones> = emptyMap(),
    /** Outputs the user has already been asked about. */
    val knownOutputs: Set<String> = emptySet(),
    /** Adds bass and treble at low volume. */
    val quietListening: Boolean = false,
    val userPresets: List<Preset> = emptyList(),
    /** Names of starred presets, built-in or not. */
    val favourites: Set<String> = emptySet(),
    /** Imported curves to choose from. Sounds hold their own copy, so deleting one here does not change a preset. */
    val library: List<ImportedCurve> = emptyList(),
    val schedule: Schedule = Schedule(),
    /** Names of the presets on each home screen widget, by its id. Widgets not listed choose for themselves. */
    val widgetPresets: Map<Int, List<String>> = emptyMap(),
    /** Not saved, so a forgotten test cannot leave the sound dull after a restart. */
    @Transient val muffleTest: Boolean = false,
    /** Not saved: lifts all effects while the hearing test plays its tones. */
    @Transient val paused: Boolean = false,
    /** Not saved: replaces every app's sound during a blind test. */
    @Transient val trial: AudioProfile? = null,
    /** Not saved: plays the original sound while the compare button is held. */
    @Transient val comparing: Boolean = false,
) {
    val presets: List<Preset> get() = BUILT_IN_PRESETS + userPresets

    /** Favourites first, as shown to the user. */
    val orderedPresets: List<Preset> get() = presets.sortedByDescending { it.name in favourites }

    /** The preset after the current one, among the favourites if there are at least two, otherwise among all. */
    fun nextPreset(output: String?): Preset {
        val choices = presets.filter { it.name in favourites }.takeIf { it.size >= 2 } ?: presets
        return choices[(choices.indexOfFirst { it.name == tuning(output).presetName } + 1) % choices.size]
    }

    fun tuningKey(output: String?) = if (perOutput && output != null) output else MAIN

    /** An output without its own sound yet starts from the main one. */
    fun tuning(output: String?): Tuning = tunings[tuningKey(output)] ?: tunings[MAIN] ?: Tuning()

    fun profileFor(output: String?, packageName: String?): AudioProfile = corrected(
        output, appPresets[packageName]?.let { name -> presets.find { it.name == name } }?.profile ?: tuning(output).profile,
    )

    /** [profile] as heard through [output], including its headphone correction. */
    fun corrected(output: String?, profile: AudioProfile) = profile.withLayer(headphones[output]?.layer.orEmpty())

    /** Short name for what an app is hearing. */
    fun soundName(output: String?, packageName: String?): String {
        appPresets[packageName]?.takeIf { name -> presets.any { it.name == name } }?.let { return it }
        val tuning = tuning(output)
        return when {
            tuning.custom != null -> "Custom"
            presets.any { it.name == tuning.presetName && Tuning(it) == tuning } -> tuning.presetName
            tuning.sliders.describe().isNotEmpty() -> "${tuning.presetName}, adjusted"
            else -> tuning.presetName
        }
    }

    fun savePreset(preset: Preset): Settings {
        require(isValidPresetName(preset.name))
        val exists = userPresets.any { it.name == preset.name }
        return copy(userPresets = if (exists) userPresets.map { if (it.name == preset.name) preset else it } else userPresets + preset)
    }

    /** [preset] under the name it has, or would get, in the user's list. */
    fun named(preset: Preset): Preset {
        if (preset in presets) return preset
        val name = (sequenceOf(preset.name) + generateSequence(2) { it + 1 }.map { "${preset.name.take(MAX_NAME - 5)} $it" })
            .first { isValidPresetName(it) && isFree(it) }
        return preset.copy(name = name)
    }

    /** Adds a preset from someone else without replacing any of the user's own. */
    fun addPreset(preset: Preset): Settings = named(preset).let { if (it in presets) this else savePreset(it) }

    fun canRename(from: String, to: String) = isValidPresetName(to) && isFree(to, except = from)

    fun renamePreset(from: String, to: String): Settings {
        require(canRename(from, to))
        return renamed(mapOf(from to to))
    }

    /** Moves one of the user's presets by [steps] places in their list. */
    fun movePreset(name: String, steps: Int): Settings {
        val from = userPresets.indexOfFirst { it.name == name }
        val to = from + steps
        if (from < 0 || to !in userPresets.indices) return this
        return copy(userPresets = userPresets.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun toggleFavourite(name: String) = copy(favourites = if (name in favourites) favourites - name else favourites + name)

    private fun isFree(name: String, except: String? = null) =
        userPresets.none { it.name != except && it.name.equals(name, ignoreCase = true) }

    fun deletePreset(name: String) = copy(
        userPresets = userPresets.filter { it.name != name },
        appPresets = appPresets.filterValues { it != name },
        favourites = favourites - name,
        schedule = if (schedule.preset == name) schedule.copy(on = false) else schedule,
        widgetPresets = widgetPresets.mapValues { it.value - name },
    )

    /** [curve] as it is, or would be, called in the library. */
    fun named(curve: ImportedCurve): ImportedCurve {
        val sameKind = library.filter { it.kind == curve.kind }
        sameKind.find { it.left == curve.left && it.right == curve.right }?.let { return it }
        val name = (sequenceOf(curve.name) + generateSequence(2) { it + 1 }.map { "${curve.name.take(ImportedCurve.MAX_NAME - 4)} $it" })
            .first { name -> sameKind.none { it.name == name } }
        return curve.copy(name = name, enabled = true)
    }

    /** Skips curves already in the library, and any that no longer fit. */
    fun addCurves(curves: List<ImportedCurve>): Settings = curves.fold(this) { settings, curve ->
        val named = settings.named(curve)
        if (named in settings.library || settings.library.size >= MAX_LIBRARY) settings else settings.copy(library = settings.library + named)
    }

    fun deleteCurve(curve: ImportedCurve) = copy(library = library - curve)

    fun toJson(): String = JSON.encodeToString(serializer(), this)

    /** Takes sounds, presets and app choices from [backup], but not whether effects are running. */
    fun restoredFrom(backup: Settings) = backup.copy(
        enabled = enabled, bypassed = bypassed, setupDone = setupDone, uiMode = backup.uiMode ?: uiMode,
        library = addCurves(backup.library).library, widgetPresets = widgetPresets,
    )

    /** Renames the user's presets that share a name with a built-in one added later, so they are kept. */
    private fun withoutNameClashes(): Settings {
        val taken = userPresets.map { it.name }.toMutableSet()
        val renamed = userPresets.filter { user -> BUILT_IN_PRESETS.any { it.name.equals(user.name, ignoreCase = true) } }
            .associate { user ->
                user.name to generateSequence(2) { it + 1 }.map { "${user.name} $it" }.first(taken::add)
            }
        return renamed(renamed)
    }

    /** Applies new preset [names], keyed by the old ones, everywhere a preset is mentioned. */
    private fun renamed(names: Map<String, String>) = copy(
        userPresets = userPresets.map { it.copy(name = names[it.name] ?: it.name) },
        appPresets = appPresets.mapValues { names[it.value] ?: it.value },
        tunings = tunings.renamed(names),
        favourites = favourites.map { names[it] ?: it }.toSet(),
        schedule = schedule.copy(preset = names[schedule.preset] ?: schedule.preset, usual = schedule.usual?.renamed(names)),
        widgetPresets = widgetPresets.mapValues { (_, presets) -> presets.map { names[it] ?: it } },
    )

    private fun Map<String, Tuning>.renamed(names: Map<String, String>) =
        mapValues { (_, tuning) -> tuning.copy(presetName = names[tuning.presetName] ?: tuning.presetName) }

    private fun sanitized() = copy(
        tunings = tunings.mapValues { it.value.sanitized() },
        headphones = headphones.mapValues { it.value.sanitized() },
        schedule = schedule.sanitized(),
        userPresets = userPresets.filter { isValidPresetName(it.name) }.distinctBy { it.name }
            .map { it.sanitized() },
        favourites = favourites.filter { name -> presets.any { it.name == name } }.toSet(),
        library = library.mapNotNull { it.sanitized() }.distinctBy { it.kind to it.name }.take(MAX_LIBRARY),
    )

    companion object {
        const val MAIN = "main"
        const val MAX_LIBRARY = 200
        const val MAX_NAME = 40
        private val JSON = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true }

        fun isValidPresetName(name: String) =
            name.isNotBlank() && name.length <= MAX_NAME && BUILT_IN_PRESETS.none { it.name.equals(name, ignoreCase = true) }

        /** Null when [text] is not a Sonara settings file. Values outside the allowed ranges are clamped. */
        fun fromJson(text: String): Settings? =
            runCatching { JSON.decodeFromString(serializer(), text).withoutNameClashes().sanitized() }.getOrNull()

        /** Every valid file has these, so an unrelated JSON file is not mistaken for an empty backup. */
        fun isBackup(text: String) = "\"tunings\"" in text && "\"userPresets\"" in text && fromJson(text) != null
    }
}

package io.github.itsyvintsyspider.sonara.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One preset as a file to send to someone. [sonaraPreset] is the format version, and marks the file as ours. */
@Serializable
private data class PresetFile(val sonaraPreset: Int, val name: String, val profile: AudioProfile, val simple: SimpleSound? = null)

private val JSON = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true }

fun Preset.toFileText(): String = JSON.encodeToString(PresetFile.serializer(), PresetFile(1, name, profile, simple))

/** Safe on any system, whatever the preset is called. */
val Preset.fileName: String
    get() = "Sonara-" + name.map { if (it.isLetterOrDigit()) it else '-' }.joinToString("") + ".json"

/** Null when [text] is not a Sonara preset. The name is tidied and values outside the allowed ranges are clamped. */
fun presetFromFile(text: String): Preset? = runCatching {
    val file = JSON.decodeFromString(PresetFile.serializer(), text)
    val name = file.name.map { if (it.isISOControl()) ' ' else it }.joinToString("").trim().take(Settings.MAX_NAME).trim()
    Preset(name.ifEmpty { "Shared preset" }, file.profile, file.simple).sanitized()
}.getOrNull()

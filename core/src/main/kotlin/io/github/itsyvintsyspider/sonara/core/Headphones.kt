package io.github.itsyvintsyspider.sonara.core

import kotlinx.serialization.Serializable

/** A correction that evens out one headphone model, from AutoEq. Works underneath whichever preset is chosen. */
@Serializable
data class Headphones(
    val name: String,
    val measuredBy: String,
    val filters: List<EqFilter>,
    /** In percent. Below 100, the headphones keep some of their own character. */
    val strength: Float = 100f,
) {
    /** What is added to the sound. */
    val layer: List<EqFilter> get() = if (strength == 0f) emptyList() else filters.map { it.copy(gainDb = it.gainDb * strength / 100) }

    /** For after the name, such as " at 60%". */
    val strengthNote: String get() = if (strength == 100f) "" else " at ${strength.toInt()}%"

    fun sanitized() = Headphones(
        name.take(MAX_TEXT), measuredBy.take(MAX_TEXT),
        // AutoEq uses larger gains than the filters people set by hand.
        filters.take(FILTERS).map { it.sanitized().copy(gainDb = it.gainDb.within(GAIN_DB, 0f)) },
        strength.within(0f..100f, 100f),
    )

    companion object {
        const val FILTERS = 10
        private val GAIN_DB = -20f..20f
        private const val MAX_TEXT = 120
    }
}

/** One line of the bundled list. Its filters are only read once it is chosen. */
class HeadphoneEntry(val name: String, val measuredBy: String, val kind: String, private val filters: String) {
    internal val searchable = squash(name)

    fun load() = Headphones(
        name, measuredBy,
        filters.split(',').mapIndexed { index, filter ->
            val (hz, gain, q) = filter.split(' ')
            val type = when (index) {
                0 -> FilterType.LOW_SHELF
                5 -> FilterType.HIGH_SHELF
                else -> FilterType.PEAK
            }
            EqFilter(type, hz.toInt(), gain.toFloat(), q.toFloat())
        },
    )
}

/** Takes a moment, so not for the main thread. The list is built by tools/headphones.py. */
fun loadHeadphones(): List<HeadphoneEntry> =
    HeadphoneEntry::class.java.getResourceAsStream("/headphones.tsv")!!.bufferedReader().useLines { lines ->
        lines.map { line -> line.split('\t').let { (name, by, kind, filters) -> HeadphoneEntry(name, by, kind, filters) } }.toList()
    }

/** Every word of [query] has to appear, ignoring case, spaces and punctuation, so "sony wh1000" finds "Sony WH-1000XM4". */
fun List<HeadphoneEntry>.search(query: String): List<HeadphoneEntry> {
    val words = query.split(' ').map(::squash).filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    val whole = squash(query)
    return filter { entry -> words.all { it in entry.searchable } }
        .sortedWith(compareBy({ it.searchable != whole }, { !it.searchable.startsWith(whole) }, { it.name.lowercase() }))
}

private fun squash(text: String) = text.filter { it.isLetterOrDigit() }.lowercase()

/** Adds [layer] underneath this sound, with its own headroom where the sound does not make room by itself. */
fun AudioProfile.withLayer(layer: List<EqFilter>): AudioProfile {
    if (layer.isEmpty()) return this
    val room = if (autoHeadroom) 0f else AudioProfile(filters = layer).eqPeakDb()
    return copy(filters = layer + filters, preampDb = preampDb - room)
}

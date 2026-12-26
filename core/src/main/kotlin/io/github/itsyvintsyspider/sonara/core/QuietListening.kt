package io.github.itsyvintsyspider.sonara.core

import kotlin.math.roundToInt

/**
 * Bass and a little treble for low volume, where ears hear them less than the middle. [attenuationDb] is how far
 * the volume is below its maximum. A gentle, capped version of what the ISO 226 loudness curves suggest.
 */
fun quietFilters(attenuationDb: Float): List<EqFilter> {
    val bass = halves(((attenuationDb - START_DB) * SLOPE).within(0f..MAX_BASS_DB, 0f))
    if (bass == 0f) return emptyList()
    return listOf(
        EqFilter(FilterType.LOW_SHELF, 110, bass, 0.7f),
        EqFilter(FilterType.HIGH_SHELF, 8000, halves(bass / 3), 0.7f),
    )
}

/** Whole steps, so that the effects are not updated for differences nobody hears. */
private fun halves(db: Float) = (db * 2).roundToInt() / 2f

private const val START_DB = 10f
private const val SLOPE = 0.2f
private const val MAX_BASS_DB = 6f

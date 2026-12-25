package io.github.itsyvintsyspider.sonara.core

/** Everything the engine applies to an effect, in dB. The limiter is always on and not part of this. */
data class ToneShape(val preampDb: Float, val bandGainsDb: List<Float>) {
    init {
        require(bandGainsDb.size == BAND_EDGES_HZ.size)
    }

    fun towards(target: ToneShape, fraction: Float): ToneShape {
        val f = fraction.coerceIn(0f, 1f)
        if (f == 1f) return target
        return ToneShape(
            preampDb + (target.preampDb - preampDb) * f,
            bandGainsDb.zip(target.bandGainsDb) { a, b -> a + (b - a) * f },
        )
    }

    companion object {
        /** Upper edge of each octave band. */
        val BAND_EDGES_HZ =
            listOf(44f, 88f, 177f, 355f, 710f, 1420f, 2840f, 5680f, 11360f, 20000f)

        const val MIN_PREAMP_DB = -12f

        val FLAT = ToneShape(0f, BAND_EDGES_HZ.map { 0f })

        /** Only ever cuts. [muffle] is an obvious treble cut used to hear whether an effect is working. */
        fun of(preampDb: Float, muffle: Boolean) = ToneShape(
            preampDb.coerceIn(MIN_PREAMP_DB, 0f),
            BAND_EDGES_HZ.map { if (muffle && it > 1420f) -18f else 0f },
        )
    }
}

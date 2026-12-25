package io.github.itsyvintsyspider.sonara.core

/**
 * For phone speakers. All but Speaker Loud & Clear and Speaker Clean are based on presets in JackHack96's EasyEffects-Presets, © 2018 Matteo Iervasi, MIT License (shown in Look and feel),
 * and reworked: bass that small speakers cannot play is removed, and the warmth moved up to where they can.
 */
internal val SPEAKER_PRESETS = listOf(
    Preset(
        "Speaker Loud & Clear",
        AudioProfile(
            filters = listOf(
                // Deep bass moves a small speaker the most and is heard the least, so it goes first.
                EqFilter(FilterType.HIGH_PASS, 130, 0f, 0.8f),
                EqFilter(FilterType.PEAK, 190, 4f, 1.2f),
                EqFilter(FilterType.PEAK, 450, -2.5f, 1f),
                EqFilter(FilterType.PEAK, 3600, -2f, 1.5f),
                EqFilter(FilterType.HIGH_SHELF, 9000, 4f, 0.7f),
            ),
            // The attack lets drum hits through before it holds the body of the sound down.
            compressor = Compressor(
                enabled = true, attackMs = 25f, releaseMs = 120f, ratio = 2f, thresholdDb = -18f, kneeDb = 8f, gainDb = 5f,
            ),
            // Keeps peaks under full scale, where phone speakers and their protection start to distort.
            limiter = Limiter(thresholdDb = -3f),
        ),
    ),
    Preset(
        "Speaker Clean",
        AudioProfile(
            filters = listOf(
                EqFilter(FilterType.HIGH_PASS, 100, 0f, 0.7f),
                // Tighter upper bass, warmer low mids, less harshness.
                EqFilter(FilterType.PEAK, 150, -2.5f, 1.4f),
                EqFilter(FilterType.PEAK, 330, 3f, 0.8f),
                EqFilter(FilterType.PEAK, 3700, -4.5f, 1.3f),
            ),
        ),
    ),
    Preset(
        "Speaker Auto Gain",
        AudioProfile(
            filters = listOf(
                EqFilter(FilterType.HIGH_PASS, 120, 0f, 0.7f),
                EqFilter(FilterType.PEAK, 280, 4f, 0.7f),
                EqFilter(FilterType.PEAK, 1130, -3.5f, 1f),
                EqFilter(FilterType.HIGH_SHELF, 7000, 3f, 0.7f),
            ),
            // Slow, so it evens out the volume between songs more than within them.
            compressor = Compressor(
                enabled = true, attackMs = 200f, releaseMs = 1000f, ratio = 4f, thresholdDb = -26f, kneeDb = 10f, gainDb = 12f,
            ),
        ),
    ),
    Preset(
        "Speaker Perfect EQ",
        AudioProfile(
            filters = listOf(
                EqFilter(FilterType.HIGH_PASS, 110, 0f, 0.7f),
                EqFilter(FilterType.PEAK, 240, 3f, 0.8f),
                EqFilter(FilterType.PEAK, 900, -2f, 1f),
                EqFilter(FilterType.PEAK, 4000, 2f, 1.2f),
                EqFilter(FilterType.HIGH_SHELF, 9000, 3f, 0.7f),
            ),
        ),
    ),
    Preset(
        "Speaker Boosted",
        AudioProfile(
            filters = listOf(
                EqFilter(FilterType.HIGH_PASS, 110, 0f, 0.7f),
                EqFilter(FilterType.PEAK, 220, 6f, 0.7f),
                EqFilter(FilterType.PEAK, 4000, 4f, 1f),
                EqFilter(FilterType.HIGH_SHELF, 10000, 2f, 0.7f),
            ),
            compressor = Compressor(enabled = true, ratio = 2.5f, thresholdDb = -20f, kneeDb = 8f, gainDb = 8f),
        ),
    ),
)

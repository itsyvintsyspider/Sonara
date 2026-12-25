package io.github.itsyvintsyspider.sonara.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

@Serializable
enum class LookStyle(val label: String) {
    EXPRESSIVE("Expressive"),

    /** Saved under its first name, so existing settings and backups keep working. */
    @SerialName("DOT_MATRIX")
    NOTHING("Nothing-inspired"),
}

/** [hue] is a CIE LCh angle; null follows the wallpaper. */
@Serializable
enum class Accent(val label: String, val hue: Double?, val chroma: Double = 48.0) {
    WALLPAPER("Wallpaper", null),
    MONO("Black and white", 30.0, 0.0),
    RED("Red", 30.0),
    ORANGE("Orange", 60.0),
    YELLOW("Yellow", 90.0),
    GREEN("Green", 145.0),
    TEAL("Teal", 195.0),
    BLUE("Blue", 270.0),
    VIOLET("Violet", 305.0),
    PINK("Pink", 355.0),
}

@Serializable
enum class TextStyleChoice(val label: String) { CLEAN("Clean"), ROUNDED("Rounded"), PHONE("Phone's font") }

@Serializable
data class Look(
    val style: LookStyle = LookStyle.EXPRESSIVE,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val pureBlack: Boolean = false,
    val accent: Accent = Accent.WALLPAPER,
    val text: TextStyleChoice = TextStyleChoice.CLEAN,
) {
    /** The Nothing-inspired style is designed in black and white, so it starts there; the colour can still be changed after. */
    fun withStyle(new: LookStyle) = when {
        new == style -> this
        new == LookStyle.NOTHING -> copy(style = new, accent = Accent.MONO)
        else -> copy(style = new, accent = if (accent == Accent.MONO) Accent.WALLPAPER else accent)
    }
}

/**
 * Opaque ARGB colour at a given [tone] (CIE L*, 0 black to 100 white). Equal tone steps give equal contrast for
 * every hue, so text stays readable whichever accent is chosen. Chroma is lowered until the colour fits sRGB.
 */
fun toneColor(hue: Double, chroma: Double, tone: Int): Int {
    var c = chroma
    while (true) {
        val rgb = lchToLinearRgb(tone.toDouble(), c, hue)
        if (c <= 0 || rgb.all { it in -0.0005..1.0005 }) {
            return rgb.fold(0xFF) { acc, channel -> (acc shl 8) or encode(channel) }
        }
        c = (c - 1).coerceAtLeast(0.0)
    }
}

private fun lchToLinearRgb(l: Double, c: Double, h: Double): List<Double> {
    fun inverse(t: Double) = if (t > 6.0 / 29) t * t * t else 3 * (6.0 / 29).pow(2) * (t - 4.0 / 29)
    val fy = (l + 16) / 116
    // D65 white
    val x = 0.95047 * inverse(fy + c * cos(h * PI / 180) / 500)
    val y = inverse(fy)
    val z = 1.08883 * inverse(fy - c * sin(h * PI / 180) / 200)
    return listOf(
        3.2404542 * x - 1.5371385 * y - 0.4985314 * z,
        -0.9692660 * x + 1.8760108 * y + 0.0415560 * z,
        0.0556434 * x - 0.2040259 * y + 1.0572252 * z,
    )
}

private fun encode(linear: Double): Int {
    val v = linear.coerceIn(0.0, 1.0)
    return ((if (v <= 0.0031308) 12.92 * v else 1.055 * v.pow(1 / 2.4) - 0.055) * 255).roundToInt()
}

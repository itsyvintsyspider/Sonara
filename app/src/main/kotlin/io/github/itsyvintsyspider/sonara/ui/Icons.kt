package io.github.itsyvintsyspider.sonara.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Sonara's own line icons, drawn on a 24 by 24 grid. */
object SonaraIcons {
    val Effects = icon("M4 10V14M8 7V17M12 3.5V20.5M16 7V17M20 10V14")
    val Presets = icon("M4 7L12 3L20 7L12 11ZM4 12L12 16L20 12M4 17L12 21L20 17")
    val Bass = icon("M12 3A9 9 0 1 0 12 21A9 9 0 1 0 12 3M12 8A4 4 0 1 0 12 16A4 4 0 1 0 12 8M12 12H12.01")
    val Clarity = icon("M11 4L13 10L19 12L13 14L11 20L9 14L3 12L9 10ZM19 3V7M17 5H21")
    val Vocals = icon("M12 3A3 3 0 0 0 9 6V11A3 3 0 0 0 15 11V6A3 3 0 0 0 12 3M5 11A7 7 0 0 0 19 11M12 18V21M9 21H15")
    val Loudness = icon("M4 9V15H8L13 19V5L8 9ZM16.5 9A4 4 0 0 1 16.5 15M19 6A8 8 0 0 1 19 18")
    val Curve = icon("M3 17C7 17 7 7 11 7S14 14 17 14S19 11 21 11")
    val Parametric = icon("M3 12H7M11 12H21M9 10A2 2 0 1 0 9 14A2 2 0 1 0 9 10M3 6H14M18 6H21M16 4A2 2 0 1 0 16 8A2 2 0 1 0 16 4M3 18H12M16 18H21M14 16A2 2 0 1 0 14 20A2 2 0 1 0 14 16")
    val Graphic = icon("M6 4V20M12 4V20M18 4V20M4 9H8M10 15H14M16 7H20")
    val Levels = icon("M4 16A8.5 8.5 0 1 1 20 16M12 15L16 9")
    val Balance = icon("M4 12H20M8 8L4 12L8 16M16 8L20 12L16 16")
    val Reverb = icon("M5 10V14M9 7V17M13 9V15M17 10.5V13.5M21 11.7V12.3")
    val Multiband = icon("M5 3V21M12 3V21M19 3V21M3 9H7M10 15H14M17 7H21")
    val DeEsser = icon("M16 6C15 4.5 13.5 4 12 4C9.5 4 8 5.5 8 7.5C8 12 16 11 16 16C16 18.5 14 20 12 20C10 20 8.5 19 8 17.5")
    val Compressor = icon("M12 3V9M9 6.5L12 9.5L15 6.5M12 21V15M9 17.5L12 14.5L15 17.5M4 12H20")
    val Limiter = icon("M3 6H21M3 17C5 17 5 10 7.5 10H10C12 10 12 17 14 17S16 10 18 10H21")
    val Sliders = icon("M4 8H20M4 16H20M9 6V10M15 14V18")

    val Settings = icon("M4 7H12M18 7H20M4 17H6M12 17H20M15 4.5A2.5 2.5 0 1 0 15 9.5A2.5 2.5 0 1 0 15 4.5M9 14.5A2.5 2.5 0 1 0 9 19.5A2.5 2.5 0 1 0 9 14.5")
    val Back = icon("M20 12H4M10 6L4 12L10 18", mirrored = true)
    val Undo = icon("M8 5L4 9L8 13M4 9H15A5 5 0 0 1 15 19H9")
    val Reset = icon("M9 19L4 14L13 5L20 12L13 19ZM8.5 9.5L15.5 16.5M9 19H20")
    val Save = icon("M4 4H16L20 8V20H4ZM8 4V9H15V4M8 20V14H16V20")
    val Delete = icon("M4 7H20M9 7V4H15V7M6.5 7L7.5 20H16.5L17.5 7")
    val Collapse = icon("M6 15L12 9L18 15")
    val Theme = icon("M20 14A8.5 8.5 0 1 1 10 4A7 7 0 0 0 20 14")
    val Palette = icon("M12 3C8 8 6 11 6 14.5A6 6 0 0 0 18 14.5C18 11 16 8 12 3")
    val Text = icon("M5 7V5H19V7M12 5V19M9 19H15")
    val Wallpaper = icon("M4 5H20V19H4ZM4 16L9 11L13 15L15 13L20 17")
    val View = icon("M4 5H20V19H4ZM4 10H20M10 10V19")
    val Route = icon("M4 12H10M10 12L15 6H20M10 12L15 18H20")
    val Output = icon("M4 15V12A8 8 0 0 1 20 12V15M4 14H7V20H4ZM17 14H20V20H17Z")
    val Backup = icon("M12 4V15M8 11L12 15L16 11M4 19H20")
    val Hearing = icon("M7 9A5.5 5.5 0 0 1 18 9C18 13 14 13.5 14 17A3 3 0 0 1 8.5 18.5M10 9A2.5 2.5 0 0 1 15 9C15 11 13 11 12.5 13")
    val Help = icon("M12 3A9 9 0 1 0 12 21A9 9 0 1 0 12 3M12 11V16M12 7.5H12.01")

    private const val STAR = "M12 3.5L14.6 9L20.5 9.7L16.1 13.8L17.3 19.7L12 16.7L6.7 19.7L7.9 13.8L3.5 9.7L9.4 9Z"
    val Star = icon(STAR)
    val Starred = icon(STAR, filled = true)
    val More = icon("M12 5H12.01M12 12H12.01M12 19H12.01")

    private fun icon(path: String, mirrored: Boolean = false, filled: Boolean = false) = ImageVector.Builder(
        autoMirror = mirrored,
        defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).addPath(
        addPathNodes(path),
        fill = if (filled) SolidColor(Color.Black) else null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()
}

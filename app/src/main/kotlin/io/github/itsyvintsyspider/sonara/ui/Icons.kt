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
    val Compressor = icon("M12 3V9M9 6.5L12 9.5L15 6.5M12 21V15M9 17.5L12 14.5L15 17.5M4 12H20")
    val Limiter = icon("M3 6H21M3 17C5 17 5 10 7.5 10H10C12 10 12 17 14 17S16 10 18 10H21")
    val Sliders = icon("M4 8H20M4 16H20M9 6V10M15 14V18")

    private fun icon(path: String) = ImageVector.Builder(
        defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).addPath(
        addPathNodes(path),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 2f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()
}

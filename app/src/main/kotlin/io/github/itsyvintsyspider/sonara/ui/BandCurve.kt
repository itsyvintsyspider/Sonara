package io.github.itsyvintsyspider.sonara.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.itsyvintsyspider.sonara.core.AudioProfile
import io.github.itsyvintsyspider.sonara.core.bandResponse

private const val STEPS = 6
private const val RANGE_DB = 15f

/** Read-only shape of the sound, marked at the ten graphic EQ bands. */
@Composable
fun BandCurve(profile: AudioProfile) {
    val target = remember(profile.graphicDb, profile.filters, profile.imports) { profile.bandResponse(STEPS) }
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    val progress = remember { Animatable(1f) }
    fun shown() = from.zip(to) { a, b -> a + (b - a) * progress.value }
    LaunchedEffect(target) {
        if (target != to) {
            from = shown()
            to = target
            progress.snapTo(0f)
            progress.animateTo(1f)
        }
    }

    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant)
    val labels = AudioProfile.GRAPHIC_HZ.map { if (it < 1000) "$it" else "${it / 1000}k" }
    val spoken = labels.indices.map { "${labels[it]} ${formatted(target[it * STEPS], 0)}" }.joinToString()

    Canvas(
        Modifier.fillMaxWidth().height(132.dp).semantics { contentDescription = "Sound shape in decibels by frequency: $spoken" },
    ) {
        val side = 12.dp.toPx()
        val bottom = size.height - 22.dp.toPx()
        val middle = bottom / 2
        val points = shown().mapIndexed { i, db ->
            Offset(
                side + (size.width - 2 * side) * i / (labels.lastIndex * STEPS),
                middle - db.coerceIn(-RANGE_DB, RANGE_DB) / RANGE_DB * (middle - 6.dp.toPx()),
            )
        }
        val line = Path().apply { points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
        val fill = Path().apply {
            addPath(line)
            lineTo(points.last().x, middle)
            lineTo(points.first().x, middle)
            close()
        }
        drawLine(colors.outlineVariant, Offset(0f, middle), Offset(size.width, middle))
        // Strongest away from the middle line, so boosts and cuts both read as solid.
        val tint = colors.primary.copy(alpha = 0.35f)
        drawPath(fill, Brush.verticalGradient(listOf(tint, Color.Transparent, tint), 0f, bottom))
        drawPath(line, colors.primary, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        labels.forEachIndexed { band, label ->
            val point = points[band * STEPS]
            drawLine(colors.outlineVariant, Offset(point.x, middle), point)
            drawCircle(colors.primary, 4.dp.toPx(), point)
            val text = measurer.measure(label, labelStyle)
            drawText(text, topLeft = Offset(point.x - text.size.width / 2f, size.height - text.size.height))
        }
    }
}

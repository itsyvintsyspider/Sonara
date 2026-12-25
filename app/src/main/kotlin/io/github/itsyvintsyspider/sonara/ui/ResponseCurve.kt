package io.github.itsyvintsyspider.sonara.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.itsyvintsyspider.sonara.core.AudioProfile
import io.github.itsyvintsyspider.sonara.core.EqCurve
import io.github.itsyvintsyspider.sonara.core.EqFilter
import io.github.itsyvintsyspider.sonara.core.Side
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

private const val MAX_DB = 18f
private const val MIN_HZ = 20f
private const val DECADES = 1000f
private const val POINTS = 160

private fun xOf(hz: Float, width: Float) = ln(hz / MIN_HZ) / ln(DECADES) * width
private fun hzAt(x: Float, width: Float) = MIN_HZ * DECADES.pow((x / width).coerceIn(0f, 1f))
private fun yOf(db: Float, height: Float) = (1 - db / MAX_DB) * height / 2
private fun dbAt(y: Float, height: Float) = (1 - 2 * y / height) * MAX_DB

private fun EqFilter.point(size: Size) =
    Offset(xOf(frequencyHz.toFloat(), size.width), yOf(if (type.hasGain) gainDb else 0f, size.height))

/** Combined EQ response with a draggable point per filter. The sliders below do the same without dragging. */
@Composable
fun ResponseCurve(profile: AudioProfile, selected: Int, onSelect: (Int) -> Unit, onMove: (Int, EqFilter) -> Unit) {
    val filters by rememberUpdatedState(profile.filters)
    val select by rememberUpdatedState(onSelect)
    val move by rememberUpdatedState(onMove)
    val curves = remember(profile.graphicDb, profile.filters, profile.imports) {
        val curve = EqCurve(profile)
        val sides = if (profile.filters.any { it.side != Side.BOTH } || profile.imports.any { it.left != it.right }) listOf(Side.LEFT, Side.RIGHT) else listOf(Side.LEFT)
        sides.map { side -> List(POINTS + 1) { curve.db(hzAt(it.toFloat(), POINTS.toFloat()).toDouble(), side).toFloat() } }
    }
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant)

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(220.dp)
            .semantics { contentDescription = "Equaliser curve with ${profile.filters.size} filters" }
            .pointerInput(Unit) {
                val area = Size(size.width.toFloat(), size.height.toFloat())
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val index = filters.indices.minByOrNull { (filters[it].point(area) - down.position).getDistance() }
                        ?: return@awaitEachGesture
                    // Touches away from a point are left alone so the page can still scroll.
                    if ((filters[index].point(area) - down.position).getDistance() > 32.dp.toPx()) return@awaitEachGesture
                    down.consume()
                    select(index)
                    val grab = filters[index].point(area) - down.position
                    drag(down.id) { change ->
                        change.consume()
                        val at = change.position + grab
                        filters.getOrNull(index)?.let { filter ->
                            val gain = (dbAt(at.y, area.height) * 10).roundToInt() / 10f
                            move(
                                index,
                                filter.copy(
                                    frequencyHz = hzAt(at.x, area.width).roundToInt(),
                                    gainDb = if (filter.type.hasGain) gain else filter.gainDb,
                                ).sanitized(),
                            )
                        }
                    }
                }
            },
    ) {
        listOf(100f to "100", 1000f to "1k", 10000f to "10k").forEach { (hz, label) ->
            val x = xOf(hz, size.width)
            drawLine(colors.outlineVariant, Offset(x, 0f), Offset(x, size.height))
            drawText(measurer, label, Offset(x + 4.dp.toPx(), size.height - 16.dp.toPx()), labelStyle)
        }
        listOf(12f, 0f, -12f).forEach { db ->
            val y = yOf(db, size.height)
            drawLine(colors.outlineVariant, Offset(0f, y), Offset(size.width, y))
            drawText(measurer, "${db.toInt()} dB", Offset(2.dp.toPx(), y), labelStyle)
        }
        curves.forEachIndexed { index, points ->
            val path = Path()
            points.forEachIndexed { i, db ->
                val x = size.width * i / POINTS
                val y = yOf(db.coerceIn(-MAX_DB, MAX_DB), size.height)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, if (index == 0) colors.primary else colors.tertiary, style = Stroke(3.dp.toPx()))
        }
        profile.filters.forEachIndexed { index, filter ->
            val color = if (filter.enabled) colors.primary else colors.outline
            drawCircle(color, if (index == selected) 10.dp.toPx() else 7.dp.toPx(), filter.point(size))
            if (index == selected) drawCircle(colors.surface, 5.dp.toPx(), filter.point(size))
        }
    }
}

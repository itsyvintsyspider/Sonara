package io.github.itsyvintsyspider.sonara.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import io.github.itsyvintsyspider.sonara.core.Look
import kotlin.math.hypot

private const val REVEAL_MS = 550

/**
 * Shows [content] in [look]. When the look changes, the new one spreads out in a circle from the last touch.
 * A picture of the old page covers the change, so fonts and shapes switch along with the colours.
 */
@Composable
fun LookTransition(look: Look, content: @Composable (Look) -> Unit) {
    var shown by remember { mutableStateOf(look) }
    var old by remember { mutableStateOf<ImageBitmap?>(null) }
    var touch by remember { mutableStateOf(Offset.Zero) }
    val reveal = remember { Animatable(0f) }
    val page = rememberGraphicsLayer()

    LaunchedEffect(look) {
        if (look != shown) {
            old = if (page.size.width > 0 && page.size.height > 0) page.toImageBitmap() else null
            reveal.snapTo(0f)
            shown = look
            // Finishes at once when animations are turned off on the phone.
            reveal.animateTo(1f, tween(REVEAL_MS, easing = FastOutSlowInEasing))
        }
        old = null
    }
    Box(
        Modifier
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    // Only watches; the touch still reaches whatever is under it.
                    while (true) awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull()?.let { touch = it.position }
                }
            }
            .drawWithContent {
                page.record { this@drawWithContent.drawContent() }
                drawLayer(page)
                old?.let { picture ->
                    val farthest = hypot(maxOf(touch.x, size.width - touch.x), maxOf(touch.y, size.height - touch.y))
                    val circle = Path().apply { addOval(Rect(touch, farthest * reveal.value)) }
                    clipPath(circle, ClipOp.Difference) { drawImage(picture) }
                }
            },
    ) { content(shown) }
}

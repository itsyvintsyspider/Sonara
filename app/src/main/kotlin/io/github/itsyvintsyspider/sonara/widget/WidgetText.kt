package io.github.itsyvintsyspider.sonara.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import io.github.itsyvintsyspider.sonara.R
import io.github.itsyvintsyspider.sonara.core.Look
import io.github.itsyvintsyspider.sonara.core.LookStyle
import io.github.itsyvintsyspider.sonara.core.TextStyleChoice
import kotlin.math.ceil

/** Draws the widgets' text in the fonts of [look]. Android does not let a widget load fonts from its app. */
class WidgetText(private val context: Context, private val look: Look) {
    private val nothing = look.style == LookStyle.NOTHING
    private val small = paint(weight = 500, width = 100)
    private val heavy = if (nothing) small else paint(weight = 900, width = 125)

    fun label(text: String) = draw(text, small, if (nothing) 11f else 14f, MAX_LABEL_DP, lines = 1)

    fun choice(text: String, widthDp: Float) =
        draw(text, small, if (nothing) 10f else 12f, widthDp, lines = 2, Layout.Alignment.ALIGN_CENTER)

    /** The name of the sound, made smaller until it fits without breaking a word. */
    fun title(text: String, widthDp: Float, heightDp: Float): Bitmap {
        val shown = shown(text)
        val largest = if (nothing) 15 else 24
        val size = (largest downTo SMALLEST_TITLE).firstOrNull { size ->
            heavy.textSize = sp(size.toFloat())
            shown.split(' ').all { heavy.measureText(it) <= dp(widthDp) } &&
                layout(shown, heavy, dp(widthDp), Int.MAX_VALUE).run { lineCount <= 2 && height <= dp(heightDp) }
        } ?: SMALLEST_TITLE
        return draw(text, heavy, size.toFloat(), widthDp, lines = 2)
    }

    /** White, to be coloured by the widget. */
    private fun draw(
        text: String, paint: TextPaint, size: Float, widthDp: Float, lines: Int,
        alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
    ): Bitmap {
        paint.textSize = sp(size)
        val room = layout(shown(text), paint, dp(widthDp), lines)
        // Drawn again in the space it needs, so that the picture has no empty edge.
        val width = (0 until room.lineCount).maxOf { ceil(room.getLineWidth(it)).toInt() }.coerceIn(1, room.width)
        val layout = layout(shown(text), paint, width + 1, lines, alignment)
        return Bitmap.createBitmap(context.resources.displayMetrics, layout.width, layout.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            .also { layout.draw(Canvas(it)) }
    }

    private fun layout(
        text: String, paint: TextPaint, width: Int, lines: Int, alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
    ) = StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(1))
        .setAlignment(alignment).setIncludePad(false).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).build()

    /** The Nothing-inspired look writes these in capitals, like the titles of the app's cards. */
    private fun shown(text: String) = if (nothing) text.uppercase(context.resources.configuration.locales[0]) else text

    private fun paint(weight: Int, width: Int) = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        when {
            nothing -> {
                typeface = context.resources.getFont(R.font.geist_mono)
                fontVariationSettings = "'wght' $weight"
                letterSpacing = 0.04f
            }
            look.text == TextStyleChoice.PHONE -> typeface = Typeface.create(Typeface.SANS_SERIF, weight, false)
            else -> {
                typeface = context.resources.getFont(R.font.google_sans_flex)
                val round = if (look.text == TextStyleChoice.ROUNDED) 100 else 0
                fontVariationSettings = "'wght' $weight, 'wdth' $width, 'ROND' $round"
            }
        }
    }

    private fun dp(value: Float) = (value * context.resources.displayMetrics.density).toInt()

    private fun sp(value: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, context.resources.displayMetrics)

    private companion object {
        const val MAX_LABEL_DP = 120f
        const val SMALLEST_TITLE = 11
    }
}

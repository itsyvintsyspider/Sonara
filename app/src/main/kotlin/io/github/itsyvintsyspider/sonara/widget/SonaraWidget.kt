package io.github.itsyvintsyspider.sonara.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.itsyvintsyspider.sonara.R
import io.github.itsyvintsyspider.sonara.core.LookStyle
import io.github.itsyvintsyspider.sonara.core.ThemeMode
import io.github.itsyvintsyspider.sonara.core.WidgetState
import io.github.itsyvintsyspider.sonara.core.widgetState
import io.github.itsyvintsyspider.sonara.sonara
import io.github.itsyvintsyspider.sonara.ui.BYPASS_AMBER
import io.github.itsyvintsyspider.sonara.ui.MainActivity
import io.github.itsyvintsyspider.sonara.ui.OFF_RED
import io.github.itsyvintsyspider.sonara.ui.ON_GREEN
import io.github.itsyvintsyspider.sonara.ui.colorsFor

/** Both widgets adapt to the space they get, and differ only in the size they start with. */
abstract class SonaraWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refreshWidgets(context)

    /** The widget was resized. */
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = refreshWidgets(context)

    override fun onDeleted(context: Context, ids: IntArray) =
        context.sonara.settings.update { it.copy(widgetPresets = it.widgetPresets - ids.toSet()) }
}

class SmallWidget : SonaraWidget()

class WideWidget : SonaraWidget()

/** Redraws every Sonara widget on the home screen, if there are any. */
fun refreshWidgets(context: Context) {
    val manager = AppWidgetManager.getInstance(context) ?: return
    val settings = context.sonara.settings.flow.value
    val output = context.sonara.output.current.value
    listOf(SmallWidget::class, WideWidget::class).flatMap { manager.getAppWidgetIds(ComponentName(context, it.java)).toList() }
        .groupBy { widgetState(settings, output, it) to manager.sizesOf(it) }
        .forEach { (shown, ids) -> manager.updateAppWidget(ids.toIntArray(), Drawing(context, shown.first).all(shown.second)) }
}

/** The sizes a widget has on this home screen, for example upright and sideways, in dp. */
private fun AppWidgetManager.sizesOf(id: Int): List<SizeF> =
    getAppWidgetOptions(id).getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
        ?.distinct()?.takeIf { it.isNotEmpty() } ?: listOf(SizeF(110f, 110f), SizeF(250f, 110f), SizeF(250f, 170f), SizeF(320f, 170f))

private class Drawing(private val context: Context, private val state: WidgetState) {
    private val nothing = state.look.style == LookStyle.NOTHING

    /** Always gray in the Nothing-inspired look, to match other widgets, so pure black only applies inside the app. */
    private val look = if (nothing) state.look.copy(pureBlack = false) else state.look
    private val light = colorsFor(context, look, dark = look.theme == ThemeMode.DARK)
    private val dark = colorsFor(context, look, dark = look.theme != ThemeMode.LIGHT)
    private val text = WidgetText(context, look)

    /** The home screen picks the one for the size it shows. */
    fun all(sizes: List<SizeF>) = RemoteViews(sizes.associateWith(::draw))

    private fun draw(size: SizeF): RemoteViews {
        val wide = size.width >= 250
        val choices = wide && size.height >= 170 && state.ready
        val bypass = choices && size.width >= 320 && state.on
        return RemoteViews(context.packageName, R.layout.widget).apply {
            background(android.R.id.background) { if (nothing) surfaceContainerLow else surfaceContainer }
            setOnClickPendingIntent(android.R.id.background, openApp())

            val dot = when {
                !state.ready -> null
                !state.on -> OFF_RED
                state.bypassed -> BYPASS_AMBER
                else -> ON_GREEN
            }
            show(R.id.widget_dot, dot != null)
            if (dot != null) background(R.id.widget_dot) { dot }
            val status = text.label(state.status)
            picture(R.id.widget_status, status, state.status) { onSurfaceVariant }
            val bypassLabel = if (state.bypassed) "Resume" else "Bypass"
            val bypassText = text.label(bypassLabel)
            val inside = size.width - 2 * PADDING
            val buttons = when {
                !wide || !state.ready -> 0f
                bypass -> GAP + BUTTON + SPACE + bypassText.widthDp + 2 * BYPASS_PADDING
                choices -> GAP + BUTTON
                else -> GAP + BUTTON + SPACE + BUTTON
            }
            val below = if (choices || (state.ready && !wide)) GAP + BUTTON else 0f
            val title = text.title(state.sound, inside - buttons, size.height - 2 * PADDING - below - status.heightDp - TITLE_MARGIN)
            picture(R.id.widget_sound, title, state.sound) { primary }

            show(R.id.widget_top_buttons, state.ready && wide)
            show(R.id.widget_bottom_buttons, state.ready && !wide)
            power(R.id.widget_power_top)
            power(R.id.widget_power_bottom)
            next(R.id.widget_next_top)
            // With presets to tap, there is no need for it, and the name gets the room.
            show(R.id.widget_next_top, !choices)
            next(R.id.widget_next_bottom)
            show(R.id.widget_bypass, bypass)
            background(R.id.widget_bypass) { surfaceContainerHighest }
            picture(R.id.widget_bypass, bypassText, bypassLabel) { onSurface }
            setOnClickPendingIntent(R.id.widget_bypass, WidgetActions.intent(context, WidgetActions.BYPASS))

            show(R.id.widget_choices, choices)
            CHOICES.forEachIndexed { index, id ->
                val name = state.choices.getOrNull(index)
                show(id, name != null)
                if (name == null) return@forEachIndexed
                val current = name == state.sound
                setInt(id, "setBackgroundResource", if (nothing) R.drawable.widget_chip_square else R.drawable.widget_chip)
                background(id) { if (current) primary else surfaceContainerHighest }
                val width = (inside - (state.choices.size - 1) * SPACE) / state.choices.size - 2 * SPACE
                picture(id, text.choice(name, width), if (current) "$name, current preset" else "Use preset $name") {
                    if (current) onPrimary else onSurface
                }
                setOnClickPendingIntent(id, WidgetActions.intent(context, WidgetActions.CHOOSE, name))
            }
        }
    }

    private fun RemoteViews.power(id: Int) {
        background(id) { if (state.on) primary else surfaceContainerHighest }
        icon(id) { if (state.on) onPrimary else onSurface }
        setContentDescription(id, if (state.on) "Turn effects off" else "Turn effects on")
        setOnClickPendingIntent(id, WidgetActions.intent(context, WidgetActions.POWER))
    }

    private fun RemoteViews.next(id: Int) {
        background(id) { surfaceContainerHighest }
        icon(id) { onSurface }
        setOnClickPendingIntent(id, WidgetActions.intent(context, WidgetActions.NEXT))
    }

    private fun openApp() =
        PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    private fun RemoteViews.show(id: Int, visible: Boolean) = setViewVisibility(id, if (visible) View.VISIBLE else View.GONE)

    private fun RemoteViews.picture(id: Int, picture: Bitmap, description: String, color: ColorScheme.() -> Color) {
        setImageViewBitmap(id, picture)
        setContentDescription(id, description)
        icon(id, color)
    }

    private val Bitmap.widthDp get() = width / context.resources.displayMetrics.density
    private val Bitmap.heightDp get() = height / context.resources.displayMetrics.density

    /** Colours are given for day and night, so the widget follows the phone without being redrawn. */
    private fun RemoteViews.icon(id: Int, color: ColorScheme.() -> Color) =
        setColorInt(id, "setColorFilter", light.color().toArgb(), dark.color().toArgb())

    private fun RemoteViews.background(id: Int, color: ColorScheme.() -> Color) = setColorStateList(
        id, "setBackgroundTintList", ColorStateList.valueOf(light.color().toArgb()), ColorStateList.valueOf(dark.color().toArgb()),
    )

    private companion object {
        /** Distances in widget_content.xml, in dp. */
        const val PADDING = 18f
        const val GAP = 12f
        const val SPACE = 8f
        const val BUTTON = 48f
        const val BYPASS_PADDING = 16f
        const val TITLE_MARGIN = 4f

        val CHOICES = listOf(R.id.widget_choice_1, R.id.widget_choice_2, R.id.widget_choice_3)
    }
}

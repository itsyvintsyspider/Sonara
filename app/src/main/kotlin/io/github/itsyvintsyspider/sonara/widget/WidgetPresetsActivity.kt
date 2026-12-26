package io.github.itsyvintsyspider.sonara.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.itsyvintsyspider.sonara.core.Settings
import io.github.itsyvintsyspider.sonara.core.WidgetState
import io.github.itsyvintsyspider.sonara.core.widgetChoices
import io.github.itsyvintsyspider.sonara.sonara
import io.github.itsyvintsyspider.sonara.ui.ScreenScaffold
import io.github.itsyvintsyspider.sonara.ui.SectionCard
import io.github.itsyvintsyspider.sonara.ui.SonaraIcons
import io.github.itsyvintsyspider.sonara.ui.SonaraTheme
import io.github.itsyvintsyspider.sonara.ui.SwitchRow

/** Wide widgets on the home screen, which are the ones that show presets. */
fun wideWidgets(context: Context): List<Int> = AppWidgetManager.getInstance(context)
    ?.getAppWidgetIds(ComponentName(context, WideWidget::class.java))?.toList().orEmpty()

/** Picks the presets of one widget. Opened from Settings, or by the home screen when the widget is held. */
class WidgetPresetsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id !in wideWidgets(this)) return finish()
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        setContent {
            val settings by sonara.settings.flow.collectAsStateWithLifecycle()
            SonaraTheme(settings.look) {
                WidgetPresetsScreen(settings, id, ::finish) { chosen ->
                    sonara.settings.update {
                        it.copy(widgetPresets = if (chosen.isEmpty()) it.widgetPresets - id else it.widgetPresets + (id to chosen))
                    }
                }
            }
        }
    }

    companion object {
        fun intent(context: Context, id: Int): Intent =
            Intent(context, WidgetPresetsActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
    }
}

@Composable
private fun WidgetPresetsScreen(settings: Settings, id: Int, onBack: () -> Unit, onChange: (List<String>) -> Unit) {
    val chosen = settings.widgetPresets[id].orEmpty()
    ScreenScaffold("Widget presets", onBack) {
        Text("Shown when the widget is tall enough, in the order you turn them on.")
        SectionCard("Automatic", SonaraIcons.View) {
            SwitchRow("Choose for me", "Starred presets first, then the rest", chosen.isEmpty()) { on ->
                onChange(if (on) emptyList() else settings.widgetChoices(null))
            }
        }
        SectionCard("Presets", SonaraIcons.Presets) {
            Text(if (chosen.size < WidgetState.CHOICES) "Pick up to three." else "Three are on. Turn one off to pick another.")
            settings.orderedPresets.forEach { preset ->
                val on = preset.name in chosen
                SwitchRow(preset.name, null, on, enabled = on || chosen.size < WidgetState.CHOICES) {
                    onChange(if (on) chosen - preset.name else chosen + preset.name)
                }
            }
        }
    }
}

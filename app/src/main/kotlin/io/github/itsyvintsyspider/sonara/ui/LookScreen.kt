package io.github.itsyvintsyspider.sonara.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.itsyvintsyspider.sonara.R
import io.github.itsyvintsyspider.sonara.core.Accent
import io.github.itsyvintsyspider.sonara.core.Look
import io.github.itsyvintsyspider.sonara.core.LookStyle
import io.github.itsyvintsyspider.sonara.core.TextStyleChoice
import io.github.itsyvintsyspider.sonara.core.ThemeMode
import io.github.itsyvintsyspider.sonara.core.toneColor

private val LICENSES = listOf(
    "Google Sans Flex" to R.raw.google_sans_flex_license,
    "Inter Tight" to R.raw.inter_tight_license,
    "Instrument Serif" to R.raw.instrument_serif_license,
    "Geist Mono" to R.raw.geist_mono_license,
    "EasyEffects-Presets by JackHack96 (the basis of Speaker Auto Gain, Perfect EQ and Boosted)" to R.raw.easyeffects_presets_license,
    "AutoEq by Jaakko Pasanen (headphone corrections)" to R.raw.autoeq_license,
)

@Composable
fun LookScreen(look: Look, onChange: (Look) -> Unit, onBack: () -> Unit) {
    var showLicense by remember { mutableStateOf(false) }
    ScreenScaffold("Look and feel", onBack) {
        StyleCard(look, onChange)
        ThemeCard(look, onChange)
        ColourCard(look, onChange)
        SectionCard("Text", SonaraIcons.Text) {
            // The Nothing-inspired style brings its own fonts.
            if (look.style != LookStyle.NOTHING) {
                ChoiceRow(TextStyleChoice.entries, look.text, { it.label }) { onChange(look.copy(text = it)) }
            }
            Text("Bass, clarity, vocals 0123456789", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Fonts: Google Sans Flex, Inter Tight, Instrument Serif and Geist Mono, under the SIL Open Font License.",
                style = MaterialTheme.typography.bodySmall,
            )
            TextButton({ showLicense = true }) { Text("Licences") }
        }
    }
    if (showLicense) {
        val resources = LocalResources.current
        val license = remember(resources) {
            LICENSES.joinToString("\n\n\n") { (name, file) ->
                name + "\n\n" + resources.openRawResource(file).bufferedReader().use { it.readText() }
            }
        }
        AlertDialog(
            onDismissRequest = { showLicense = false },
            title = { Text("Licences") },
            text = {
                Text(license, Modifier.verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodySmall)
            },
            confirmButton = { TextButton({ showLicense = false }) { Text("Close") } },
        )
    }
}

@Composable
fun StyleCard(look: Look, onChange: (Look) -> Unit) =
    SectionCard("Style", SonaraIcons.View) {
        ChoiceRow(LookStyle.entries, look.style, { it.label }) { onChange(look.withStyle(it)) }
        Text(
            if (look.style == LookStyle.NOTHING) "Serif titles, monospace labels and tight corners. Inspired by Nothing's design; Sonara is not affiliated with Nothing."
            else "Google's Material 3 Expressive, with soft shapes.",
        )
    }

@Composable
fun ThemeCard(look: Look, onChange: (Look) -> Unit) =
    SectionCard("Theme", SonaraIcons.Theme) {
        ChoiceRow(ThemeMode.entries, look.theme, { it.label }) { onChange(look.copy(theme = it)) }
        SwitchRow("Pure black", "Black background in the dark theme", look.pureBlack) { onChange(look.copy(pureBlack = it)) }
    }

@Composable
fun ColourCard(look: Look, onChange: (Look) -> Unit) =
    SectionCard("Colour: ${look.accent.label}", SonaraIcons.Palette) {
        AccentPicker(look.accent) { onChange(look.copy(accent = it)) }
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccentPicker(selected: Accent, onSelect: (Accent) -> Unit) {
    val colors = MaterialTheme.colorScheme
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Accent.entries.forEach { accent ->
            val hue = accent.hue
            Box(
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .selectable(accent == selected, role = Role.RadioButton) { onSelect(accent) }
                    .semantics { contentDescription = accent.label }
                    .then(if (accent == selected) Modifier.border(3.dp, colors.onSurface, CircleShape) else Modifier)
                    .padding(7.dp)
                    .background(if (hue == null) colors.surface else Color(toneColor(hue, accent.chroma, 65)), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (hue == null) Icon(SonaraIcons.Wallpaper, contentDescription = null, tint = colors.onSurface)
            }
        }
    }
}

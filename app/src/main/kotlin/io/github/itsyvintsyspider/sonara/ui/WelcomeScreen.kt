package io.github.itsyvintsyspider.sonara.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.itsyvintsyspider.sonara.R
import io.github.itsyvintsyspider.sonara.core.Look

/** First thing a new user sees. */
@Composable
fun WelcomeScreen(onContinue: () -> Unit) {
    ScreenScaffold(title = null, onBack = null, scrolls = false, bottomBar = { ContinueBar(onContinue) }) {
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            Logo()
            HeroTitle("Sonara")
            Text("Better sound for your whole phone", style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        }
    }
}

/** Second step of the first open. The page itself previews the chosen look. */
@Composable
fun ChooseLookScreen(look: Look, onChange: (Look) -> Unit, onBack: () -> Unit, onContinue: () -> Unit) {
    var colourFolded by rememberSaveable { mutableStateOf(true) }
    ScreenScaffold("Choose your look", onBack, bottomBar = { ContinueBar(onContinue) }) {
        StyleCard(look, onChange)
        ThemeCard(look, onChange)
        CollapsibleCard("Colour: ${look.accent.label}", SonaraIcons.Palette, colourFolded, { colourFolded = it }) {
            AccentPicker(look.accent) { onChange(look.copy(accent = it)) }
        }
        Text("You can change this at any time in Settings.", style = MaterialTheme.typography.bodySmall)
    }
}

/** Stays at the bottom of the screen, however long the page above is. */
@Composable
private fun ContinueBar(onContinue: () -> Unit) = Box(
    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).navigationBarsPadding().padding(16.dp),
) {
    Button(onContinue, Modifier.fillMaxWidth()) { Text("Continue") }
}

/** The app icon, drawn from the same artwork. */
@Composable
private fun Logo() = Box(
    Modifier.size(112.dp).clip(RoundedCornerShape(percent = 25)).background(colorResource(R.color.launcher_background)),
    contentAlignment = Alignment.Center,
) {
    // Icon artwork is 108 units wide, of which launchers show the middle 72.
    Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, Modifier.requiredSize(168.dp))
}

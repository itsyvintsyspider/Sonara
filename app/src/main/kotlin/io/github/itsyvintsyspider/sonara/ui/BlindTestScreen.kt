package io.github.itsyvintsyspider.sonara.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.itsyvintsyspider.sonara.SettingsStore
import io.github.itsyvintsyspider.sonara.core.AttachState
import io.github.itsyvintsyspider.sonara.core.AudioProfile
import io.github.itsyvintsyspider.sonara.core.BlindTest
import io.github.itsyvintsyspider.sonara.core.Choice
import io.github.itsyvintsyspider.sonara.core.Preset
import io.github.itsyvintsyspider.sonara.core.Settings
import io.github.itsyvintsyspider.sonara.core.Tuning
import io.github.itsyvintsyspider.sonara.sonara
import kotlin.math.max
import kotlin.math.min

@Composable
fun BlindTestScreen(settings: Settings, output: String?, store: SettingsStore, onBack: () -> Unit) {
    val statuses by LocalContext.current.sonara.engine.statuses.collectAsStateWithLifecycle()
    val active = settings.enabled && !settings.bypassed && statuses.any { it.state == AttachState.ACTIVE }
    // Fixed when the page opens, so the choices stay put while the test changes the sound.
    val sounds = remember {
        listOf(Preset("Current sound", settings.tuning(output).profile), Preset("No effects", AudioProfile())) +
            settings.presets.filter { it.name != "Flat" }
    }
    var first by remember { mutableStateOf(sounds[0]) }
    var second by remember { mutableStateOf(sounds[1]) }
    var test by remember { mutableStateOf<BlindTest?>(null) }

    ScreenScaffold("Blind A/B", onBack) {
        val running = test
        if (running == null) {
            SectionCard("Which do you really prefer?", SonaraIcons.Help) {
                Text(
                    "Play music, then compare two sounds without knowing which is which, ${BlindTest.ROUNDS} times. " +
                        "The louder one is turned down to match, because louder usually seems better. " +
                        "The match is calculated, so a small difference can remain.",
                )
            }
            SectionCard("First: ${first.name}", SonaraIcons.Presets) { ChoiceRow(sounds, first, { it.name }) { first = it } }
            SectionCard("Second: ${second.name}", SonaraIcons.Presets) { ChoiceRow(sounds, second, { it.name }) { second = it } }
            // What each would really sound like on these headphones. "No effects" also leaves out their correction.
            fun heard(preset: Preset) = if (preset === sounds[1]) preset.profile else settings.corrected(output, preset.profile)
            val same = heard(first) == heard(second)
            when {
                !active -> Text("Turn effects on and play music in an app Sonara works on.")
                same -> Text("These two are the same. Pick two different sounds.")
            }
            Button({ test = BlindTest(heard(first), heard(second)) }, enabled = active && !same) { Text("Start") }
        } else {
            BlindRounds(running, first, second, active, settings, output, store) { test = null }
        }
    }
}

@Composable
private fun BlindRounds(
    test: BlindTest,
    first: Preset,
    second: Preset,
    active: Boolean,
    settings: Settings,
    output: String?,
    store: SettingsStore,
    onRestart: () -> Unit,
) {
    var round by remember(test) { mutableIntStateOf(0) }
    var playing by remember(test) { mutableStateOf(Choice.A) }
    var heard by remember(test) { mutableStateOf(setOf(Choice.A)) }

    if (round == BlindTest.ROUNDS) return BlindResult(test, first, second, settings, output, store, onRestart)

    KeepTestOnScreen()
    // Only a trial: the saved sound is untouched and returns when the test ends or the page closes.
    LaunchedEffect(test, round, playing) { store.update { it.copy(trial = test.sound(playing)) } }
    DisposableEffect(test) { onDispose { store.update { it.copy(trial = null) } } }

    SectionCard("Round ${round + 1} of ${BlindTest.ROUNDS}", SonaraIcons.Effects) {
        LinearProgressIndicator({ round / BlindTest.ROUNDS.toFloat() }, Modifier.fillMaxWidth())
        Text("Switch as often as you like. A and B are shuffled every round.")
        ChoiceRow(listOf(Choice.A, Choice.B), playing, { "Play $it" }) {
            playing = it
            heard = heard + it
        }
    }
    SectionCard("Which sounds better?", SonaraIcons.Help) {
        val ready = active && heard.size == 2
        fun choose(choice: Choice) {
            test.choose(choice)
            playing = Choice.A
            heard = setOf(Choice.A)
            round = test.round
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ choose(Choice.A) }, enabled = ready) { Text("A") }
            Button({ choose(Choice.B) }, enabled = ready) { Text("B") }
            OutlinedButton({ choose(Choice.SAME) }, enabled = ready) { Text("No difference") }
        }
        when {
            !active -> Text("Paused: effects are off, or no music is playing in an app Sonara works on.")
            !ready -> Text("Listen to B as well before choosing.")
        }
    }
    OutlinedButton(onRestart) { Text("Stop") }
}

@Composable
private fun BlindResult(
    test: BlindTest,
    first: Preset,
    second: Preset,
    settings: Settings,
    output: String?,
    store: SettingsStore,
    onRestart: () -> Unit,
) {
    var revealed by remember { mutableStateOf(false) }
    val guard = rememberEditGuard(settings.tuning(output))
    val most = max(test.firstCount, test.secondCount)
    val least = min(test.firstCount, test.secondCount)
    val clear = test.chance() < BlindTest.UNLIKELY
    SectionCard("Your picks", SonaraIcons.Curve) {
        if (revealed) {
            Text("${first.name}: ${test.firstCount}\n${second.name}: ${test.secondCount}\nNo difference: ${test.sameCount}")
        } else {
            Text("One sound: $most\nThe other: $least\nNo difference: ${test.sameCount}")
        }
        Text(
            if (clear) "That is a clear preference: guessing would rarely be this one-sided."
            else "That is not a clear preference: guessing could easily give this result.",
        )
        if (!revealed) {
            Button({ revealed = true }) { Text("Reveal") }
            return@SectionCard
        }
        val winner = if (test.firstCount > test.secondCount) first else second
        if (clear && winner in settings.presets) {
            Button({ guard { store.tune("blind test") { Tuning(winner) } } }) { Text("Use ${winner.name}") }
        }
        Text("Your sound is back to what it was before the test.", style = MaterialTheme.typography.bodySmall)
    }
    OutlinedButton(onRestart) { Text("New test") }
}

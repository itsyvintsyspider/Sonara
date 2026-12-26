package io.github.itsyvintsyspider.sonara.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.itsyvintsyspider.sonara.SettingsStore
import io.github.itsyvintsyspider.sonara.core.AudioProfile
import io.github.itsyvintsyspider.sonara.core.HearingTest
import io.github.itsyvintsyspider.sonara.core.Preset
import io.github.itsyvintsyspider.sonara.core.Settings
import io.github.itsyvintsyspider.sonara.core.Side
import io.github.itsyvintsyspider.sonara.core.Tuning
import io.github.itsyvintsyspider.sonara.core.beeps
import io.github.itsyvintsyspider.sonara.core.hearingProfile
import io.github.itsyvintsyspider.sonara.engine.OutputMonitor
import io.github.itsyvintsyspider.sonara.engine.TonePlayer
import kotlin.random.Random
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private enum class Stage { INTRO, SAMPLE, RUNNING, RESULT }

/** Longer than the beeps, to allow for Bluetooth delay and reaction time. */
private const val ANSWER_MS = 2200L

@Composable
fun HearingScreen(settings: Settings, output: String?, store: SettingsStore, onBack: () -> Unit) {
    val context = LocalContext.current
    var stage by remember { mutableStateOf(Stage.INTRO) }
    var message by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var side by remember { mutableStateOf(Side.LEFT) }
    var result by remember { mutableStateOf<AudioProfile?>(null) }
    val presses = remember { Channel<Unit>(Channel.CONFLATED) }

    fun stop(reason: String) {
        if (stage == Stage.RUNNING || stage == Stage.SAMPLE) {
            message = reason
            stage = Stage.INTRO
        }
    }
    val player = remember { TonePlayer(context) { stop("Stopped because something else needed the sound.") } }
    val playing = stage == Stage.RUNNING || stage == Stage.SAMPLE

    LifecycleResumeEffect(Unit) { onPauseOrDispose { stop("Stopped because you left the test.") } }
    LaunchedEffect(output) { stop("Stopped because the sound output changed.") }
    if (playing) {
        KeepTestOnScreen()
        // Sonara's own effects would change the tones.
        DisposableEffect(Unit) {
            store.update { it.copy(paused = true) }
            onDispose {
                player.end()
                store.update { it.copy(paused = false) }
            }
        }
    }
    LaunchedEffect(stage) {
        if (!playing) return@LaunchedEffect
        if (!player.begin()) return@LaunchedEffect stop("Something else is using the sound right now. Try again in a moment.")
        delay(1000)
        if (stage == Stage.SAMPLE) {
            withTimeoutOrNull(ANSWER_MS) { player.play(beeps(1000, HearingTest.START_DB, Side.LEFT)) }
            withTimeoutOrNull(ANSWER_MS) { player.play(beeps(1000, HearingTest.START_DB, Side.RIGHT)) }
            stage = Stage.INTRO
            return@LaunchedEffect
        }
        val volume = player.volume
        val test = HearingTest()
        while (!test.isDone) {
            side = test.side
            progress = test.progress
            delay(Random.nextLong(600, 1800))
            if (player.volume != volume) return@LaunchedEffect stop("Stopped because the volume changed. It has to stay the same throughout.")
            presses.tryReceive()
            val heard = coroutineScope {
                val tone = launch { player.play(beeps(test.frequencyHz, test.levelDb, test.side)) }
                val answer = withTimeoutOrNull(ANSWER_MS) { presses.receive() }
                tone.cancel()
                answer != null
            }
            test.answer(heard)
        }
        result = hearingProfile(test.thresholds)
        stage = Stage.RESULT
    }

    ScreenScaffold("Hearing test", onBack) {
        when (stage) {
            Stage.INTRO, Stage.SAMPLE -> {
                val speaker = output == OutputMonitor.PHONE_SPEAKER
                SectionCard("Before you start", SonaraIcons.Help) {
                    Text("Beeps get quieter and louder at different pitches, one ear at a time. Tap whenever you hear one. It takes about 5 minutes.")
                    Text("1. Put on your earbuds or headphones, left and right the correct way round.")
                    Text("2. Go somewhere quiet. Turn off fans and anything else that hums.")
                    Text("3. Set the volume to about half, then leave it alone until the end.")
                    Text(
                        "This is not a medical test. It only adjusts sound to taste, for the headphones you use now. " +
                            "If you are worried about your hearing, see a professional.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (speaker) Text("Connect earbuds or headphones first. The phone speaker cannot test each ear.")
                if (output in settings.headphones) {
                    Text("The test covers your headphones too. Remove their correction before you use the preset it makes, or they are corrected twice.")
                }
                message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        {
                            if (player.volume == 0) {
                                message = "The volume is off. Set it to about half first."
                            } else {
                                message = null
                                progress = 0f
                                stage = Stage.RUNNING
                            }
                        },
                        enabled = !speaker && !playing,
                    ) { Text("Start") }
                    OutlinedButton({
                        message = "The first beeps are in your left ear, the next in your right. Volume is at ${player.volumePercent}%."
                        stage = Stage.SAMPLE
                    }, enabled = !speaker && !playing) { Text("Try the sound") }
                }
            }
            Stage.RUNNING -> SectionCard(if (side == Side.LEFT) "Left ear" else "Right ear", SonaraIcons.Effects) {
                Text("Tap when you hear beeps, even very faint ones. Long silences are normal.")
                LinearProgressIndicator({ progress }, Modifier.fillMaxWidth())
                Button({ presses.trySend(Unit) }, Modifier.fillMaxWidth().height(200.dp)) {
                    Text("I hear it", style = MaterialTheme.typography.headlineMedium)
                }
                OutlinedButton({ stop("Test stopped. Nothing was changed.") }) { Text("Stop") }
            }
            Stage.RESULT -> HearingResult(result, settings, output, store, onBack) { stage = Stage.INTRO }
        }
    }
}

@Composable
private fun HearingResult(
    profile: AudioProfile?,
    settings: Settings,
    output: String?,
    store: SettingsStore,
    onDone: () -> Unit,
    onRetry: () -> Unit,
) {
    if (profile == null) {
        SectionCard("Not enough to go on", SonaraIcons.Help) {
            Text("Too many tones were missed. Turn the volume up a little, check that both sides fit well, and try again.")
            Button(onRetry) { Text("Try again") }
        }
        return
    }
    val name = "Hearing: ${output ?: "headphones"}".take(40).trim()
    val guard = rememberEditGuard(settings.tuning(output))
    SectionCard("Your result", SonaraIcons.Curve) {
        if (profile.filters.isEmpty()) {
            Text("Both ears heard every pitch about as expected, so no correction is needed.")
            Button(onDone) { Text("Done") }
            return@SectionCard
        }
        Text("Gentle changes for each ear, at most 6 dB:")
        listOf(Side.LEFT, Side.RIGHT).forEach { ear ->
            val changes = profile.filters.filter { it.side == ear }
            Text(if (ear == Side.LEFT) "Left ear" else "Right ear", style = MaterialTheme.typography.labelLarge)
            Text(
                changes.map { "${it.frequencyHz} Hz: ${if (it.gainDb > 0) "+" else ""}${formatted(it.gainDb, 1)} dB" }
                    .joinToString("\n").ifEmpty { "No change" },
            )
        }
        Text(
            "Saved as \"$name\", replacing an earlier result with that name. Use it only with these headphones. This is not a medical result.",
            style = MaterialTheme.typography.bodySmall,
        )
        val preset = Preset(name, profile)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({
                guard {
                    store.update { it.savePreset(preset) }
                    store.tune("hearing test") { Tuning(preset) }
                    onDone()
                }
            }) { Text("Save and use") }
            OutlinedButton({
                store.update { it.savePreset(preset) }
                onDone()
            }) { Text("Only save") }
        }
        OutlinedButton(onRetry) { Text("Discard and test again") }
    }
}

/** Turning the phone or a dark screen would otherwise end the test. */
@Composable
fun KeepTestOnScreen() {
    val view = LocalView.current
    val activity: Activity? = LocalActivity.current
    DisposableEffect(view, activity) {
        val before = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        view.keepScreenOn = true
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
        onDispose {
            view.keepScreenOn = false
            activity?.requestedOrientation = before
        }
    }
}

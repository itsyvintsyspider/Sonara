package io.github.itsyvintsyspider.sonara.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.itsyvintsyspider.sonara.engine.SonaraService
import io.github.itsyvintsyspider.sonara.setup.permissionStatus
import io.github.itsyvintsyspider.sonara.sonara

enum class Screen { HOME, WELCOME, CHOOSE_LOOK, SETUP, CHOOSE_VIEW, APPS, PRESETS, HEADPHONES, SETTINGS, LOOK, DIAGNOSTICS, HEARING, BLIND }

private val FIRST_STEPS = listOf(Screen.WELCOME, Screen.CHOOSE_LOOK, Screen.SETUP)

class MainActivity : ComponentActivity() {
    /** A page asked for by a notification or shortcut, until it has been opened. */
    private var asked by mutableStateOf<Screen?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) asked = PAGES[intent.action]
        setContent {
            val settings by sonara.settings.flow.collectAsStateWithLifecycle()
            LookTransition(settings.look) { look -> SonaraTheme(look) { SonaraRoot(asked) { asked = null } } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        PAGES[intent.action]?.let { asked = it }
    }

    companion object {
        private const val ACTION_HEADPHONES = "io.github.itsyvintsyspider.sonara.HEADPHONES"
        private const val ACTION_BLIND = "io.github.itsyvintsyspider.sonara.BLIND"
        private val PAGES = mapOf(ACTION_HEADPHONES to Screen.HEADPHONES, ACTION_BLIND to Screen.BLIND)

        fun headphones(context: Context): Intent = page(context, ACTION_HEADPHONES)

        fun blindTest(context: Context): Intent = page(context, ACTION_BLIND)

        private fun page(context: Context, action: String): Intent = Intent(context, MainActivity::class.java).setAction(action)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SonaraRoot(asked: Screen?, onAskedOpened: () -> Unit) {
    val context = LocalContext.current
    val store = context.sonara.settings
    val settings by store.flow.collectAsStateWithLifecycle()
    val output by context.sonara.output.current.collectAsStateWithLifecycle()
    val connected by context.sonara.output.connected.collectAsStateWithLifecycle()
    var permissions by remember { mutableStateOf(context.permissionStatus()) }
    // Screens above Home, oldest first, so Back returns the way you came.
    var stack by rememberSaveable { mutableStateOf(emptyList<Screen>()) }
    // Position in FIRST_STEPS, until setup is finished.
    var step by rememberSaveable { mutableIntStateOf(0) }
    val saved = rememberSaveableStateHolder()
    val refresh = { permissions = context.permissionStatus() }
    val open: (Screen) -> Unit = { stack = stack + it }
    val back: () -> Unit = {
        stack.lastOrNull()?.let(saved::removeState)
        stack = stack.dropLast(1)
    }

    LifecycleResumeEffect(Unit) {
        refresh()
        context.sonara.output.refresh()
        onPauseOrDispose { }
    }
    LaunchedEffect(settings.enabled) {
        if (settings.enabled) SonaraService.start(context)
    }
    LaunchedEffect(asked) {
        if (asked == null) return@LaunchedEffect
        if (stack.lastOrNull() != asked) open(asked)
        onAskedOpened()
    }
    BackHandler(enabled = stack.isNotEmpty(), onBack = back)
    BackHandler(enabled = !settings.setupDone && step > 0) { step-- }

    val current = when {
        !settings.setupDone -> FIRST_STEPS[step]
        settings.uiMode == null -> Screen.CHOOSE_VIEW
        else -> stack.lastOrNull() ?: Screen.HOME
    }
    val slide = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val depth = if (settings.setupDone) FIRST_STEPS.size + stack.size else step
    AnimatedContent(
        current to depth,
        Modifier.background(MaterialTheme.colorScheme.surface),
        transitionSpec = {
            val direction = if (targetState.second >= initialState.second) 1 else -1
            (slideInHorizontally(slide) { direction * it / 4 } + fadeIn(fade)) togetherWith
                (slideOutHorizontally(slide) { -direction * it / 4 } + fadeOut(fade))
        },
        contentKey = { it.first },
        label = "screen",
    ) { (screen, _) ->
        saved.SaveableStateProvider(screen) {
            when (screen) {
                Screen.HOME -> HomeScreen(settings, output, connected, permissions, store, open)
                Screen.WELCOME -> WelcomeScreen { step = 1 }
                Screen.CHOOSE_LOOK -> ChooseLookScreen(
                    settings.look, { look -> store.update { it.copy(look = look) } }, onBack = { step = 0 }, onContinue = { step = 2 },
                )
                Screen.SETUP -> SetupScreen(permissions, refresh) {
                    store.update { it.copy(setupDone = true) }
                    back()
                }
                Screen.CHOOSE_VIEW -> ChooseViewScreen { mode -> store.update { it.copy(uiMode = mode) } }
                Screen.APPS -> AppsScreen(settings, store::update, back)
                Screen.PRESETS -> PresetsScreen(settings, store, back)
                Screen.HEADPHONES -> HeadphonesScreen(settings, connected, store::update, back)
                Screen.SETTINGS -> SettingsScreen(settings, output, store::update, open, back)
                Screen.LOOK -> LookScreen(settings.look, { look -> store.update { it.copy(look = look) } }, back)
                Screen.HEARING -> HearingScreen(settings, output, store, back)
                Screen.BLIND -> BlindTestScreen(settings, output, store, back)
                Screen.DIAGNOSTICS -> DiagnosticsScreen(settings, permissions, store::update, back)
            }
        }
    }
}

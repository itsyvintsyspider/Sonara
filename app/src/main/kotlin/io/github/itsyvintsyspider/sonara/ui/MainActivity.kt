package io.github.itsyvintsyspider.sonara.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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

enum class Screen { HOME, SETUP, CHOOSE_VIEW, APPS, SETTINGS, DIAGNOSTICS }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { SonaraTheme { SonaraRoot() } }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SonaraTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    MaterialExpressiveTheme(
        colorScheme = if (isSystemInDarkTheme()) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context),
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SonaraRoot() {
    val context = LocalContext.current
    val store = context.sonara.settings
    val settings by store.flow.collectAsStateWithLifecycle()
    val output by context.sonara.output.current.collectAsStateWithLifecycle()
    var permissions by remember { mutableStateOf(context.permissionStatus()) }
    // Screens above Home, oldest first, so Back returns the way you came.
    var stack by rememberSaveable { mutableStateOf(emptyList<Screen>()) }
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
    BackHandler(enabled = stack.isNotEmpty(), onBack = back)

    val current = when {
        !settings.setupDone -> Screen.SETUP
        settings.uiMode == null -> Screen.CHOOSE_VIEW
        else -> stack.lastOrNull() ?: Screen.HOME
    }
    val slide = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val depth = stack.size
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
                Screen.HOME -> HomeScreen(settings, output, permissions, store, open)
                Screen.SETUP -> SetupScreen(permissions, refresh) {
                    store.update { it.copy(setupDone = true) }
                    back()
                }
                Screen.CHOOSE_VIEW -> ChooseViewScreen { mode -> store.update { it.copy(uiMode = mode) } }
                Screen.APPS -> AppsScreen(settings, store::update, back)
                Screen.SETTINGS -> SettingsScreen(settings, output, store::update, open, back)
                Screen.DIAGNOSTICS -> DiagnosticsScreen(settings, permissions, store::update, back)
            }
        }
    }
}

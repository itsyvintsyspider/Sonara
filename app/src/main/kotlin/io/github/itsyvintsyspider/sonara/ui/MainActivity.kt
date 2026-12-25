package io.github.itsyvintsyspider.sonara.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.itsyvintsyspider.sonara.engine.SonaraService
import io.github.itsyvintsyspider.sonara.setup.permissionStatus
import io.github.itsyvintsyspider.sonara.sonara

enum class Screen { HOME, SETUP, APPS, DIAGNOSTICS }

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

@Composable
private fun SonaraRoot() {
    val context = LocalContext.current
    val store = context.sonara.settings
    val settings by store.flow.collectAsStateWithLifecycle()
    var permissions by remember { mutableStateOf(context.permissionStatus()) }
    var screen by rememberSaveable { mutableStateOf(if (settings.setupDone) Screen.HOME else Screen.SETUP) }
    val refresh = { permissions = context.permissionStatus() }

    LifecycleResumeEffect(Unit) {
        refresh()
        onPauseOrDispose { }
    }
    LaunchedEffect(settings.enabled) {
        if (settings.enabled) SonaraService.start(context)
    }
    BackHandler(enabled = screen != Screen.HOME && settings.setupDone) { screen = Screen.HOME }

    when (screen) {
        Screen.HOME -> HomeScreen(settings, permissions, store::update) { screen = it }
        Screen.SETUP -> SetupScreen(permissions, refresh) {
            store.update { it.copy(setupDone = true) }
            screen = Screen.HOME
        }
        Screen.APPS -> AppsScreen(settings, store::update) { screen = Screen.HOME }
        Screen.DIAGNOSTICS -> DiagnosticsScreen(settings, permissions) { screen = Screen.HOME }
    }
}

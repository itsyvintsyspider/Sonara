package io.github.itsyvintsyspider.sonara.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.itsyvintsyspider.sonara.setup.PermissionStatus
import io.github.itsyvintsyspider.sonara.setup.ShizukuGrant
import io.github.itsyvintsyspider.sonara.setup.ShizukuState
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

@SuppressLint("BatteryLife")
@Composable
fun SetupScreen(permissions: PermissionStatus, refresh: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    var confirmSkip by remember { mutableStateOf(false) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refresh()
        // After repeated denials Android stops showing the dialog, so fall back to the settings page.
        val blocked = !granted &&
            (context as? Activity)?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == false
        if (blocked) {
            context.open(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            )
        }
    }

    ScreenScaffold("Set up Sonara", onBack = null) {
        SectionCard("Find audio sessions (DUMP): ${status(permissions.dump)}") {
            Text(
                "Lets Sonara find the audio of apps that do not announce it. It needs a one-time grant, " +
                    "using either option below. No root needed.",
            )
        }
        if (!permissions.dump) {
            ShizukuCard(refresh)
            AdbCard()
        }
        SectionCard("Notifications: ${status(permissions.notifications)}") {
            Text("Shows that effects are running and gives you a quick bypass button.")
            if (!permissions.notifications) {
                Button({ askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Allow notifications") }
            }
        }
        SectionCard("Run in the background: ${status(permissions.battery)}") {
            Text("Stops battery optimisation from ending effects while you listen.")
            if (!permissions.battery) {
                Button({
                    context.open(
                        Intent(
                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.fromParts("package", context.packageName, null),
                        ),
                    )
                }) { Text("Allow background use") }
            }
        }
        if (permissions.allGranted) {
            Button(onDone, Modifier.fillMaxWidth()) { Text("Continue") }
        } else {
            OutlinedButton({ confirmSkip = true }, Modifier.fillMaxWidth()) { Text("Proceed anyway") }
        }
    }

    if (confirmSkip) {
        AlertDialog(
            onDismissRequest = { confirmSkip = false },
            title = { Text("Continue with limits?") },
            text = {
                Text(
                    listOfNotNull(
                        "Non-Legacy mode will miss apps that do not announce their audio.".takeIf { !permissions.dump },
                        "You will not see the status notification or its bypass button.".takeIf { !permissions.notifications },
                        "Android may stop effects in the background.".takeIf { !permissions.battery },
                    ).joinToString("\n\n"),
                )
            },
            confirmButton = { TextButton(onDone) { Text("Proceed anyway") } },
            dismissButton = { TextButton({ confirmSkip = false }) { Text("Go back") } },
        )
    }
}

@Composable
private fun ShizukuCard(refresh: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(ShizukuGrant.state(context)) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LifecycleResumeEffect(Unit) {
        val received = Shizuku.OnBinderReceivedListener { state = ShizukuGrant.state(context) }
        val dead = Shizuku.OnBinderDeadListener { state = ShizukuGrant.state(context) }
        Shizuku.addBinderReceivedListenerSticky(received)
        Shizuku.addBinderDeadListener(dead)
        state = ShizukuGrant.state(context)
        onPauseOrDispose {
            Shizuku.removeBinderReceivedListener(received)
            Shizuku.removeBinderDeadListener(dead)
        }
    }

    SectionCard("Option 1: Shizuku, on this phone") {
        when (state) {
            ShizukuState.NOT_INSTALLED -> {
                Text("Shizuku is not installed. Install it, then come back here.")
                Button({ context.open(Intent(Intent.ACTION_VIEW, "https://shizuku.rikka.app/download/".toUri())) }) {
                    Text("Get Shizuku")
                }
                WirelessGuide()
            }
            ShizukuState.NOT_RUNNING -> {
                Text("Shizuku is installed but not running.")
                WirelessGuide()
                Button({
                    context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")?.let(context::open)
                }) { Text("Open Shizuku") }
            }
            ShizukuState.DENIED -> Text("Shizuku access was denied. Open Shizuku, choose Authorized applications and allow Sonara.")
            ShizukuState.NEEDS_PERMISSION, ShizukuState.READY -> {
                Text("Shizuku is running.")
                Button(
                    onClick = {
                        busy = true
                        scope.launch {
                            error = ShizukuGrant.grant(context)
                            state = ShizukuGrant.state(context)
                            busy = false
                            refresh()
                        }
                    },
                    enabled = !busy,
                ) { Text(if (busy) "Granting…" else "Grant with Shizuku") }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun WirelessGuide() = Text(
    "To start Shizuku without a computer:\n" +
        "1. In Settings, About phone, tap Build number seven times\n" +
        "2. Connect to Wi-Fi, then turn on Wireless debugging in Developer options\n" +
        "3. In Shizuku, choose Pairing under Start via Wireless debugging\n" +
        "4. In Wireless debugging, choose Pair device with pairing code and enter the code in Shizuku's notification\n" +
        "5. Return to Shizuku and tap Start",
)

@Composable
private fun AdbCard() {
    val context = LocalContext.current
    val command = "adb shell pm grant ${context.packageName} android.permission.DUMP"
    SectionCard("Option 2: ADB, from a computer") {
        Text(
            "1. In Settings, About phone, tap Build number seven times\n" +
                "2. In Developer options, turn on USB debugging and connect the cable\n" +
                "3. Accept the prompt on the phone, then run:",
        )
        SelectionContainer { Text(command, fontFamily = FontFamily.Monospace) }
        OutlinedButton({ context.copy(command) }) { Text("Copy command") }
        Text(
            "Without a cable: turn on Wireless debugging, choose Pair device with pairing code, then run " +
                "adb pair and adb connect with the addresses it shows before the command above.",
        )
    }
}

private fun status(granted: Boolean) = if (granted) "granted" else "missing"

private fun Context.copy(text: String) =
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("ADB command", text))

private fun Context.open(intent: Intent) {
    runCatching { startActivity(intent) }
}

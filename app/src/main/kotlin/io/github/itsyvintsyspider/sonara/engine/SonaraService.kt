package io.github.itsyvintsyspider.sonara.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.audiofx.AudioEffect
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.itsyvintsyspider.sonara.R
import io.github.itsyvintsyspider.sonara.core.AttachState
import io.github.itsyvintsyspider.sonara.core.DumpsysAudioParser
import io.github.itsyvintsyspider.sonara.core.EffectParams
import io.github.itsyvintsyspider.sonara.core.EffectStatus
import io.github.itsyvintsyspider.sonara.core.Mode
import io.github.itsyvintsyspider.sonara.core.SessionTracker
import io.github.itsyvintsyspider.sonara.core.Settings
import io.github.itsyvintsyspider.sonara.core.StatusSummary
import io.github.itsyvintsyspider.sonara.core.planTargets
import io.github.itsyvintsyspider.sonara.core.quietFilters
import io.github.itsyvintsyspider.sonara.core.statusSummary
import io.github.itsyvintsyspider.sonara.core.toParams
import io.github.itsyvintsyspider.sonara.core.withLayer
import io.github.itsyvintsyspider.sonara.setup.hasDump
import io.github.itsyvintsyspider.sonara.sonara
import io.github.itsyvintsyspider.sonara.ui.MainActivity
import io.github.itsyvintsyspider.sonara.ui.appLabel
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Watches settings and audio sessions, and tells the engine what should be attached. */
class SonaraService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val tracker = MutableStateFlow(SessionTracker())
    private val playbackTick = MutableStateFlow(0)
    private val dumpRequests = Channel<Unit>(Channel.CONFLATED)

    private val sessionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val session = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0)
            val pkg = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME) ?: return
            tracker.update {
                if (intent.action == AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION) {
                    it.opened(session, pkg)
                } else {
                    it.closed(session)
                }
            }
        }
    }

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            sonara.output.refresh()
            sonara.schedule.check()
            playbackTick.update { it + 1 }
            dumpRequests.trySend(Unit)
        }
    }

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Effects status", NotificationManager.IMPORTANCE_LOW),
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            // Silent, because the sound would play into the headphones just connected.
            NotificationChannel(OUTPUT_CHANNEL, "New headphones", NotificationManager.IMPORTANCE_DEFAULT).apply { setSound(null, null) },
        )
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, notification(summary(sonara.settings.flow.value, emptyList())),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
        )
        // Other apps send these broadcasts, so the receiver has to be exported.
        ContextCompat.registerReceiver(
            this, sessionReceiver,
            IntentFilter().apply {
                addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
                addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
            },
            ContextCompat.RECEIVER_EXPORTED,
        )
        getSystemService(AudioManager::class.java).registerAudioPlaybackCallback(playbackCallback, null)

        val settings = sonara.settings.flow
        val quiet = combine(settings, sonara.output.attenuationDb) { s, db ->
            if (s.quietListening) quietFilters(db) else emptyList()
        }.distinctUntilChanged()
        // playbackTick re-applies on playback changes, which recovers effects lost to an audio server restart.
        scope.launch {
            combine(
                settings, tracker, combine(sonara.output.current, quiet, ::Pair), playbackTick, sonara.engine.controlChanges,
            ) { s, t, listening, _, _ -> Triple(s, t, listening) }.collectLatest { (s, t, listening) ->
                val (output, quietLayer) = listening
                val targets = planTargets(s.enabled && !s.bypassed && !s.paused, s.mode, s.selectedApps, t.known)
                val wanted = targets.associateWith {
                    // Kept attached while comparing, because attaching again could briefly interrupt the sound.
                    if (s.comparing) {
                        EffectParams.NEUTRAL
                    } else {
                        (s.trial ?: s.profileFor(output, it.packageName).withLayer(quietLayer)).toParams(s.muffleTest)
                    }
                }
                sonara.engine.apply(wanted)
                // After an update or crash, Android refuses new effects until it has cleared the old process's one.
                for (wait in RETRY_WAITS_MS) {
                    if (sonara.engine.statuses.value.none { it.state == AttachState.FAILED }) break
                    delay(wait)
                    sonara.engine.apply(wanted)
                }
                if (!s.enabled) stopSelf()
            }
        }
        scope.launch {
            // When switched off, the service is about to stop and take the notification with it.
            combine(settings, sonara.engine.statuses, sonara.output.current) { s, statuses, _ ->
                if (s.enabled) summary(s, statuses) else null
            }.filterNotNull().distinctUntilChanged().collect {
                getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(it))
            }
        }
        scope.launch { sonara.output.connected.collectLatest(::offerSetup) }
        scope.launch {
            settings.distinctUntilChangedBy { it.mode to it.selectedApps }.collect { dumpRequests.trySend(Unit) }
        }
        scope.launch {
            for (request in dumpRequests) {
                if (settings.value.mode == Mode.NON_LEGACY && hasDump()) {
                    readSessions()?.let { sessions -> tracker.update { it.dumped(sessions) } }
                }
                delay(DUMP_INTERVAL_MS)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_BYPASS -> sonara.settings.update { it.copy(bypassed = !it.bypassed) }
            ACTION_NEXT_PRESET -> sonara.settings.nextPreset()
            ACTION_TURN_OFF -> sonara.settings.update { it.copy(enabled = false, bypassed = false) }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterReceiver(sessionReceiver)
        getSystemService(AudioManager::class.java).unregisterAudioPlaybackCallback(playbackCallback)
        scope.cancel()
        val engine = sonara.engine
        CoroutineScope(Dispatchers.Default).launch {
            engine.releaseAll()
        }
        super.onDestroy()
    }

    /** Null when the dump could not be read, so a failure never looks like "no sessions". */
    private fun readSessions(): Map<Int, String>? = runCatching {
        val process = ProcessBuilder("/system/bin/dumpsys", "-t", "5", "audio").redirectErrorStream(true).start()
        val text = process.inputStream.bufferedReader().use { it.readText() }
        if (!process.waitFor(1, TimeUnit.SECONDS)) process.destroy()
        if ("players:" !in text) return null
        val selected = sonara.settings.flow.value.selectedApps
        DumpsysAudioParser.parse(text).mapNotNull { player ->
            // Apps can share a uid; prefer the one the user picked.
            val packages = packageManager.getPackagesForUid(player.uid).orEmpty()
            (packages.find { it in selected } ?: packages.firstOrNull())?.let { player.sessionId to it }
        }.toMap()
    }.getOrNull()

    private fun summary(settings: Settings, statuses: List<EffectStatus>) =
        statusSummary(settings, sonara.output.current.value, statuses, ::appLabel)

    private fun action(name: String) = PendingIntent.getService(
        this, 0, Intent(this, SonaraService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE,
    )

    /** Asks once per device whether to set up a sound for it. */
    private suspend fun offerSetup(name: String?) {
        val notifications = getSystemService(NotificationManager::class.java)
        notifications.cancel(OUTPUT_NOTIFICATION_ID)
        val settings = sonara.settings.flow.value
        if (name == null || name in settings.knownOutputs || name in settings.headphones) return
        // Devices can appear for a moment while Android settles on one.
        delay(OFFER_WAIT_MS)
        sonara.settings.update { it.copy(knownOutputs = it.knownOutputs + name) }
        val setUp = PendingIntent.getActivity(this, 0, MainActivity.headphones(this), PendingIntent.FLAG_IMMUTABLE)
        notifications.notify(
            OUTPUT_NOTIFICATION_ID,
            NotificationCompat.Builder(this, OUTPUT_CHANNEL)
                .setSmallIcon(R.drawable.ic_sonara)
                .setContentTitle("Set up $name?")
                .setContentText("Correct their sound, or give them their own preset.")
                .setContentIntent(setUp)
                .addAction(0, "Set up", setUp)
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun notification(summary: StatusSummary): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val bypassed = sonara.settings.flow.value.bypassed
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_sonara)
            .setContentTitle(summary.title)
            .setContentText(summary.text)
            .setStyle(
                summary.lines.takeIf { it.isNotEmpty() }
                    ?.fold(NotificationCompat.InboxStyle()) { style, line -> style.addLine(line) },
            )
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(0, if (bypassed) "Resume" else "Bypass", action(ACTION_TOGGLE_BYPASS))
            // Changing the preset cannot be heard while bypassed.
            .apply { if (!bypassed) addAction(0, "Next preset", action(ACTION_NEXT_PRESET)) }
            .addAction(0, "Turn off", action(ACTION_TURN_OFF))
            .build()
    }

    companion object {
        const val CHANNEL = "status"
        private const val NOTIFICATION_ID = 1
        private const val OUTPUT_CHANNEL = "outputs"
        private const val OUTPUT_NOTIFICATION_ID = 2
        private const val OFFER_WAIT_MS = 2000L
        private const val ACTION_TOGGLE_BYPASS = "io.github.itsyvintsyspider.sonara.TOGGLE_BYPASS"
        private const val ACTION_NEXT_PRESET = "io.github.itsyvintsyspider.sonara.NEXT_PRESET"
        private const val ACTION_TURN_OFF = "io.github.itsyvintsyspider.sonara.TURN_OFF"
        private const val DUMP_INTERVAL_MS = 500L
        private val RETRY_WAITS_MS = listOf(500L, 1000L, 2000L, 4000L, 8000L, 15000L)

        fun start(context: Context) =
            ContextCompat.startForegroundService(context, Intent(context, SonaraService::class.java))
    }
}

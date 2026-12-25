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
import io.github.itsyvintsyspider.sonara.core.DumpsysAudioParser
import io.github.itsyvintsyspider.sonara.core.Mode
import io.github.itsyvintsyspider.sonara.core.SessionTracker
import io.github.itsyvintsyspider.sonara.core.ToneShape
import io.github.itsyvintsyspider.sonara.core.planTargets
import io.github.itsyvintsyspider.sonara.setup.hasDump
import io.github.itsyvintsyspider.sonara.sonara
import io.github.itsyvintsyspider.sonara.ui.MainActivity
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
import kotlinx.coroutines.flow.distinctUntilChangedBy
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
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, notification(sonara.settings.flow.value.bypassed),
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
        // playbackTick re-applies on playback changes, which recovers effects lost to an audio server restart.
        scope.launch {
            combine(settings, tracker, playbackTick, sonara.engine.controlChanges) { s, t, _, _ -> s to t }.collectLatest { (s, t) ->
                sonara.engine.apply(
                    planTargets(s.enabled && !s.bypassed, s.mode, s.selectedApps, t.known),
                    ToneShape.of(s.preampDb, s.muffleTest),
                )
                if (!s.enabled) stopSelf()
            }
        }
        scope.launch {
            settings.distinctUntilChangedBy { it.bypassed }.collect {
                getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(it.bypassed))
            }
        }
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
        if (intent?.action == ACTION_TOGGLE_BYPASS) sonara.settings.update { it.copy(bypassed = !it.bypassed) }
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

    private fun notification(bypassed: Boolean): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val toggle = PendingIntent.getService(
            this, 0, Intent(this, SonaraService::class.java).setAction(ACTION_TOGGLE_BYPASS),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_sonara)
            .setContentTitle(if (bypassed) "Effects bypassed" else "Effects on")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(0, if (bypassed) "Resume" else "Bypass", toggle)
            .build()
    }

    companion object {
        private const val CHANNEL = "status"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_TOGGLE_BYPASS = "io.github.itsyvintsyspider.sonara.TOGGLE_BYPASS"
        private const val DUMP_INTERVAL_MS = 500L

        fun start(context: Context) =
            ContextCompat.startForegroundService(context, Intent(context, SonaraService::class.java))
    }
}

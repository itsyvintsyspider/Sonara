package io.github.itsyvintsyspider.sonara.engine

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Knows which device media plays through, and how loud. */
class OutputMonitor(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val media = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
    private val handler = Handler(Looper.getMainLooper())
    private val _current = MutableStateFlow<String?>(null)
    private val _connected = MutableStateFlow<String?>(null)
    private val _attenuationDb = MutableStateFlow(0f)

    /** Null when Android does not say. */
    val current: StateFlow<String?> = _current.asStateFlow()

    /** The current device if it is one people plug in or pair to listen with, such as headphones. */
    val connected: StateFlow<String?> = _connected.asStateFlow()

    /** How far the media volume is below its maximum on this device. */
    val attenuationDb: StateFlow<Float> = _attenuationDb.asStateFlow()

    init {
        audio.registerAudioDeviceCallback(
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) = changed()
                override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) = changed()
            },
            handler,
        )
        // Android has no public callback for this. The broadcast is what its own Media3 player library relies on too.
        ContextCompat.registerReceiver(
            context,
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = refresh()
            },
            IntentFilter("android.media.VOLUME_CHANGED_ACTION"), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        refresh()
    }

    fun refresh() {
        val device = runCatching { audio.getAudioDevicesForAttributes(media).firstOrNull() }.getOrNull()
        _current.value = device?.let(::label)
        _connected.value = device?.takeIf { it.type in LISTENING_TYPES }?.let(::label)
        _attenuationDb.value = attenuation(device)
    }

    /** Routing can settle a moment after the device list changes, so look twice. */
    private fun changed() {
        refresh()
        handler.postDelayed(::refresh, 1000)
    }

    /** Not every device type is accepted for the exact volume; those use the estimate. */
    @SuppressLint("WrongConstant")
    private fun attenuation(device: AudioDeviceInfo?): Float {
        val stream = AudioManager.STREAM_MUSIC
        val top = audio.getStreamMaxVolume(stream)
        val now = audio.getStreamVolume(stream)
        val exact = device?.let {
            runCatching { audio.getStreamVolumeDb(stream, top, it.type) - audio.getStreamVolumeDb(stream, now, it.type) }.getOrNull()
        }
        // Muted is endlessly far down; some devices give no usable number, so estimate from the slider.
        return (exact?.takeIf { it.isFinite() } ?: (MAX_ATTENUATION_DB * (top - now) / top.coerceAtLeast(1))).coerceIn(0f, MAX_ATTENUATION_DB)
    }

    private fun label(device: AudioDeviceInfo): String = when (device.type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> PHONE_SPEAKER
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> WIRED
        else -> device.productName?.toString()?.ifBlank { null } ?: "Other output"
    }

    companion object {
        const val PHONE_SPEAKER = "Phone speaker"
        const val WIRED = "Wired headphones"
        private const val MAX_ATTENUATION_DB = 60f
        private val LISTENING_TYPES = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER, AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
        )
    }
}

package io.github.itsyvintsyspider.sonara.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Names the device that media is playing through. Null when Android does not say. */
class OutputMonitor(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val media = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
    private val handler = Handler(Looper.getMainLooper())
    private val state = MutableStateFlow(read())
    val current: StateFlow<String?> = state.asStateFlow()

    init {
        audio.registerAudioDeviceCallback(
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) = changed()
                override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) = changed()
            },
            handler,
        )
    }

    fun refresh() {
        state.value = read()
    }

    /** Routing can settle a moment after the device list changes, so look twice. */
    private fun changed() {
        refresh()
        handler.postDelayed(::refresh, 1000)
    }

    private fun read(): String? = runCatching {
        audio.getAudioDevicesForAttributes(media).firstOrNull()?.let(::label)
    }.getOrNull()

    private fun label(device: AudioDeviceInfo): String = when (device.type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> PHONE_SPEAKER
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired headphones"
        else -> device.productName?.toString()?.ifBlank { null } ?: "Other output"
    }

    companion object {
        const val PHONE_SPEAKER = "Phone speaker"
    }
}

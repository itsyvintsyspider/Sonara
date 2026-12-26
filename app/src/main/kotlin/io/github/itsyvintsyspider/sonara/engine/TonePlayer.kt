package io.github.itsyvintsyspider.sonara.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext

/** Plays test tones and keeps other apps quiet meanwhile. */
class TonePlayer(context: Context, onInterrupted: () -> Unit) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { if (it < 0) onInterrupted() }
        .build()

    val volume get() = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
    val volumePercent get() = volume * 100 / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)

    /** False when something more important, such as a call, is using the sound. */
    fun begin() = audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED

    fun end() {
        audio.abandonAudioFocusRequest(focus)
    }

    /** Plays interleaved stereo [samples] once, then waits; cancel it to stop. */
    suspend fun play(samples: FloatArray): Nothing = withContext(Dispatchers.Default) {
        val track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(
                AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * Float.SIZE_BYTES)
            .build()
        try {
            track.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
            track.play()
            awaitCancellation()
        } finally {
            track.release()
        }
    }

    companion object {
        const val SAMPLE_RATE = 48000
    }
}

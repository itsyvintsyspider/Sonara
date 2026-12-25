package io.github.itsyvintsyspider.sonara.core

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private class Wav(val sampleRate: Int, val channels: List<DoubleArray>)

/** About 5 seconds at 48 kHz; later samples are quiet reverb, which cannot be reproduced anyway. */
private const val MAX_FRAMES = 1 shl 18

/** Smooths over a sixth of an octave, roughly what the ear resolves. */
private val SMOOTHING = 2.0.pow(1.0 / 12)

/** Keeps only the tone of an impulse response: timing, reverb and crossfeed are lost. */
internal fun importImpulse(name: String, bytes: ByteArray): ImportResult {
    val wav = readWav(bytes) ?: return ImportResult.Failed("This impulse response is damaged or in an unknown format.")
    // Four channels are left-to-left, left-to-right, right-to-left, right-to-right. Only the direct paths are used.
    val sides = when (wav.channels.size) {
        1 -> listOf(wav.channels[0])
        2 -> wav.channels
        4 -> listOf(wav.channels[0], wav.channels[3])
        else -> return ImportResult.Failed("Impulse responses with ${wav.channels.size} channels are not supported.")
    }.map { magnitudeDb(it, wav.sampleRate) }
    if (sides.any { it == null }) return ImportResult.Failed("This impulse response is silent.")
    val curves = sides.filterNotNull()
    // Files differ widely in level, so the middle of the range is brought to 0 dB, equally on both sides.
    val middle = ImportedCurve.GRID_HZ.indices.filter { ImportedCurve.GRID_HZ[it] in 100.0..10000.0 }
    val level = curves.flatMap { curve -> middle.map { curve[it] } }.average()
    val points = curves.map { curve -> curve.map { (it - level).toFloat().within(ImportedCurve.LIMIT_DB, 0f) } }
    return ImportResult.Curve(ImportedCurve(CurveKind.IRS, name, points.first(), points.last()))
}

private fun magnitudeDb(samples: DoubleArray, sampleRate: Int): List<Double>? {
    if (samples.all { it == 0.0 }) return null
    // Padding with silence gives steps under 1 Hz, fine enough for the lowest bass.
    var size = 65536
    while (size < samples.size * 2) size *= 2
    val re = samples.copyOf(size)
    val im = DoubleArray(size)
    fft(re, im)
    val sums = DoubleArray(size / 2 + 2)
    for (bin in 0..size / 2) sums[bin + 1] = sums[bin] + re[bin] * re[bin] + im[bin] * im[bin]
    val hzPerBin = sampleRate.toDouble() / size
    val top = sampleRate / 2.0
    return ImportedCurve.GRID_HZ.map { grid ->
        val hz = grid.coerceAtMost(top / SMOOTHING)
        val low = (hz / SMOOTHING / hzPerBin).roundToInt().coerceIn(1, size / 2)
        val high = (hz * SMOOTHING / hzPerBin).roundToInt().coerceIn(low, size / 2)
        powerToDb((sums[high + 1] - sums[low]) / (high - low + 1))
    }
}

/** In-place radix-2 transform; sizes must be a power of two. */
internal fun fft(re: DoubleArray, im: DoubleArray) {
    val n = re.size
    var j = 0
    for (i in 1 until n) {
        var bit = n shr 1
        while (j and bit != 0) {
            j = j xor bit
            bit = bit shr 1
        }
        j = j or bit
        if (i < j) {
            re[i] = re[j].also { re[j] = re[i] }
            im[i] = im[j].also { im[j] = im[i] }
        }
    }
    var length = 2
    while (length <= n) {
        val half = length / 2
        val cosines = DoubleArray(half) { cos(-2 * PI * it / length) }
        val sines = DoubleArray(half) { sin(-2 * PI * it / length) }
        for (start in 0 until n step length) {
            for (k in 0 until half) {
                val a = start + k
                val b = a + half
                val x = re[b] * cosines[k] - im[b] * sines[k]
                val y = re[b] * sines[k] + im[b] * cosines[k]
                re[b] = re[a] - x
                im[b] = im[a] - y
                re[a] += x
                im[a] += y
            }
        }
        length *= 2
    }
}

private fun readWav(bytes: ByteArray): Wav? {
    if (bytes.size < 12 || String(bytes, 8, 4, Charsets.ISO_8859_1) != "WAVE") return null
    val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    var format = 0
    var channels = 0
    var sampleRate = 0
    var bits = 0
    var at = 12L
    while (at + 8 <= bytes.size) {
        val start = at.toInt()
        val id = String(bytes, start, 4, Charsets.ISO_8859_1)
        val declared = data.getInt(start + 4).toLong() and 0xFFFFFFFFL
        val body = start + 8
        val length = minOf(declared, (bytes.size - body).toLong()).toInt()
        if (id == "fmt " && length >= 16) {
            format = data.getShort(body).toInt() and 0xFFFF
            channels = data.getShort(body + 2).toInt() and 0xFFFF
            sampleRate = data.getInt(body + 4)
            bits = data.getShort(body + 14).toInt()
            // "Extensible" files keep the real format at the start of the sub-format field.
            if (format == 0xFFFE && length >= 26) format = data.getShort(body + 24).toInt() and 0xFFFF
        } else if (id == "data") {
            val read = sampleReader(data, format, bits) ?: return null
            if (channels !in 1..16 || sampleRate !in 8000..384000) return null
            val width = bits / 8
            val frames = minOf(length / (width * channels), MAX_FRAMES)
            if (frames == 0) return null
            val split = List(channels) { c -> DoubleArray(frames) { read(body + (it * channels + c) * width) } }
            return Wav(sampleRate, split).takeIf { split.all { channel -> channel.all(Double::isFinite) } }
        }
        at = body + declared + (declared and 1)
    }
    return null
}

private fun sampleReader(data: ByteBuffer, format: Int, bits: Int): ((Int) -> Double)? = when (format to bits) {
    1 to 16 -> { at -> data.getShort(at) / 32768.0 }
    1 to 24 -> { at ->
        ((data.get(at + 2).toInt() shl 16) or (data.getShort(at).toInt() and 0xFFFF)) / 8388608.0
    }
    1 to 32 -> { at -> data.getInt(at) / 2147483648.0 }
    3 to 32 -> { at -> data.getFloat(at).toDouble() }
    3 to 64 -> { at -> data.getDouble(at) }
    else -> null
}

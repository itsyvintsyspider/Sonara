package io.github.itsyvintsyspider.sonara.core

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SoundImportTest {
    private fun import(text: String) = importSound("My file.txt", text.toByteArray())
    private fun curve(result: ImportResult) = assertIs<ImportResult.Curve>(result).curve

    private fun ddcLine(rate: Int, vararg filters: EqFilter) = "SR_$rate:" + filters.map(Biquad::of).joinToString(",") {
        "${it.b0},${it.b1},${it.b2},${-it.a1},${-it.a2}"
    }

    private fun wav(format: Int, bits: Int, channels: List<DoubleArray>, junk: Boolean = false): ByteArray {
        val width = bits / 8
        val length = channels[0].size * channels.size * width
        val out = ByteBuffer.allocate(200 + length).order(ByteOrder.LITTLE_ENDIAN)
        out.put("RIFF".toByteArray()).putInt(0).put("WAVEfmt ".toByteArray()).putInt(16)
        out.putShort(format.toShort()).putShort(channels.size.toShort()).putInt(48000).putInt(0).putShort(0).putShort(bits.toShort())
        if (junk) out.put("junk".toByteArray()).putInt(3).putInt(0)
        out.put("data".toByteArray()).putInt(length)
        for (i in channels[0].indices) channels.forEach { channel ->
            when (format to bits) {
                1 to 16 -> out.putShort((channel[i] * 32767).toInt().toShort())
                1 to 24 -> (channel[i] * 8388607).toInt().let { out.putShort(it.toShort()).put((it shr 16).toByte()) }
                else -> out.putFloat(channel[i].toFloat())
            }
        }
        return out.array().copyOf(out.position())
    }

    /** Impulse response of a filter, scaled by [level]. */
    private fun impulse(filter: EqFilter, level: Double = 0.5): DoubleArray {
        val f = Biquad.of(filter)
        var x1 = 0.0; var x2 = 0.0; var y1 = 0.0; var y2 = 0.0
        return DoubleArray(4096) { n ->
            val x = if (n == 0) level else 0.0
            val y = f.b0 * x + f.b1 * x1 + f.b2 * x2 - f.a1 * y1 - f.a2 * y2
            x2 = x1; x1 = x; y2 = y1; y1 = y
            y
        }
    }

    @Test
    fun `ddc undoes the negated coefficients and prefers 48 kHz`() {
        val filter = EqFilter(frequencyHz = 1000, gainDb = 6f)
        val curve = curve(import("SR_44100:9,9,9,9,9\n" + ddcLine(48000, filter, filter.copy(frequencyHz = 100, gainDb = -4f))))
        assertEquals(CurveKind.DDC, curve.kind)
        assertEquals("My file", curve.name)
        assertEquals(6.0, curve.db(1000.0, Side.LEFT), 0.15)
        assertEquals(-4.0, curve.db(100.0, Side.RIGHT), 0.15)
    }

    @Test
    fun `parametric file keeps every filter`() {
        val text = """
            Preamp: -6.1 dB
            Filter 1: ON LSC Fc 105 Hz Gain 6.4 dB Q 0.70
            Filter 2: OFF PK Fc 8800 Hz Gain -5.1 dB Q 1.42
            Channel: R
            Filter 3: ON HPQ Fc 20 Hz Q 0.7
            Filter 4: ON NO Fc 50 Hz
        """.trimIndent()
        val result = assertIs<ImportResult.Filters>(import(text))
        assertEquals(
            listOf(
                EqFilter(FilterType.LOW_SHELF, 105, 6.4f, 0.7f),
                EqFilter(FilterType.PEAK, 8800, -5.1f, 1.42f, enabled = false),
                EqFilter(FilterType.HIGH_PASS, 20, 0f, 0.7f, Side.RIGHT),
            ),
            result.filters,
        )
        assertEquals(1, result.skipped)
    }

    @Test
    fun `parametric export reads back the same`() {
        val filters = listOf(EqFilter(FilterType.HIGH_SHELF, 9000, -2.5f, 0.71f), EqFilter(FilterType.PEAK, 50, 3f, 2f, Side.LEFT))
        val profile = AudioProfile(filters = filters, graphicDb = listOf(4f) + List(9) { 0f })
        val back = assertIs<ImportResult.Filters>(import(profile.toParametricText()))
        assertEquals(listOf(EqFilter(FilterType.PEAK, 31, 4f, 1.41f)) + filters, back.filters)
    }

    @Test
    fun `graphic file is read between its points and exports back`() {
        val curve = curve(import("GraphicEQ: 100 0; 1000 6.0; 10000 -6"))
        assertEquals(0.0, curve.db(20.0, Side.LEFT), 0.01)
        assertEquals(3.0, curve.db(316.2, Side.LEFT), 0.1)
        assertEquals(-6.0, curve.db(20000.0, Side.LEFT), 0.01)
        val profile = AudioProfile().withImport(ImportResult.Curve(curve))
        assertEquals(6f, profile.eqPeakDb(), 0.2f)
        assertEquals(-6.0, curve(import(profile.toGraphicText())).db(100.0, Side.LEFT), 0.3)
    }

    @Test
    fun `impulse response keeps the tone at any level, bit depth and chunk layout`() {
        val filter = EqFilter(frequencyHz = 1000, gainDb = 8f)
        val flat = DoubleArray(4096).also { it[0] = 0.5 }
        listOf(1 to 16, 1 to 24, 3 to 32).forEach { (format, bits) ->
            val curve = curve(importSound("a.irs", wav(format, bits, listOf(impulse(filter), flat), junk = true)))
            assertEquals(8.0, curve.db(1000.0, Side.LEFT) - curve.db(30.0, Side.LEFT), 0.4)
            assertEquals(0.0, curve.db(1000.0, Side.RIGHT) - curve.db(30.0, Side.RIGHT), 0.1)
        }
        val quiet = curve(importSound("a.irs", wav(3, 32, listOf(impulse(filter, 0.001)))))
        val loud = curve(importSound("a.irs", wav(3, 32, listOf(impulse(filter, 20.0)))))
        assertEquals(quiet.db(1000.0, Side.LEFT), loud.db(1000.0, Side.LEFT), 0.01)
    }

    @Test
    fun `short impulse is accurate in the bass`() {
        val filter = EqFilter(frequencyHz = 40, gainDb = 9f, q = 2f)
        val curve = curve(importSound("a.irs", wav(3, 32, listOf(impulse(filter)))))
        listOf(30.0, 40.0, 60.0, 100.0).forEach { hz ->
            assertEquals(Biquad.of(filter).magnitudeDb(hz), curve.db(hz, Side.LEFT) - curve.db(1000.0, Side.LEFT), 0.5)
        }
    }

    @Test
    fun `four channel impulse uses the direct paths`() {
        val peak = impulse(EqFilter(frequencyHz = 1000, gainDb = 8f))
        val flat = DoubleArray(4096).also { it[0] = 0.5 }
        val curve = curve(importSound("a.irs", wav(3, 32, listOf(flat, peak, peak, flat))))
        assertEquals(curve.db(30.0, Side.LEFT), curve.db(1000.0, Side.LEFT), 0.05)
    }

    @Test
    fun `damaged files fail with a reason`() {
        val silent = wav(3, 32, listOf(DoubleArray(64)))
        val notANumber = wav(3, 32, listOf(DoubleArray(64) { Double.NaN }))
        listOf(
            "hello".toByteArray(), ByteArray(0), "RIFF".toByteArray(), "SR_48000:1,2,3".toByteArray(), "SR_48000:1,2,x,4,5".toByteArray(),
            "GraphicEQ: 20".toByteArray(), "Filter 1: ON NO Fc 5 Hz".toByteArray(), silent, notANumber, silent.copyOf(30),
        ).forEach { assertIs<ImportResult.Failed>(importSound("x", it)) }
    }

    @Test
    fun `import replaces its own kind only and survives a backup`() {
        val ddc = curve(import(ddcLine(48000, EqFilter(gainDb = 3f))))
        val graphic = curve(import("GraphicEQ: 20 1; 20000 1"))
        val profile = AudioProfile(preampDb = -5f).withImport(ImportResult.Curve(ddc)).withImport(ImportResult.Curve(graphic))
            .withImport(ImportResult.Curve(ddc.copy(name = "Second")))
        assertEquals(listOf("My file", "Second"), profile.imports.map { it.name })
        val settings = Settings(tunings = mapOf(Settings.MAIN to Tuning().edited { profile }))
        assertEquals(profile, Settings.fromJson(settings.toJson())!!.tuning(null).profile)
        assertNull(ddc.copy(left = listOf(1f)).sanitized())
        assertTrue(profile.copy(imports = listOf(ddc.copy(enabled = false))).eqPeakDb() == 0f)
        assertContains(profile.toParametricText(), "Preamp:")
    }

    @Test
    fun `fft finds a sine`() {
        val re = DoubleArray(64) { sin(2 * PI * 5 * it / 64) }
        val im = DoubleArray(64)
        fft(re, im)
        assertEquals(-32.0, im[5], 1e-9)
        assertEquals(0.0, im[6], 1e-9)
    }

    @Test
    fun `zip gives every curve inside and ignores the rest`() {
        fun zip(vararg files: Pair<String, String>) = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zip ->
                files.forEach { (name, text) ->
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(text.toByteArray())
                }
            }
        }.toByteArray()
        val ddc = ddcLine(48000, EqFilter(gainDb = 3f))
        val kit = zip("kit/README.md" to "hello", "kit/one.vdc" to ddc, "two.txt" to "GraphicEQ: 20 1; 20000 1")
        assertEquals(listOf("one", "two"), importSounds("kit.zip", kit).map { curve(it).name })
        assertIs<ImportResult.Failed>(importSounds("kit.zip", zip("a.txt" to "hello")).single())
        assertIs<ImportResult.Failed>(importSounds("kit.zip", "PK\u0003\u0004 broken".toByteArray()).single())
        assertEquals("one", curve(importSounds("one.vdc", ddc.toByteArray()).single()).name)
    }
}

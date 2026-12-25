package io.github.itsyvintsyspider.sonara.core

import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LookTest {
    private fun luminance(argb: Int): Double {
        fun channel(shift: Int) = ((argb shr shift and 0xFF) / 255.0).let {
            if (it <= 0.04045) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    private fun contrast(a: Int, b: Int): Double {
        val (dark, light) = listOf(luminance(a), luminance(b)).sorted()
        return (light + 0.05) / (dark + 0.05)
    }

    @Test
    fun `ends are black and white and red looks red`() {
        assertEquals(0xFF000000.toInt(), toneColor(200.0, 40.0, 0))
        assertEquals(0xFFFFFFFF.toInt(), toneColor(200.0, 40.0, 100))
        val red = toneColor(30.0, 60.0, 50)
        assertTrue((red shr 16 and 0xFF) > 2 * (red and 0xFF))
    }

    @Test
    fun `every accent keeps text readable`() {
        Accent.entries.forEach { accent ->
            val hue = accent.hue ?: return@forEach
            fun tone(value: Int) = toneColor(hue, accent.chroma, value)
            assertTrue(contrast(tone(40), tone(100)) >= 4.5)
            assertTrue(contrast(tone(80), tone(20)) >= 4.5)
            assertTrue(contrast(tone(80), toneColor(hue, accent.chroma / 10, 22)) >= 4.5)
        }
    }

    @Test
    fun `nothing style starts in black and white and leaves a chosen colour alone afterwards`() {
        val dots = Look().withStyle(LookStyle.NOTHING)
        assertEquals(Accent.MONO, dots.accent)
        assertEquals(Accent.WALLPAPER, dots.withStyle(LookStyle.EXPRESSIVE).accent)
        assertEquals(Accent.RED, dots.copy(accent = Accent.RED).withStyle(LookStyle.EXPRESSIVE).accent)
    }

    @Test
    fun `the renamed style still reads settings saved under its old name`() {
        val settings = Settings(look = Look(style = LookStyle.NOTHING))
        assertTrue("DOT_MATRIX" in settings.toJson())
        assertEquals(LookStyle.NOTHING, Settings.fromJson(settings.toJson())!!.look.style)
    }
}

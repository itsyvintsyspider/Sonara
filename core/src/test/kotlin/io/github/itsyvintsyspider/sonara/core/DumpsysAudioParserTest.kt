package io.github.itsyvintsyspider.sonara.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DumpsysAudioParserTest {
    @Test
    fun `reads players and skips session zero`() {
        val dump = javaClass.getResource("/dumpsys_audio_aosp.txt")!!.readText()
        assertEquals(
            listOf(PlayerSession(10234, 1241, "started"), PlayerSession(10250, 1257, "paused")),
            DumpsysAudioParser.parse(dump),
        )
    }

    @Test
    fun `reads every session in a real Android 17 dump`() {
        val dump = javaClass.getResource("/dumpsys_audio_android17.txt")!!.readText()
        val expected = Regex("sessionId:([1-9]\\d*)").findAll(dump).map { it.groupValues[1].toInt() }.toSet()
        assertTrue(expected.isNotEmpty())
        assertEquals(expected, DumpsysAudioParser.parse(dump).map { it.sessionId }.toSet())
    }

    @Test
    fun `reads the older single device format`() {
        val line = "  AudioPlaybackConfiguration piid:7 deviceId:2 type:android.media.AudioTrack u/pid:10100/42 " +
            "state:started attr:AudioAttributes: usage=USAGE_MEDIA content=CONTENT_TYPE_MUSIC flags=0x0 tags= bundle=null sessionId:33"
        assertEquals(listOf(PlayerSession(10100, 33, "started")), DumpsysAudioParser.parse(line))
    }

    @Test
    fun `ignores denials, truncated lines and overflowing numbers`() {
        val dump = """
            Permission Denial: can't dump AudioService
            AudioPlaybackConfiguration piid:7 deviceId:2 type:x u/pid:10100/42 state:started
            AudioPlaybackConfiguration piid:7 type:x u/pid:10100/42 state:started attr:y sessionId:99999999999
        """.trimIndent()
        assertEquals(emptyList(), DumpsysAudioParser.parse(dump))
    }
}

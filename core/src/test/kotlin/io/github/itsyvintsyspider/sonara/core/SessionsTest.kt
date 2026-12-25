package io.github.itsyvintsyspider.sonara.core

import kotlin.test.Test
import kotlin.test.assertEquals

class SessionsTest {
    private val known = mapOf(0 to "music", 5 to "music", 6 to "game")

    @Test
    fun `legacy only targets the global session`() {
        assertEquals(listOf(Target(0, null)), planTargets(true, Mode.LEGACY, setOf("music"), known))
    }

    @Test
    fun `non-legacy only targets chosen apps and never the global session`() {
        assertEquals(listOf(Target(5, "music")), planTargets(true, Mode.NON_LEGACY, setOf("music"), known))
    }

    @Test
    fun `inactive targets nothing`() {
        Mode.entries.forEach { assertEquals(emptyList(), planTargets(false, it, setOf("music"), known)) }
    }

    @Test
    fun `tracker merges sources and handles close`() {
        val tracker = SessionTracker().opened(5, "music").opened(0, "bad").dumped(mapOf(6 to "game"))
        assertEquals(mapOf(5 to "music", 6 to "game"), tracker.known)
        assertEquals(mapOf(6 to "game"), tracker.closed(5).known)
    }

    @Test
    fun `announced session is dropped once it disappears from dumps`() {
        val tracker = SessionTracker().opened(5, "music")
        assertEquals(setOf(5), tracker.dumped(emptyMap()).known.keys)
        assertEquals(emptySet(), tracker.dumped(mapOf(5 to "music")).dumped(emptyMap()).known.keys)
    }
}

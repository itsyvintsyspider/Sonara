package io.github.itsyvintsyspider.sonara.core

import java.net.URI
import java.net.URLDecoder
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IssueLinkTest {
    private fun report(events: List<String>) = diagnosticsReport(
        DiagnosticsInput(
            "0.9.1", "Maker Phone & Co #3", "16 (API 36)", enabled = true, bypassed = false, Mode.LEGACY, 0,
            headphoneCorrection = false, quietListening = false, mapOf("DUMP" to true), dynamicsProcessingAvailable = true,
            emptyList(), events,
        ),
    )

    private fun body(url: String) = URLDecoder.decode(URI(url).rawQuery.removePrefix("body="), "UTF-8")

    @Test
    fun `the whole report arrives, whatever characters it has`() {
        val report = report(listOf("12:00:01 Session 9 failed: 100% & more"))
        val url = newIssueUrl(report)
        assertTrue(url.startsWith("$ISSUES_URL/new?body="))
        assertContains(body(url), report.trim())
        assertFalse("left out" in body(url))
    }

    @Test
    fun `a long report keeps the device and the newest events`() {
        val url = newIssueUrl(report(List(50) { "12:00:$it Session 100$it failed: IllegalStateException: the effect engine did not answer in time" }))
        assertTrue(url.length <= 5000)
        assertContains(body(url), "Maker Phone & Co #3")
        assertContains(body(url), "Session 10049 ")
        assertContains(body(url), "older left out")
        assertFalse("Session 1000 " in body(url))
    }

    @Test
    fun `a report that can never fit still opens an issue`() {
        assertContains(body(newIssueUrl("x".repeat(9000))), "paste it here")
    }
}

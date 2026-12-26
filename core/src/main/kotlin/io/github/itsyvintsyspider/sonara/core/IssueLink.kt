package io.github.itsyvintsyspider.sonara.core

import java.net.URLEncoder

const val ISSUES_URL = "https://github.com/itsyvintsyspider/Sonara/issues"

/** GitHub refuses addresses over about 8000 characters. This leaves room for its sign-in page, which encodes them again. */
private const val MAX_URL = 5000
private const val EVENTS = "Recent events\n"

/** Opens a new GitHub issue with [report] filled in. The oldest events are left out if it would get too long. */
fun newIssueUrl(report: String): String {
    val head = report.substringBefore(EVENTS)
    val events = report.substringAfter(EVENTS, "").lines().filter { it.isNotBlank() }
    return (0..events.size).firstNotNullOfOrNull { left ->
        val note = if (left == 0) emptyList() else listOf("- ($left older left out)")
        val text = if (events.isEmpty()) head else head + EVENTS + (note + events.drop(left)).joinToString("\n")
        issueUrl(text).takeIf { it.length <= MAX_URL }
    } ?: issueUrl("(The report was too long. Please paste it here.)")
}

private fun issueUrl(report: String): String {
    val body = """
        |**What went wrong?**
        |
        |
        |**Which app was playing, and through what (speaker, wired, Bluetooth)?**
        |
        |
        |**Report from Sonara**
        |```
        |${report.trim()}
        |```
    """.trimMargin()
    return "$ISSUES_URL/new?body=" + URLEncoder.encode(body, "UTF-8").replace("+", "%20")
}

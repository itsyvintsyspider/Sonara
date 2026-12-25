package io.github.itsyvintsyspider.sonara.core

import kotlinx.serialization.Serializable

@Serializable
enum class Mode { LEGACY, NON_LEGACY }

const val GLOBAL_SESSION = 0

/** [packageName] is null for the global session. */
data class Target(val sessionId: Int, val packageName: String?)

/** The only place that decides where effects go, so the two modes can never overlap. */
fun planTargets(
    active: Boolean,
    mode: Mode,
    selectedPackages: Set<String>,
    knownSessions: Map<Int, String>,
): List<Target> = when {
    !active -> emptyList()
    mode == Mode.LEGACY -> listOf(Target(GLOBAL_SESSION, null))
    else -> knownSessions
        .filter { (session, pkg) -> session > GLOBAL_SESSION && pkg in selectedPackages }
        .map { (session, pkg) -> Target(session, pkg) }
        .sortedBy { it.sessionId }
}

/** Merges sessions announced by broadcast with sessions seen in `dumpsys audio`. */
data class SessionTracker(
    private val announced: Map<Int, String> = emptyMap(),
    private val detected: Map<Int, String> = emptyMap(),
) {
    val known: Map<Int, String> get() = announced + detected

    fun opened(sessionId: Int, packageName: String) =
        if (sessionId > GLOBAL_SESSION) copy(announced = announced + (sessionId to packageName)) else this

    fun closed(sessionId: Int) = copy(announced = announced - sessionId, detected = detected - sessionId)

    /** A session that was in the last dump but not this one is gone, even if its app never announced a close. */
    fun dumped(sessions: Map<Int, String>) =
        copy(announced = announced - (detected.keys - sessions.keys), detected = sessions)
}

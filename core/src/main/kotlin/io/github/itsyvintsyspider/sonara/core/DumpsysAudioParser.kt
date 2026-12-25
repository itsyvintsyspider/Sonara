package io.github.itsyvintsyspider.sonara.core

data class PlayerSession(val uid: Int, val sessionId: Int, val state: String)

/** Reads the player list that `dumpsys audio` prints from AudioPlaybackConfiguration.toString(). */
object DumpsysAudioParser {
    private val PLAYER = Regex(
        """AudioPlaybackConfiguration piid:\d+ .*?\bu/pid:(\d+)/\d+ state:(\S+) .*?\bsessionId:(\d+)""",
    )

    fun parse(dump: String): List<PlayerSession> = dump.lineSequence()
        .mapNotNull { PLAYER.find(it) }
        .mapNotNull { match ->
            val (uid, state, session) = match.destructured
            PlayerSession(
                uid.toIntOrNull() ?: return@mapNotNull null,
                session.toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null,
                state,
            )
        }
        .distinctBy { it.sessionId }
        .toList()
}

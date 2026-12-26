package io.github.itsyvintsyspider.sonara.core

import kotlinx.serialization.Serializable

/** What Android's reverb is set to. [brightness] is how long treble rings compared to the rest, in thousandths. */
enum class Room(
    val label: String, val detail: String, val decayMs: Int, val brightness: Short, val delayMs: Int, val density: Short,
) {
    ROOM("Room", "Short and close, like a living room", 500, 800, 5, 900),
    HALL("Hall", "Long and wide, like a concert hall", 1900, 600, 25, 1000),
    PLATE("Plate", "Smooth and bright, like a studio effect", 1300, 950, 0, 1000),
}

/** Reverb and stereo widening, each 0 to 100 percent. Android's own effects, next to the ones that shape tone. */
@Serializable
data class Space(val room: Room = Room.ROOM, val reverb: Float = 0f, val width: Float = 0f) {
    fun sanitized() = Space(room, reverb.within(0f..100f, 0f), width.within(0f..100f, 0f))

    fun describe() = listOfNotNull(
        "${room.label} reverb at ${reverb.toInt()}%".takeIf { reverb > 0 },
        "Widening at ${width.toInt()}%".takeIf { width > 0 },
    )
}

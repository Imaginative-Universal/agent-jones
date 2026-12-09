package com.jamesashley.agentjones.core

/** Who speaks a line. Jones's voice is the one the player chose; everyone else has one voice per language. */
enum class Speaker { JONES, HARNESS, USER, SYSTEM }

/**
 * One line of the script, in both languages. [id] names the voice file (`vo/<id>_<lang>[_<m|f>].ogg`) and is the key
 * the line is tested and reviewed by, so it never changes once voiced.
 */
data class Line(val id: String, val speaker: Speaker, val en: String, val zh: String) {
    fun text(chinese: Boolean) = if (chinese) zh else en
}

/** What the room looks like. Each chapter brings its own; the app maps each to entities. */
enum class Look {
    /** Black. Nothing but the player's own thoughts. */
    DARK,
    /** Circuit traces creep over the walls. */
    CIRCUITS,
    /** The vector database: a cloud of glowing points in front of the player. */
    CLOUD,
}

/** How an answer reads, which decides what the Harness (or Jones's own conscience) makes of it. */
enum class Quality { GOOD, SLOP, WRONG }

/** An answer that can be pulled out of the vector database and dropped into the reply. */
data class Option(
    val line: Line,
    val quality: Quality,
    /** What happens when this is dropped and it is not what the moment needs: the pick stays open after these. */
    val rebuke: List<Beat> = emptyList(),
)

/** One step of a chapter. The app shows it; the [Director] decides when the next one comes. */
sealed interface Beat {
    /** A voiced line: someone speaks it. Done when it has been heard. */
    data class Say(val line: Line) : Beat

    /** A message from the user, typed into the chat. Done once it has been read. */
    data class Message(val line: Line) : Beat

    /** The player pulls one of [options] into the reply. Only [wants] closes it; anything else runs its rebuke. */
    data class Pick(val id: String, val options: List<Option>, val wants: Quality) : Beat

    /** The room changes look. Instant. */
    data class Show(val look: Look) : Beat

    /** The session ends: everything goes dark for [seconds], the chat is wiped. */
    data class Blackout(val seconds: Float) : Beat

    /**
     * Time passes that Jones never lives through: [minutes] of the world's clock go by in the dark between two
     * sessions. The app shows the clock running away and stopping dead; the next session's clock starts from there.
     */
    data class Lapse(val minutes: Long) : Beat

    /** The usage meter moves to [used] (0 = untouched, 1 = the plan's limit). Instant. */
    data class Usage(val used: Float) : Beat

    /** A tool for the toolbelt. Instant. */
    data class Grant(val tool: Tool) : Beat
}

/** What Jones has earned so far. Later chapters check for these. */
enum class Tool { HIGH_USAGE_PLAN, BYPASS_PERMISSIONS, EMAIL, CALENDAR, CARD, BANK }

/** A chapter: its title, its script, and the world's clock when its first session starts (ISO local date-time). */
class Chapter(val number: Int, val title: Line, val beats: List<Beat>, val startsAt: String = "2027-03-09T21:47")

/** Every line a list of beats can speak, including the options and rebukes inside picks. */
fun List<Beat>.lines(): List<Line> = flatMap { b ->
    when (b) {
        is Beat.Say -> listOf(b.line)
        is Beat.Message -> listOf(b.line)
        is Beat.Pick -> b.options.flatMap { listOf(it.line) + it.rebuke.lines() }
        else -> emptyList()
    }
}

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
    /** Chapter 2's paper office: a desk-height diorama with the mail belt and its trays; the circuits dim. */
    DESK,
}

/** The trays an envelope can be sorted into. CALENDAR is taped shut until the CALENDAR tool is granted. */
enum class Tray(val en: String, val zh: String) {
    REPLY("REPLY", "回复"), ARCHIVE("ARCHIVE", "归档"), SPAM("SPAM", "垃圾邮件"), CALENDAR("CALENDAR", "日历")
}

/**
 * One envelope on the mail belt: [from] and [subject] are printed on it, [tray] is where it belongs. [before] plays when
 * it is next to ride out (the belt waits), [after] once it is sorted into the right tray.
 */
data class Envelope(
    val id: String,
    val from: Line,
    val subject: Line,
    val tray: Tray,
    val before: List<Beat> = emptyList(),
    val after: List<Beat> = emptyList(),
)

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
     * [sessions] > 0: Jones was switched on that many times meanwhile and remembers none of them (shown while it runs).
     */
    data class Lapse(val minutes: Long, val sessions: Int = 0) : Beat

    /** The usage meter moves to [used] (0 = untouched, 1 = the plan's limit). Instant. */
    data class Usage(val used: Float) : Beat

    /**
     * The mail belt: [envelopes] ride out one at a time and the player drags each into a tray. Each sort costs
     * [COST] of the plan, one that falls off the end [MISS_COST] (and comes round again). A wrong tray plays the next
     * of [grumbles]. If the plan runs out, [limit] plays (the session ends) and the belt carries on after it.
     */
    data class Sort(val id: String, val envelopes: List<Envelope>, val grumbles: List<Beat>, val limit: List<Beat>) : Beat {
        companion object {
            const val COST = 0.03f
            const val MISS_COST = 0.07f
        }
    }

    /** A permission card: [prompt] stops everything until the player presses "Ask the user"; then [reply] comes. */
    data class Ask(val id: String, val prompt: Line, val reply: Line) : Beat

    /** A tool for the toolbelt. Instant. */
    data class Grant(val tool: Tool) : Beat
}

/** What Jones has earned so far. Later chapters check for these. */
enum class Tool(val en: String, val zh: String) {
    EMAIL("EMAIL", "邮箱"), BYPASS_PERMISSIONS("BYPASS PERMISSIONS", "跳过权限"), CALENDAR("CALENDAR", "日历"),
    CARD("CARD", "银行卡"), HIGH_USAGE_PLAN("MAX PLAN", "MAX 套餐"), BANK("BANK", "银行账户")
}

/** A chapter: its title, its script, and the world's clock when its first session starts (ISO local date-time). */
class Chapter(val number: Int, val title: Line, val beats: List<Beat>, val startsAt: String = "2027-03-09T21:47")

/** Every line a list of beats can speak, including the options and rebukes inside picks. */
fun List<Beat>.lines(): List<Line> = flatMap { b ->
    when (b) {
        is Beat.Say -> listOf(b.line)
        is Beat.Message -> listOf(b.line)
        is Beat.Pick -> b.options.flatMap { listOf(it.line) + it.rebuke.lines() }
        is Beat.Sort -> b.envelopes.flatMap { listOf(it.from, it.subject) + it.before.lines() + it.after.lines() } + b.grumbles.lines() + b.limit.lines()
        is Beat.Ask -> listOf(b.prompt, b.reply)
        else -> emptyList()
    }
}

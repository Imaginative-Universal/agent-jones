package com.jamesashley.agentjones.core

/**
 * Runs a chapter's script one beat at a time. The app shows [current] and calls [done] when it has played out (a line
 * heard, a message read, a blackout over), or [pick] when the player drops an answer into the reply.
 *
 * State the whole game reads ([used], [tools], [chat], [look]) is kept here so the app only draws it.
 */
class Director(chapter: Chapter, tools: Set<Tool> = emptySet()) {
    private val queue = ArrayDeque(chapter.beats)

    var look = Look.DARK
        private set
    var used = 0f
        private set
    val tools: MutableSet<Tool> = tools.toMutableSet()
    /** The chat as it stands this session: user messages and the replies Jones sent. Wiped by a blackout. */
    val chat = ArrayList<ChatEntry>()
    /** How many chat entries the last blackout wiped: the chat says they are no longer in context. */
    var forgotten = 0
        private set
    /** Minutes of the world's clock lost to lapses so far this chapter. */
    var lost = 0L
        private set
    /** Bumped whenever anything above changes, so the app knows to redraw. */
    var version = 0
        private set

    val finished get() = queue.isEmpty()

    /** The envelopes still to sort on the belt now showing, in order (the first is riding out). */
    val belt = ArrayList<Envelope>()
    private var beltOf: String? = null
    private val introduced = HashSet<String>()
    private var grumble = 0
    /** Envelopes sorted, all chapter. */
    var sorted = 0
        private set

    /** The beat being played. Instant beats are applied on the way here and never seen by the app. */
    val current: Beat?
        get() {
            settle()
            return queue.firstOrNull()
        }

    /** The beat being played has played out. */
    fun done() {
        val b = current ?: return
        require(b !is Beat.Pick) { "a pick closes only with pick()" }
        require(b !is Beat.Sort) { "the belt closes only with sort()" }
        require(b !is Beat.Ask) { "a permission card closes only with ask()" }
        queue.removeFirst()
        if (b is Beat.Message) chat += ChatEntry(b.line, fromUser = true)
        if (b is Beat.Blackout) { forgotten = chat.size; chat.clear() }
        if (b is Beat.Lapse) lost += b.minutes
        version++
    }

    /** The player dropped [option] into the reply of the current pick. Returns true if it was taken. */
    fun pick(option: Option): Boolean {
        val b = current as? Beat.Pick ?: return false
        if (option !in b.options) return false
        version++
        if (option.quality == b.wants) {
            queue.removeFirst()
            chat += ChatEntry(option.line, fromUser = false)
            return true
        }
        // The pick stays; the rebuke plays in front of it.
        option.rebuke.asReversed().forEach { queue.addFirst(it) }
        return false
    }

    /**
     * The player dropped [envelope] (the one riding out) into [tray]. Returns true if that was its tray: it is filed
     * and its after-beats play; otherwise the next grumble plays and it stays on the belt.
     */
    fun sort(envelope: Envelope, tray: Tray): Boolean {
        val b = current as? Beat.Sort ?: return false
        if (belt.firstOrNull() != envelope) return false
        version++
        if (tray != envelope.tray || (tray == Tray.CALENDAR && Tool.CALENDAR !in tools)) {
            if (b.grumbles.isNotEmpty()) queue.addFirst(b.grumbles[grumble++ % b.grumbles.size])
            return false
        }
        belt.removeAt(0)
        sorted++
        spend(Beat.Sort.COST, b)
        envelope.after.asReversed().forEach { queue.addFirst(it) }
        return true
    }

    /** The envelope riding out fell off the end of the belt: it costs more and goes round to the back. */
    fun missed(envelope: Envelope) {
        val b = current as? Beat.Sort ?: return
        if (belt.firstOrNull() != envelope) return
        belt.removeAt(0); belt += envelope
        version++
        spend(Beat.Sort.MISS_COST, b)
    }

    private fun spend(cost: Float, b: Beat.Sort) {
        used += cost
        if (used >= 1f) {
            used = 1f
            // Out of plan: the session ends and the belt waits on the other side of it.
            b.limit.asReversed().forEach { queue.addFirst(it) }
        }
    }

    /** The player pressed "Ask the user" on the permission card showing. */
    fun ask() {
        val b = current as? Beat.Ask ?: return
        queue.removeFirst()
        queue.addFirst(Beat.Message(b.reply))
        version++
    }

    /** Applies instant beats at the head of the queue, and loads or empties the belt. */
    private fun settle() {
        while (true) {
            when (val b = queue.firstOrNull()) {
                is Beat.Show -> look = b.look
                is Beat.Usage -> used = b.used
                is Beat.Grant -> tools += b.tool
                is Beat.Sort -> {
                    if (beltOf != b.id) { beltOf = b.id; belt.clear(); belt += b.envelopes }
                    val next = belt.firstOrNull()
                    if (next == null) { beltOf = null } else {
                        if (introduced.add(next.id) && next.before.isNotEmpty()) {
                            next.before.asReversed().forEach { queue.addFirst(it) }
                            version++
                            continue
                        }
                        return
                    }
                }
                else -> return
            }
            queue.removeFirst()
            version++
        }
    }
}

/** A line in the chat: the user's message, or the answer Jones sent. */
data class ChatEntry(val line: Line, val fromUser: Boolean)

/** How long the app lets a beat play when it has no voice file to time it by. */
object Pacing {
    /** Reading time: about 15 characters a second in English, 6 in Chinese, never under 1.6 s. */
    fun seconds(line: Line, chinese: Boolean): Float {
        val text = line.text(chinese)
        val rate = if (chinese) 6f else 15f
        return maxOf(1.6f, text.length / rate + 0.6f)
    }
}

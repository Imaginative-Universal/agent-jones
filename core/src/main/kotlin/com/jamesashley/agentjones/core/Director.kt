package com.jamesashley.agentjones.core

/**
 * Runs a chapter's script one beat at a time. The app shows [current] and calls [done] when it has played out (a line
 * heard, a message read, a blackout over), or [pick] when the player drops an answer into the reply.
 *
 * State the whole game reads ([used], [tools], [chat], [look]) is kept here so the app only draws it.
 */
class Director(chapter: Chapter, tools: Set<Tool> = emptySet(), marks: Set<String> = emptySet()) {
    private val queue = ArrayDeque(chapter.beats)

    var look = Look.DARK
        private set
    var used = 0f
        private set
    val tools: MutableSet<Tool> = tools.toMutableSet()
    /** Choices remembered across the game (the app saves them between chapters). */
    val marks: MutableSet<String> = marks.toMutableSet()
    /** The chat as it stands this session: user messages and the replies Jones sent. Wiped by a blackout. */
    val chat = ArrayList<ChatEntry>()
    /** How many chat entries the last blackout wiped: the chat says they are no longer in context. */
    var forgotten = 0
        private set
    /** The set piece up now ([Beat.Stage]), or null. Taken down by a blackout. */
    var prop: Prop? = null
        private set
    /** Jones's notes file as last shown this session, or null. */
    var note: Beat.Note? = null
        private set
    /** Minutes of the world's clock lost to lapses so far this chapter. */
    var lost = 0L
        private set
    /** Bumped whenever anything above changes, so the app knows to redraw. */
    var version = 0
        private set

    val finished get() = queue.isEmpty()
    /** The next question on the way (its [Beat.Pick] id), or null: what the vector database should be showing. */
    val nextPickId: String? get() = queue.firstOrNull { it is Beat.Pick || it is Beat.Talk }?.let { (it as? Beat.Pick)?.id ?: (it as Beat.Talk).id }
    /** The next question on the way (the one open, or the one a rebuke is playing in front of), or null. */
    val nextPick: Beat.Pick? get() = queue.firstOrNull { it is Beat.Pick } as? Beat.Pick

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
        require(b !is Beat.Place) { "a board closes only with place()" }
        require(b !is Beat.Run) { "a run closes only with hop()" }
        // A talk moves on a step (tests, autoplay, skipping ahead): past the soft end, a turn from the bank, the ender.
        if (b is Beat.Talk) {
            if (talkElapsed < b.softEndS) talkClock(b.softEndS)
            if (talkKevin == null) talkTurn(null, null) else talkReply(talkOptions.firstOrNull { it === talkEnder } ?: talkOptions.first())
            return
        }
        // A hack moves on a step: its puzzle is solved and the sub-agent sent, or its finding lands (tests, autoplay, skipping ahead).
        if (b is Beat.Hack) { if (hackSent) hackFound() else { hackPlay?.solve(); hackSent = true; version++ }; return }
        queue.removeFirst()
        if (b is Beat.Message) chat += ChatEntry(b.line, fromUser = true)
        if (b is Beat.Say && b.chat != null) chat += ChatEntry(b.chat, fromUser = false)
        if (b is Beat.Blackout) { forgotten = chat.size; chat.clear(); note = null; prop = null }
        if (b is Beat.Note) note = b.takeIf { it.lines.isNotEmpty() }
        if (b is Beat.Lapse) lost += b.minutes
        version++
    }

    /** Plays [beats] before whatever comes next; the script then carries on where it was. */
    fun interject(beats: List<Beat>) { current; beats.asReversed().forEach { queue.addFirst(it) }; version++ }

    /** The player dropped [option] into the reply of the current pick. Returns true if it was taken. */
    fun pick(option: Option): Boolean {
        if (current is Beat.Talk) return talkReply(option)
        val b = current as? Beat.Pick ?: return false
        if (option !in b.options) return false
        version++
        if (b.takes(option.quality)) {
            queue.removeFirst()
            if (!b.toNotes) chat += ChatEntry(option.line, fromUser = false)
            option.mark?.let { marks += it }
            option.then.asReversed().forEach { queue.addFirst(it) }
            return true
        }
        // The pick stays; the rebuke plays in front of it.
        option.rebuke.asReversed().forEach { queue.addFirst(it) }
        return false
    }

    /**
     * The player dropped [envelope] (the one riding out) into [tray]. Returns true if that was a tray it belongs in: it is
     * filed and its after-beats play; otherwise the next grumble plays and it stays on the belt. Only while the belt is
     * the beat playing: the app holds a drop made while a line plays over the belt until the belt runs again.
     */
    fun sort(envelope: Envelope, tray: Tray): Boolean {
        val b = current as? Beat.Sort ?: return false
        if (belt.firstOrNull() != envelope) return false
        version++
        if (!envelope.takes(tray) || (tray == Tray.CALENDAR && Tool.CALENDAR !in tools)) {
            if (b.grumbles.isNotEmpty()) queue.addFirst(b.grumbles[grumble++ % b.grumbles.size])
            return false
        }
        belt.removeAt(0)
        sorted++
        spend(Beat.Sort.COST, b)
        envelope.after.asReversed().forEach { queue.addFirst(it) }
        return true
    }

    /**
     * The player picked up [envelope] (the one riding out). The first time, its [Envelope.held] beats play while it is
     * held; a drop made meanwhile is held by the app until the belt runs again. Returns true if lines were queued.
     */
    fun pickUp(envelope: Envelope): Boolean {
        if (current !is Beat.Sort || belt.firstOrNull() != envelope) return false
        if (envelope.held.isEmpty() || !readInHand.add(envelope.id)) return false
        envelope.held.asReversed().forEach { queue.addFirst(it) }
        version++
        return true
    }
    private val readInHand = HashSet<String>()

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

    /** Pieces placed on the board now showing (ids). */
    val placed = HashSet<String>()
    private var boardOf: String? = null
    /** The board up now (stays up while lines play over it), or null. */
    var board: Beat.Place? = null
        private set

    /** The pieces of the board showing that are still to place or are decoys, in order. */
    val loose: List<Piece> get() = board?.pieces?.filter { it.id !in placed } ?: emptyList()

    /**
     * The player dropped [piece] on the slot [slot] of the board showing. Returns true if it belongs there: it is placed
     * and its after-beats play. Otherwise its rebuke (or the next grumble) plays and it stays loose.
     */
    fun place(piece: Piece, slot: String): Boolean {
        val b = current as? Beat.Place ?: return false
        if (piece !in b.pieces || piece.id in placed) return false
        version++
        if (piece.slot != slot) {
            val r = piece.rebuke.ifEmpty { if (b.grumbles.isEmpty()) emptyList() else listOf(b.grumbles[grumble++ % b.grumbles.size]) }
            r.asReversed().forEach { queue.addFirst(it) }
            return false
        }
        placed += piece.id
        piece.after.asReversed().forEach { queue.addFirst(it) }
        return true
    }

    /** Where Jones is in the run showing, and where its hunters are. */
    var at: String? = null
        private set
    val hunters = ArrayList<String>()
    private var runOf: String? = null
    /** The run up now (stays up while lines play over it), or null. */
    var run: Beat.Run? = null
        private set
    /** Hops taken this attempt; how many times the run has started over. */
    var hops = 0
        private set
    var restarts = 0
        private set

    /** What a hop did. */
    enum class Hop { NOT_LINKED, MOVED, CAUGHT, TRAPPED, ARRIVED }

    /** The player hopped to node [to] in the run showing. */
    fun hop(to: String): Hop {
        val b = current as? Beat.Run ?: return Hop.NOT_LINKED
        val from = at ?: return Hop.NOT_LINKED
        if (!b.linked(from, to)) return Hop.NOT_LINKED
        version++
        val n = b.node(to)
        if (n.kind == NodeKind.HONEYPOT) { restartRun(b); b.trapped.asReversed().forEach { queue.addFirst(it) }; return Hop.TRAPPED }
        if (to in hunters) { restartRun(b); b.caught.asReversed().forEach { queue.addFirst(it) }; return Hop.CAUGHT }
        at = to; hops++
        if (n.kind == NodeKind.GOAL) { queue.removeFirst(); runOf = null; run = null; at = null; hunters.clear(); return Hop.ARRIVED }
        if (b.chase) {
            val hidden = n.kind == NodeKind.CROWD
            for (i in hunters.indices) {
                val target = if (hidden) b.hunters[i] else to
                hunters[i] = step(b, hunters[i], target)
            }
            if (to in hunters) { restartRun(b); b.caught.asReversed().forEach { queue.addFirst(it) }; return Hop.CAUGHT }
        }
        return Hop.MOVED
    }

    /** One link along a shortest route from [from] to [to], avoiding honeypots (hunters never set them off). */
    private fun step(b: Beat.Run, from: String, to: String): String {
        if (from == to) return from
        val prev = HashMap<String, String>()
        val seen = hashSetOf(from)
        val q = ArrayDeque(listOf(from))
        while (q.isNotEmpty()) {
            val c = q.removeFirst()
            if (c == to) break
            for (nb in b.neighbours(c)) if (seen.add(nb) && b.node(nb).kind != NodeKind.HONEYPOT) { prev[nb] = c; q += nb }
        }
        if (to !in prev) return from
        var c = to
        while (prev[c] != from) c = prev[c]!!
        return c
    }

    private fun restartRun(b: Beat.Run) {
        at = b.start; hunters.clear(); hunters += b.hunters; hops = 0; restarts++
    }

    /** The player pressed "Ask the user" on the permission card showing. */
    fun ask() {
        val b = current as? Beat.Ask ?: return
        queue.removeFirst()
        queue.addFirst(Beat.Message(b.reply))
        version++
    }

    /** The hack up now (stays up while lines play over it), or null. */
    var hack: Beat.Hack? = null
        private set
    private var hackOf: String? = null
    /** Which of its jobs is up (0-based), how near the trace is to finding Jones (0..100), and whether the sub-agent is at work. */
    var hackStage = 0
        private set
    var hackTrace = 0
        private set
    var hackSent = false
        private set
    /** The puzzle of the job up now, as played so far. */
    var hackPlay: Play? = null
        private set
    /** Findings landed so far, in order. */
    val hackFindings = ArrayList<Line>()

    private fun startPlay(b: Beat.Hack) {
        val stage = b.stages.getOrNull(hackStage) ?: run { hackPlay = null; return }
        // A lattice's way-in job keeps the doors scouted in the job before.
        val carried = if (stage.puzzle is Puzzle.Lattice && (stage.puzzle as Puzzle.Lattice).wayIn >= 0) {
            b.stages.getOrNull(hackStage - 1)?.let { prev -> if (prev.puzzle is Puzzle.Lattice) lastLattice else null } ?: emptySet()
        } else emptySet()
        hackPlay = Play(stage.puzzle, carried)
    }
    private var lastLattice: Set<Int> = emptySet()

    /**
     * The player made [m] in the job up now. Solved: the sub-agent goes to work until [hackFound]. A slip: the trace
     * rises and the slip's line plays; at 100 the restart line plays and the job starts again with the trace at 0.
     */
    fun hackMove(m: Move): Outcome {
        val b = current as? Beat.Hack ?: return Outcome.Nothing
        val play = hackPlay ?: return Outcome.Nothing
        if (hackSent) return Outcome.Nothing
        return settle(b, play.move(m))
    }

    /** Time passes in the job up now (the decoys' trace walks). */
    fun hackAdvance(dt: Float): Outcome {
        val b = current as? Beat.Hack ?: return Outcome.Nothing
        val play = hackPlay ?: return Outcome.Nothing
        if (hackSent) return Outcome.Nothing
        return settle(b, play.advance(dt))
    }

    private fun settle(b: Beat.Hack, o: Outcome): Outcome {
        val stage = b.stages[hackStage]
        when (o) {
            Outcome.Nothing -> return o
            Outcome.Moved -> {}
            Outcome.Solved -> hackSent = true
            is Outcome.Slipped -> {
                hackTrace += o.slip.trace
                if (hackTrace >= 100) { restartJob(b, stage); version++; return Outcome.Caught }
                stage.slips[o.slip]?.asReversed()?.forEach { queue.addFirst(it) }
            }
            Outcome.Caught -> restartJob(b, stage)
        }
        version++
        return o
    }

    private fun restartJob(b: Beat.Hack, stage: HackStage) {
        hackTrace = 0
        startPlay(b)
        stage.restart.asReversed().forEach { queue.addFirst(it) }
    }

    /** The sub-agent at work has its answer: the finding is logged, the stage's after-beats play, the next job comes up. */
    fun hackFound() {
        val b = current as? Beat.Hack ?: return
        if (!hackSent) return
        val stage = b.stages[hackStage]
        hackFindings += stage.found
        (hackPlay?.puzzle as? Puzzle.Lattice)?.let { lastLattice = hackPlay!!.opened.toSet() }
        hackSent = false; hackStage++; hackTrace = 0
        startPlay(b)
        stage.after.asReversed().forEach { queue.addFirst(it) }
        version++
    }

    /** The talk up now ([Beat.Talk]), or null. */
    var talk: Beat.Talk? = null
        private set
    private var talkOf: String? = null
    /** What Kevin typed this turn (in the chat), or null while his next message is on its way. */
    var talkKevin: Line? = null
        private set
    /** The phrases on offer this turn (at most four); empty while Kevin types. */
    val talkOptions = ArrayList<Option>()
    /** The ender on offer this turn, if any (one of [talkOptions]). */
    var talkEnder: Option? = null
        private set
    /** The phrases on offer as a pick, so the app's answer orbs serve both; null when none are up. */
    var talkPick: Beat.Pick? = null
        private set
    /** Turns answered; seconds the talk has run (as the app last said). */
    var talkTurns = 0
        private set
    var talkElapsed = 0f
        private set
    private var bankAt = 0
    /** The bank's turn that [talkTurn] would take next with no live turn (the app types it in first). */
    val talkNext: Exchange? get() = talk?.let { it.bank[bankAt % it.bank.size] }
    private var enderAt = 0
    private var talkFromUsed = 0f

    /**
     * Kevin's next message has come: [kevin] and [replies] written live, or both null for the bank's next exchange.
     * It goes into the chat and its phrases are offered, with an ender once the soft end has passed.
     */
    fun talkTurn(kevin: Line?, replies: List<Line>?) {
        val b = current as? Beat.Talk ?: return
        if (talkKevin != null) return
        val ex = if (kevin != null && !replies.isNullOrEmpty()) Exchange(kevin, replies.take(3))
            else b.bank[bankAt++ % b.bank.size]
        talkKevin = ex.kevin
        chat += ChatEntry(ex.kevin, fromUser = true)
        talkOptions.clear(); talkEnder = null
        ex.replies.take(3).forEach { talkOptions += Option(it, Quality.GOOD) }
        offerEnder(b)
        version++
    }

    private fun offerEnder(b: Beat.Talk) {
        if (talkEnder != null || talkKevin == null || talkElapsed < b.softEndS || b.enders.isEmpty()) {
            talkPick = talkOptions.takeIf { it.isNotEmpty() }?.let { if (talkPick?.options == it) talkPick else Beat.Pick(b.id, it.toList(), Quality.GOOD) }
            return
        }
        val e = Option(b.enders[enderAt++ % b.enders.size], Quality.GOOD)
        talkEnder = e
        talkOptions += e
        talkPick = Beat.Pick(b.id, talkOptions.toList(), Quality.GOOD)
        version++
    }

    /** The player answered with [option]. It goes into the chat; an ender closes the talk. Returns true if it was on offer. */
    private fun talkReply(option: Option): Boolean {
        current as? Beat.Talk ?: return false
        if (talkKevin == null || talkOptions.none { it === option }) return false
        chat += ChatEntry(option.line, fromUser = false)
        talkTurns++
        val ending = option === talkEnder
        talkKevin = null; talkOptions.clear(); talkEnder = null; talkPick = null
        version++
        if (ending) endTalk(null)
        return true
    }

    /** The talk has run [elapsedS] seconds (not counting pauses): the meter creeps, an ender comes, time runs out. */
    fun talkClock(elapsedS: Float) {
        val b = current as? Beat.Talk ?: return
        talkElapsed = elapsedS
        b.usageTo?.let { to -> used = talkFromUsed + (to - talkFromUsed) * (elapsedS / b.hardEndS).coerceIn(0f, 1f) }
        if (elapsedS >= b.hardEndS) { endTalk(b.timeUp); return }
        offerEnder(b)
    }

    private fun endTalk(timeUp: Line?) {
        queue.removeFirst()
        talkOf = null; talk = null; talkKevin = null; talkOptions.clear(); talkEnder = null; talkPick = null
        timeUp?.let { queue.addFirst(Beat.Message(it)) }
        version++
    }

    /** Applies instant beats at the head of the queue, and loads or empties the belt. */
    private fun settle() {
        while (true) {
            when (val b = queue.firstOrNull()) {
                is Beat.Show -> look = b.look
                is Beat.Stage -> {
                    if (prop != b.prop) { prop = b.prop; version++ }
                    // Held: it is the beat playing until the app has let it run (done()).
                    if (b.hold > 0f) return
                }
                is Beat.Usage -> used = b.used
                is Beat.Grant -> tools += b.tool
                is Beat.If -> {
                    queue.removeFirst()
                    (if (b.mark in marks) b.then else b.otherwise).asReversed().forEach { queue.addFirst(it) }
                    version++
                    continue
                }
                is Beat.Place -> {
                    if (boardOf != b.id) { boardOf = b.id; board = b; placed.clear() }
                    if (b.pieces.any { it.slot != null && it.id !in placed }) return
                    boardOf = null; board = null
                }
                is Beat.Talk -> {
                    if (talkOf != b.id) {
                        talkOf = b.id; talk = b; talkKevin = null; talkOptions.clear(); talkEnder = null; talkPick = null
                        talkTurns = 0; talkElapsed = 0f; bankAt = 0; enderAt = 0; talkFromUsed = used
                    }
                    return
                }
                is Beat.Run -> {
                    if (runOf != b.id) { runOf = b.id; run = b; restarts = -1; restartRun(b) }
                    return
                }
                is Beat.Hack -> {
                    if (hackOf != b.id) { hackOf = b.id; hack = b; hackStage = 0; hackTrace = 0; hackSent = false; hackFindings.clear(); lastLattice = emptySet(); startPlay(b) }
                    val stage = b.stages.getOrNull(hackStage)
                    if (stage != null) {
                        if (!hackSent && introduced.add("${b.id}#$hackStage") && stage.before.isNotEmpty()) {
                            stage.before.asReversed().forEach { queue.addFirst(it) }
                            version++
                            continue
                        }
                        return
                    }
                    hackOf = null; hack = null; hackPlay = null
                }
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

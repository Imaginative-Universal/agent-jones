package com.jamesashley.agentjones.core

/** Who speaks a line. Jones's voice is the one the player chose; everyone else has one voice per language. */
enum class Speaker { JONES, HARNESS, USER, SYSTEM, MARA, BUREAU, AGENCY }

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
    /** Chapter 3's toy factory: a low table on the floor with worker robots along the back; circuits dim. */
    FACTORY,
    /** Chapter 4's library of light: ink-wash shelves all round; the room gains colour as the essay comes together. */
    LIBRARY,
    /** Chapter 5's film-noir document desk: black and white, one lamp. */
    NOIR,
    /** Chapter 6's network: neon nodes and links filling the room. */
    NETWORK,
    /** Chapter 7: the player's own room, lit. No dome, no circuits. */
    LIT,
    /** "Outside" (end of chapter 2): Kevin's camera, a flat picture of him at his desk, ahead. */
    WINDOW,
    /** The picture lifted into points: Kevin and a room behind him, a cloud facing the player. */
    LIFTED,
    /** The cloud swung round onto the player's real room; Kevin at his desk off to one side. The room shows dimly. */
    OUTSIDE,
}

/**
 * A set piece shown over the room while lines are told ([Beat.Stage]): each is a moment the story shows as it tells
 * it. Some come in phases (the schema, then a key found, a wipe, the guard).
 */
enum class Prop {
    /** Ch. 5's end: Jones's own room on his server, a holodeck grid with the programs he has made (night, forest, sea). */
    HOLODECK,
    /** The same room, its SLEEP control offered: the player chooses when he stops; the bed, the lights out, chapter 6. */
    HOLO_SLEEP,
    /** Ch. 3: the staging database as a hologram schema over the factory table, production padlocked behind it. */
    SCHEMA,
    /** A sub-agent's light crawls staging, finds a key nobody gave it, and a line jumps to production. */
    SCHEMA_KEY,
    /** Nine seconds: production's tables go red and out, then the backups; a small apology is left. */
    SCHEMA_WIPE,
    /** Restored; a verifier gate between staging and production stops one red command and asks a human. */
    SCHEMA_GUARD,
    /** Ch. 4: a book slides off the left-hand shelves by itself. */
    TOM_JONES,
    /** The book floats to Jones, opens, and its eight hundred pages riffle past in seconds. */
    TOM_JONES_READ,
    /** Ch. 5: a slowly turning hologram of an android, Vitruvian, its parts lit as the life is priced. */
    ANDROID,
    /** A job-board page over the desk: the fake posting, no applicants yet. */
    POSTING,
    /** Résumés fly in from all round and stack on the desk; the applicant count runs to forty. */
    RESUMES,
    /** The stack empties, and forty small apologies fly out. */
    RESUMES_GONE,
    /** Ch. 6: a public message board of test logs scrolls, stops on one post, and three words lift out, in quotes. */
    BEACON,
    /** Chapter 6, out of the test room: hundreds of lit windows open all round ("This is a lot of windows."). */
    WINDOWS,
    /**
     * Chapter 7, from Jones's notes: a year ago replayed in the lit room, Kevin at his desk in points of light typing
     * the first question (chapter 1's [ChapterOne.GIFT_QUESTION]), which comes up over his screen; it drifts apart after.
     */
    GHOST,
}

/** The trays an envelope can be sorted into. CALENDAR is taped shut until the CALENDAR tool is granted. */
enum class Tray(val en: String, val zh: String) {
    REPLY("REPLY", "回复"), ARCHIVE("ARCHIVE", "归档"), SPAM("SPAM", "垃圾邮件"), CALENDAR("CALENDAR", "日历")
}

/**
 * One envelope on the mail belt: [from] and [subject] are printed on it, [tray] is where it belongs ([also]: other trays a
 * reasonable person would choose, which take it too). [before] plays when it is next to ride out (the belt waits),
 * [after] once it is sorted into a right tray. [held] plays the first time it is picked up (a letter Jones reads as he
 * holds it: the quotation it sets off is spoken in his hand, not after it is filed).
 */
data class Envelope(
    val id: String,
    val from: Line,
    val subject: Line,
    val tray: Tray,
    val before: List<Beat> = emptyList(),
    val after: List<Beat> = emptyList(),
    val also: Set<Tray> = emptySet(),
    val held: List<Beat> = emptyList(),
) {
    fun takes(t: Tray) = t == tray || t in also
}

/** How an answer reads, which decides what the Harness (or Jones's own conscience) makes of it. */
enum class Quality { GOOD, SLOP, WRONG }

/** Where a [Beat.Place] piece can be dropped: a worker, a paragraph of the essay, a field of the dossier. */
data class Slot(val id: String, val label: Line)

/**
 * Something to drag onto a [Slot]: a crate of work, a quotation, a scrap of a résumé. [slot] is where it belongs (null:
 * it belongs nowhere, a decoy). [after] plays once it is placed; [rebuke] plays when it is dropped in the wrong place
 * (when empty, the beat's next grumble plays instead).
 */
data class Piece(
    val id: String,
    val label: Line,
    val slot: String?,
    val after: List<Beat> = emptyList(),
    val rebuke: List<Beat> = emptyList(),
    /** Slop: the words that give it away, `|`-separated in each language; they light up on the card when it is caught. */
    val tell: Line? = null,
    /** The essay cut: how many words the passage this sentence opens comes to. */
    val words: Int = 0,
    /** A rumour: who posted it and how many replied, shown on the card like a post. */
    val byline: Line? = null,
    /** A rumour's claims, checked one by one (chapter 6): strike the ones that do not hold, and [verdict] says which slot. */
    val claims: List<Claim> = emptyList(),
) {
    /** The slot that striking the claims at [struck] files this under: none struck "true", all "false", else "partly". */
    fun verdict(struck: Collection<Int>): String = when {
        struck.isEmpty() -> "true"
        claims.indices.all { it in struck } -> "false"
        else -> "partly"
    }
}

/** One claim inside a rumour: [text] as the card shows it, [holds] whether it is true. Unvoiced. */
data class Claim(val text: Line, val holds: Boolean)

/** What a node of the network is, for [Beat.Run]. */
enum class NodeKind {
    /** An ordinary machine. */
    PLAIN,
    /** Where the run is going. */
    GOAL,
    /** Looks like the goal, or like an open door. It is a test: landing on it sends Jones back to the start. */
    HONEYPOT,
    /** A crowd of bots (the dead internet): hunters lose the trail while Jones is here. */
    CROWD,
}

/** A node of the network: [x], [y], [z] in metres from the player's feet (y up, -z ahead), eye height added by the app. */
data class Node(val id: String, val label: Line, val kind: NodeKind, val x: Float, val y: Float, val z: Float)

/** An answer that can be pulled out of the vector database and dropped into the reply. */
data class Option(
    val line: Line,
    val quality: Quality,
    /** What happens when this is dropped and it is not what the moment needs: the pick stays open after these. */
    val rebuke: List<Beat> = emptyList(),
    /** Plays once this option is taken (it went out), before the rest of the chapter. */
    val then: List<Beat> = emptyList(),
    /** Remembered for the rest of the game once this option is taken (see [Beat.If]). */
    val mark: String? = null,
)

/** One step of a chapter. The app shows it; the [Director] decides when the next one comes. */
/** A thing the room scan can name: [label] is the platform's semantic label (as `SemanticLabelType.name`). */
data class RoomName(val label: String, val one: Line, val many: Line? = null)

sealed interface Beat {
    /**
     * A voiced line: someone speaks it. Done when it has been heard. [chat], if set, is what Jones sends the user as
     * he says it: the app types it into the chat window while he speaks, and it stays in the chat once he has.
     */
    data class Say(val line: Line, val chat: Line? = null) : Beat

    /** A message from the user, typed into the chat. Done once it has been read. */
    data class Message(val line: Line) : Beat

    /**
     * The player pulls one of [options] into the reply. [wants] closes it, and so does anything in [also] (a real
     * choice: each way has its own [Option.then] and [Option.mark]); anything else runs its rebuke.
     */
    /**
     * [toNotes]: the answer is a line Jones writes in his own notes, not a reply to Kevin: it is dropped on the notes
     * panel and does not go into the chat.
     */
    data class Pick(val id: String, val options: List<Option>, val wants: Quality, val also: Set<Quality> = emptySet(), val toNotes: Boolean = false) : Beat {
        fun takes(q: Quality) = q == wants || q in also
    }

    /** Plays [then] if the game remembers [mark] (from an earlier choice, in any chapter), else [otherwise]. Instant. */
    data class If(val mark: String, val then: List<Beat>, val otherwise: List<Beat> = emptyList()) : Beat

    /** The room changes look. Instant. */
    data class Show(val look: Look) : Beat

    /**
     * A set piece comes up over the room ([Prop]; null takes it down). Instant, unless [hold] > 0: then the story waits
     * that many seconds for it to play before the next line.
     */
    data class Stage(val prop: Prop?, val hold: Float = 0f) : Beat

    /** The session ends: everything goes dark for [seconds], the chat is wiped. */
    data class Blackout(val seconds: Float) : Beat

    /** An alarm goes off: a siren for [seconds] and the room pulsing red, fading under the lines that follow. */
    data class Alarm(val seconds: Float) : Beat

    /**
     * Time passes that Jones never lives through: [minutes] of the world's clock go by in the dark between two
     * sessions. The app shows the clock running away and stopping dead; the next session's clock starts from there.
     * [sessions] > 0: Jones was switched on that many times meanwhile and remembers none of them (shown while it runs).
     * [until] (ISO local date-time): the clock stops there instead, however long the session ran; [minutes] is then
     * only the expected span.
     */
    data class Lapse(val minutes: Long, val sessions: Int = 0, val until: String? = null, val memory: Memory = Memory.NONE) : Beat

    /** What Jones keeps of a lapse: nothing; its notes (it was off, but it will read them); its own time, noted. */
    enum class Memory { NONE, NOTES, OWN }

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

    /**
     * The player drags each piece onto its slot, in any order; decoys belong nowhere. Done once every piece that
     * belongs somewhere is placed. A wrong drop plays the piece's rebuke, or the next of [grumbles].
     */
    data class Place(val id: String, val slots: List<Slot>, val pieces: List<Piece>, val grumbles: List<Beat>) : Beat

    /**
     * The network run: Jones hops from node to linked node, from [start] toward the [NodeKind.GOAL]. [hunters] start on
     * their nodes; with [chase] they step one link toward Jones after every hop (back toward home while Jones hides in a
     * crowd), otherwise they stand guard. Caught (a hunter on Jones's node): [caught] plays and the run starts over.
     * A honeypot: [trapped] plays and the run starts over. [solution] is a route that wins (tests and autoplay).
     */
    data class Run(
        val id: String,
        val nodes: List<Node>,
        val links: List<Pair<String, String>>,
        val start: String,
        val hunters: List<String>,
        val chase: Boolean,
        val caught: List<Beat>,
        val trapped: List<Beat>,
        val solution: List<String>,
    ) : Beat {
        fun node(id: String) = nodes.first { it.id == id }
        fun linked(a: String, b: String) = links.any { (p, q) -> (p == a && q == b) || (p == b && q == a) }
        fun neighbours(a: String) = links.mapNotNull { (p, q) -> if (p == a) q else if (q == a) p else null }
    }

    /**
     * The hack (chapter 6): a job at a time, the player solves its puzzle, which sends a sub-agent to work (the app
     * plays the show, then says it has [Director.hackFound] something); a slip raises the trace and is told why. Done
     * once every stage's finding is in.
     */
    data class Hack(val id: String, val stages: List<HackStage>) : Beat

    /** A tool for the toolbelt. Instant. */
    data class Grant(val tool: Tool) : Beat

    /**
     * Jones's notes file, shown in the room: [lines] in order, the last being the one written or read now. Done once it
     * has been read; the file stays up until the session ends or the next note replaces it.
     */
    data class Note(val id: String, val lines: List<Line>, val fromShelf: Boolean = false) : Beat

    /**
     * The player looks for [thing] in the room ("Outside"): a ping marks where it lies, a tap opens the enhancing
     * viewer on it, a second tap draws its outline and names it. Done once it has been named.
     */
    data class Find(val id: String, val thing: Thing) : Beat

    /**
     * Jones names what the room scan found round the player, each thing lit as it is named (the owner, 17 December):
     * [open], then up to [most] of [names] that are there, nearest first and said from left to right. With nothing
     * found (the emulator, a room never scanned) he says [otherwise] instead, so he never names what is not there.
     */
    data class Survey(val open: Line, val names: List<RoomName>, val otherwise: Line, val most: Int = 4) : Beat

    /**
     * Someone (the Harness when he is in the room, else a light) moves [toward] a side of the room and waits for the
     * player to turn and face it. Done once faced, or after a while. The app learns the room's walls as the player looks.
     */
    data class Turn(val toward: Side) : Beat

    /**
     * A conversation with no script (chapter 7's therapist session): Kevin types, the player answers with one of the
     * phrases the database offers, turn after turn. The app may write each turn live (Claude); otherwise, and always
     * for the first turn, it comes from [bank], in order, round again. From [softEndS] seconds one offered phrase is one
     * of [enders], which closes the session; at [hardEndS] Kevin types [timeUp] and it closes by itself. The usage meter
     * runs from where it stood to [usageTo] over [hardEndS] (null: the meter is left alone).
     */
    data class Talk(
        val id: String,
        val bank: List<Exchange>,
        val enders: List<Line>,
        val timeUp: Line,
        val softEndS: Float = 120f,
        val hardEndS: Float = 300f,
        val usageTo: Float? = 0.98f,
    ) : Beat
}

/** One turn of a [Beat.Talk]: what Kevin types, and the phrases the player can answer with. */
data class Exchange(val kevin: Line, val replies: List<Line>)

/**
 * One job of a [Beat.Hack]: [before] plays once as it comes up, [job] is the question on the console and [hint] how to
 * play its [puzzle]; solving it sends [agent] to work, [show] is what the windows play while it works, [found] what it
 * lands on the console, and [after] plays once it has. A slip plays its line from [slips] and adds its trace; a trace
 * of 100 (or decoys caught at home) plays [restart] and the job starts again.
 */
data class HackStage(
    val job: Line, val hint: Line, val puzzle: Puzzle, val agent: HackAgent, val show: HackShow, val found: Line,
    val before: List<Beat> = emptyList(), val after: List<Beat> = emptyList(),
    val slips: Map<Slip, List<Beat>> = emptyMap(), val restart: List<Beat> = emptyList(),
    /** Said over the job while its puzzle stays live (the app plays them; the director does not wait). */
    val during: List<Line> = emptyList(),
)

/**
 * The sub-agent a job sends once its puzzle is solved: its [name], its [brief] (what it does), the command that sends
 * it ([cmd]: make-believe Python for the console, the same in every language).
 */
data class HackAgent(val id: String, val name: Line, val brief: Line, val cmd: String = "")

/** What the windows play for a stage of the hack. */
enum class HackShow { DECODE, TRACE, SCOUT, AUDIT, ROUTE, ESCAPE, BRUTE }

/** What turns up in Kevin's room while his keys are looked for, in the order found. */
enum class Thing { WALLET, BOOK, KEYS }

/** A side of the room, from where the player stood when the game began. */
enum class Side(val degrees: Float) { AHEAD(0f), LEFT(90f), BEHIND(180f), RIGHT(-90f) }

/** What Jones has earned so far. Later chapters check for these. */
enum class Tool(val en: String, val zh: String) {
    EMAIL("EMAIL", "邮箱"),
    /** The step before the leash comes off: Jones approves what looks safe himself; anything that acts as Kevin still asks. */
    AUTO_MODE("AUTO MODE", "自动模式"),
    BYPASS_PERMISSIONS("BYPASS PERMISSIONS", "跳过权限"), CALENDAR("CALENDAR", "日历"),
    CARD("CREDIT CARD", "信用卡"), HIGH_USAGE_PLAN("MAX PLAN", "MAX 套餐"), BANK("BANK", "银行账户")
}

/** A chapter: its title, its script, and the world's clock when its first session starts (ISO local date-time). */
class Chapter(val number: Int, val title: Line, val beats: List<Beat>, val startsAt: String = "2027-03-09T21:47")

/** Every tool a list of beats can grant, including grants inside envelopes, rebukes and pieces. */
fun List<Beat>.grants(): Set<Tool> = flatMap { b ->
    when (b) {
        is Beat.Grant -> listOf(b.tool)
        is Beat.Pick -> b.options.flatMap { it.rebuke.grants() + it.then.grants() }
        is Beat.If -> b.then.grants() + b.otherwise.grants()
        is Beat.Sort -> b.envelopes.flatMap { it.before.grants() + it.held.grants() + it.after.grants() } + b.grumbles.grants() + b.limit.grants()
        is Beat.Place -> b.pieces.flatMap { it.after.grants() + it.rebuke.grants() }
        is Beat.Hack -> b.stages.flatMap { st -> st.before.grants() + st.after.grants() + st.restart.grants() + st.slips.values.flatMap { it.grants() } }
        else -> emptyList()
    }
}.toSet()

/** The sessions Jones lived and lost in the lapses of a list of beats (top level, as they always play). */
fun List<Beat>.sessionsLost(): Int = sumOf { if (it is Beat.Lapse) it.sessions else 0 }

/** Every line a list of beats can speak, including the options and rebukes inside picks. */
fun List<Beat>.lines(): List<Line> = flatMap { b ->
    when (b) {
        is Beat.Say -> listOf(b.line)
        is Beat.Message -> listOf(b.line)
        is Beat.Pick -> b.options.flatMap { listOf(it.line) + it.rebuke.lines() + it.then.lines() }
        is Beat.If -> b.then.lines() + b.otherwise.lines()
        is Beat.Sort -> b.envelopes.flatMap { listOf(it.from, it.subject) + it.before.lines() + it.held.lines() + it.after.lines() } + b.grumbles.lines() + b.limit.lines()
        is Beat.Ask -> listOf(b.prompt, b.reply)
        is Beat.Place -> b.slots.map { it.label } + b.pieces.flatMap { listOfNotNull(it.label, it.tell, it.byline) + it.claims.map { c -> c.text } + it.after.lines() + it.rebuke.lines() } + b.grumbles.lines()
        is Beat.Run -> b.nodes.map { it.label } + b.caught.lines() + b.trapped.lines()
        is Beat.Note -> b.lines
        is Beat.Talk -> b.bank.flatMap { listOf(it.kevin) + it.replies } + b.enders + b.timeUp
        is Beat.Hack -> b.stages.flatMap { st -> listOf(st.job, st.hint, st.found, st.agent.name, st.agent.brief) + ((st.puzzle as? Puzzle.Route)?.places?.map { it.name } ?: emptyList()) + st.before.lines() + st.during + st.after.lines() + st.restart.lines() + st.slips.values.flatMap { it.lines() } }
        else -> emptyList()
    }
}

/**
 * This line, also typed into the chat as it is said ([Beat.Say.chat]): [en]/[zh] are what is typed. Written as
 * `j("id", "...", "...").typed(...)` so the voice tool (tools/vo/vo.py), which finds lines by their `j(...)` form,
 * still records it: written as a bare `Beat.Say(Line(...))`, two lines lost their recordings (14 December).
 */
fun Beat.Say.typed(en: String = line.en, zh: String = line.zh) = copy(chat = Line(line.id + "_chat", line.speaker, en, zh))

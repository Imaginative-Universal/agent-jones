package com.jamesashley.agentjones

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.jamesashley.agentjones.core.Beat
import com.jamesashley.agentjones.core.Chapter
import com.jamesashley.agentjones.core.Chapters
import com.jamesashley.agentjones.core.Clock
import com.jamesashley.agentjones.core.Director
import com.jamesashley.agentjones.core.Line
import com.jamesashley.agentjones.core.Look
import com.jamesashley.agentjones.core.Option
import com.jamesashley.agentjones.core.Pacing
import com.jamesashley.agentjones.core.Speaker
import com.jamesashley.agentjones.core.Ui
import com.jamesashley.agentjones.core.Envelope
import com.jamesashley.agentjones.core.Piece
import com.jamesashley.agentjones.core.grants
import com.jamesashley.agentjones.core.sessionsLost
import com.jamesashley.agentjones.core.Tray
import com.pico.spatial.core.math.Vector3
import java.time.LocalDateTime
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The player's reading speed: how long read-only text waits, as a share of the normal time. */
enum class Reading(val factor: Float, val ui: Ui) {
    RELAXED(1.35f, Ui.READ_RELAXED), NORMAL(1f, Ui.READ_NORMAL), FAST(0.65f, Ui.READ_FAST), FASTEST(0.45f, Ui.READ_FASTEST)
}

/** The lapse between two sessions as it is being shown: the clock running from [from] toward [to]. */
data class LapseView(val from: LocalDateTime, val shown: LocalDateTime, val minutes: Long, val landed: Boolean, val sessions: Int = 0, val sessionsTotal: Int = 0,
    /** Sessions lost in every lapse before this one (earlier chapters too): the count carries on from here. */
    val sessionsBefore: Int = 0,
    val memory: Beat.Memory = Beat.Memory.NONE)

/** How a tag panel looks: a crate's label, a station sign, a quotation card, a scrap of paper, a node's name... */
enum class TagStyle {
    CRATE, SIGN, QUOTE, SCRAP, RUMOUR, BIN, NODE, NODE_GOLD, NODE_CROWD,
    /** A line of the toast (ch. 1's slop board): typed paper. Caught as slop it melts ([TagView.melt]). */
    PAGE,
    /** A rumour as a post (ch. 6): handle and replies over it ([TagView.byline]), stamped when sorted. */
    POST,
    /** A passage of the essay (ch. 4's cut): its word count under it, struck through when cut. */
    PASSAGE,
}

/**
 * What a tag panel shows. [hot]: it is over a slot that will take it (let go now), or it is a node in reach; [warn]:
 * refused, or a hunter is there; [looked]: the eyes are on it.
 */
data class TagView(val text: String, val style: TagStyle, val hot: Boolean = false, val warn: Boolean = false, val looked: Boolean = false,
    /** Words in [text] that give it away, lit red once [melt] starts. */
    val tells: List<String> = emptyList(),
    /** Slop caught: 0 none, to 0.35 its tells light, then it greys and runs down to nothing at 1. */
    val melt: Float = 0f,
    /** A sorted card: kept and pinned up, crisp, with a green edge. */
    val pinned: Boolean = false,
    /** A rubber stamp across it (the slot's name), once sorted. */
    val stamp: String? = null,
    /** A post's handle and reply count. */
    val byline: String? = null,
    /** A passage's word count (0: none shown). */
    val words: Int = 0,
    /** Cut: the sentence struck through. */
    val struck: Boolean = false,
    /** Fading out as it falls away (1 solid). */
    val alpha: Float = 1f)

/** The steps of finding one thing in Kevin's room ([Game.findStage]). */
enum class FindStage { PING, ZOOM, READY, EXTRACT }

/** Where the player is: the title, a chapter, or past the last chapter in this build. */
enum class Screen { TITLE, PLAYING, CREDITS, END }

/**
 * The game's state, as Compose state so every panel redraws on its own, and the loop that plays the script.
 * Settings and progress live in one SharedPreferences file; [restart] wipes progress but keeps the language and voice.
 */
object Game {
    const val TAG = "AgentJones"
    private lateinit var prefs: SharedPreferences
    private lateinit var voice: Voice
    private lateinit var sfx: Sfx
    /** A sound for the "Outside" scene (lift, swing, land). */
    fun outsideSound(cue: String, volume: Float = 0.6f, pan: Float = 0f, rate: Float = 1f) { if (::sfx.isInitialized) sfx.outside(cue, volume, pan, rate) }
    /** The ping's sound as a file, for a spatial source. */
    val pingFile: String? get() = if (::sfx.isInitialized) sfx.pingFile else null
    private lateinit var music: Music

    var chinese by mutableStateOf(false)
        private set
    /** Which of the two Jones voices the player chose: "a" or "b". */
    var voiceId by mutableStateOf("a")
        private set
    /**
     * How long text that is read rather than heard stays up: Kevin's messages, unvoiced lines, the notes, the lapse
     * clock's last figure, the chapter card. A player who reads fast picks a shorter wait. Voiced lines are not
     * affected: they last as long as the voice.
     */
    var reading by mutableStateOf(Reading.NORMAL)
        private set
    var screen by mutableStateOf(Screen.TITLE)
        private set
    var chapterIndex by mutableIntStateOf(0)
        private set
    /** Bumped by [restart]; Main.kt keys the whole scene on it. */
    var generation by mutableIntStateOf(0)
        private set
    /** How far the scene's build has got at launch (the boot log's lines shown); -1 once the title is up. */
    var introStep by mutableIntStateOf(0)
    /** Scanned walls the circuits are drawn on: 0 none found yet, -1 the room scan is not allowed. */
    var walls by mutableIntStateOf(0)

    var director: Director? = null
        private set
    /** Bumped whenever the director's state changes, so panels reading it redraw. */
    var tick by mutableIntStateOf(0)
        private set
    /** The line being spoken now, for the caption. */
    var caption by mutableStateOf<Line?>(null)
        private set
    /** The user message being typed into the chat now. */
    var typing by mutableStateOf<Line?>(null)
    /** What Jones is typing into the chat as he says it, and how long after the line starts he begins (ms). */
    var sending by mutableStateOf<Line?>(null)
    var sendingAfter = 0L
        private set
    /** True while a session is ended: the room is black and the panels are gone. */
    var blackout by mutableStateOf(false)
        private set
    /** The Harness has spoken this session, so its figure is in the room (until the session ends). */
    var harnessHere by mutableStateOf(false)
        private set
    /** Mara-7 has spoken this chapter, so her figure is in the room. */
    var maraHere by mutableStateOf(false)
        private set
    /** The menu is open: the script, the voice and the game's input wait. */
    var paused by mutableStateOf(false)
    /** The pause menu is up (it pauses too). [paused] without it is the pause button: everything held, nothing over it. */
    var menuOpen by mutableStateOf(false)
        private set
    /** Set by [jumpTo]: the rebuilt scene starts the chapter at once instead of showing the title. */
    var autoBegin = false
    private var skipping = false
    /** The chapter's title card, shown in the dark as it begins, or null. */
    var card by mutableStateOf<Line?>(null)
        private set
    /** The lapse being shown in the dark between two sessions, or null. */
    var lapse by mutableStateOf<LapseView?>(null)
        private set
    /** The world's clock: [clockBase] when the session's clock started, at [clockSince] (System.nanoTime). */
    private var clockBase: LocalDateTime = LocalDateTime.of(2027, 3, 9, 21, 47)
    private var clockSince = System.nanoTime()
    fun now(): LocalDateTime = clockBase.plusNanos(System.nanoTime() - clockSince)

    /** How hard the Harness is speaking now, 0..1: its voice's loudness, or a made-up murmur when the line has no file. */
    fun harnessLevel(): Float = level(Speaker.HARNESS)

    /** How hard [who] is speaking now, 0..1: the voice's loudness, or a made-up murmur when the line has no file. */
    fun level(who: Speaker): Float {
        if (caption?.speaker != who) return 0f
        voice.level()?.let { return it }
        val t = System.nanoTime() / 1e9f
        return (0.45f + 0.3f * sin(t * 17f) * sin(t * 5.3f) + 0.2f * sin(t * 31f)).coerceIn(0f, 1f)
    }

    /** The tag panels' contents (null: hidden). The board and the network write them each frame. */
    val tags = mutableStateListOf<TagView?>().apply { repeat(TAGS) { add(null) } }
    fun setTag(i: Int, v: TagView?) { if (i in tags.indices && tags[i] != v) tags[i] = v }

    /** 0..1 of the free plan, eased toward the director's figure. */
    var usage by mutableFloatStateOf(0f)

    /** Testing "Outside" (an `outside` file beside `autoplay`): chapter 2 is the scene on its own. */
    private var outsideOnly = false
    val chapter: Chapter? get() = if (outsideOnly && chapterIndex == 1) com.jamesashley.agentjones.core.ChapterTwoOutside.alone else Chapters.all.getOrNull(chapterIndex)
    val look: Look get() = director?.look ?: Look.DARK
    /** A set piece's running count (résumés in, pages read), written by [com.jamesashley.agentjones.scene.Exhibit]. */
    var exhibitCount by mutableIntStateOf(0)
    /** Seconds the set piece up now has been up, written each frame by the Exhibit. */
    var exhibitT by mutableFloatStateOf(0f)
    /** The essay's word count as shown, rolling toward the real figure (ch. 4's cut). */
    var wordsShown by mutableIntStateOf(0)
    /** The words of the card being carried on the cut board (0: none), to preview the count. */
    var carryWords by mutableIntStateOf(0)
    /** The set piece up now ([Beat.Stage]), or null. */
    val prop: com.jamesashley.agentjones.core.Prop? get() = director?.prop
    /** The answers up now: a pick's, or the phrases of the therapist session's turn ([Beat.Talk]). */
    val pick: Beat.Pick? get() = director?.let { it.current as? Beat.Pick ?: it.talkPick }
    /** The therapist session (chapter 1) is the beat playing: the chat reads as the old program's terminal. */
    val talking: Boolean get() = director?.current is Beat.Talk
    /** The permission card showing, or null. */
    val asking: Beat.Ask? get() = director?.current as? Beat.Ask
    /** The belt runs: a sort is the beat playing. */
    val sorting: Boolean get() = director?.current is Beat.Sort
    /** The envelope at the head of the belt (shown while the desk is up, even while a line plays over it). */
    val envelope: Envelope? get() = director?.belt?.firstOrNull()
    /** The board up now (crates, quotations, scraps), even while a line plays over it. */
    val board: Beat.Place? get() = director?.board
    /** The board takes drops: it is the beat playing. */
    val placing: Boolean get() = director?.current is Beat.Place
    /** Jones's notes file showing now (while it is being read, and after, until the session ends), or null. */
    /** The question open is a line for Jones's own notes ([Beat.Pick.toNotes]): it is dropped on the notes panel. */
    /** A carried answer is over the drop slot now (set by the room each frame): the drop box lights. */
    var dropNear = false
    val pickToNotes: Boolean get() {
        val d = director ?: return false
        // Open, or about to be (the database is up for it, or a rebuke is playing in front of it).
        return d.nextPick?.toNotes == true && (d.current is Beat.Pick || look == com.jamesashley.agentjones.core.Look.CLOUD)
    }
    val note: Beat.Note? get() = (director?.current as? Beat.Note)?.takeIf { it.lines.isNotEmpty() } ?: director?.note
    /** The slot a carried board piece is over (it lights, so the player knows to let go), or null. */
    var hoverSlot by mutableStateOf<String?>(null)
    /** The side of the room the Harness (or a light) has gone to, waiting to be looked at; null: none. */
    var turning by mutableStateOf<com.jamesashley.agentjones.core.Side?>(null)
        private set
    /** Set by the scene: the player has turned to face [turning]. */
    @Volatile var turnFaced = false
    /**
     * What the player is looking for in the room ([Beat.Find]), or null. The scene ([com.jamesashley.agentjones.scene.Outside])
     * runs the search and reports back: [findStage] as it goes, [found] at the end.
     */
    var finding by mutableStateOf<com.jamesashley.agentjones.core.Thing?>(null)
        private set
    /** PING: a ping marks it. ZOOM: the viewer is pulling in. READY: waiting for the tap. EXTRACT: outline and text. */
    var findStage by mutableStateOf(FindStage.PING)
    /** The viewer's read-out: its last commands, and how much of the analysis has been typed (characters). */
    var enhanceLog by mutableStateOf(listOf<String>())
    var enhanceTyped by mutableIntStateOf(0)
    @Volatile var found = false
    /** Set to tap for the player (autoplay); the scene takes it. */
    @Volatile var findTap = false
    /** The hack up now (chapter 6), even while a line plays over it; [hacking]: it is the beat playing, so a sub-agent can be sent. */
    val hack: Beat.Hack? get() = director?.hack
    val hacking: Boolean get() = director?.current is Beat.Hack
    val hackStage: Int get() = director?.hackStage ?: 0
    val hackTrace: Int get() = director?.hackTrace ?: 0
    /** The right sub-agent is at work: the windows play. [hackMs] how long it has been at it; [hackTick] the same in tenths, for the panels. */
    val hackWorking: Boolean get() = director?.hackSent == true
    @Volatile var hackMs = 0L
        private set
    var hackTick by mutableIntStateOf(0)
        private set
    /** The command of the sub-agent at work (make-believe Python, shown on the console), or null. */
    var hackCmd by mutableStateOf<String?>(null)
        private set
    /** The trace's walk home in the decoy job, in tenths of a second left, or -1 when no job runs against it. */
    var hackLeft by mutableIntStateOf(-1)
        private set
    /** The last slip (its name; the console and a red window show it), and when. */
    var hackRefused by mutableStateOf<String?>(null)
        private set
    @Volatile var hackRefusedAt = 0L
        private set
    /** The puzzle of the job up now, as played so far (read by the 3D puzzle each frame). */
    val hackPlay: com.jamesashley.agentjones.core.Play? get() = director?.hackPlay
    /** Bumped on every move that lands, so the 3D puzzle knows to redraw. */
    @Volatile var hackMoves = 0
        private set

    /** The player made a move in the hack's puzzle. */
    fun hackMove(m: com.jamesashley.agentjones.core.Move) {
        val d = director ?: return
        val b = d.current as? Beat.Hack ?: return
        if (paused || d.hackSent) return
        settleHack(d, b, d.hackMove(m), m.toString())
    }

    private fun settleHack(d: com.jamesashley.agentjones.core.Director, b: Beat.Hack, o: com.jamesashley.agentjones.core.Outcome, what: String) {
        val stage = b.stages.getOrNull(d.hackStage)
        when (o) {
            com.jamesashley.agentjones.core.Outcome.Nothing -> return
            com.jamesashley.agentjones.core.Outcome.Moved ->
                // A password letter locked in (owner, 18 Dec): a low thunk under a bright chime, unlike the found ping.
                if (d.hackPlay?.puzzle is com.jamesashley.agentjones.core.Puzzle.Brute) { sfx.outside("land", 0.45f, 0f, 1.7f); sfx.outside("match", 0.4f, 0f, 1.5f) }
                else sfx.outside("step", 0.3f, 0f, 1.3f)
            com.jamesashley.agentjones.core.Outcome.Solved -> {
                hackCmd = stage?.agent?.cmd; hackMs = 0; hackTick = 0; hackRefused = null
                sfx.outside("hk_send", 0.6f)
            }
            is com.jamesashley.agentjones.core.Outcome.Slipped -> {
                hackRefused = o.slip.name; hackRefusedAt = System.nanoTime(); sfx.outside("hk_warn", 0.6f)
            }
            com.jamesashley.agentjones.core.Outcome.Caught -> {
                hackRefused = "CAUGHT"; hackRefusedAt = System.nanoTime(); sfx.outside("miss", 0.6f)
            }
        }
        Log.i(TAG, "hack: job ${d.hackStage + 1} $what -> $o, trace ${d.hackTrace}")
        hackMoves++
        tick++
    }

    /** The network run up now, even while a line plays over it. */
    val run: Beat.Run? get() = director?.run
    val running: Boolean get() = director?.current is Beat.Run

    private var loop: Job? = null

    fun init(context: Context) {
        // Read at start, unlike the other test files: the lab adds a panel when the screen is first composed.
        glassLab = context.getExternalFilesDir(null)?.resolve("glasslab")?.exists() == true
        prefs = context.getSharedPreferences("agentjones", Context.MODE_PRIVATE)
        voice = Voice(context.applicationContext)
        sfx = Sfx(context.applicationContext)
        music = Music(context.applicationContext)
        chinese = prefs.getString(KEY_LANG, null)?.let { it == "zh" }
            ?: (context.resources.configuration.locales[0].language == "zh")
        voiceId = prefs.getString(KEY_VOICE, "a") ?: "a"
        reading = prefs.getString(KEY_READING, null)?.let { r -> Reading.entries.firstOrNull { it.name == r } } ?: Reading.NORMAL
        chapterIndex = prefs.getInt(KEY_CHAPTER, 0)
        therapist = Therapist(BuildConfig.CLAUDE_KEY, BuildConfig.CLAUDE_WORKSPACE)
        Log.i(TAG, "game: chinese=$chinese voice=$voiceId chapter=$chapterIndex")
    }

    val hasProgress get() = chapterIndex > 0

    /** The player's remembered choices (ids from the script), saved as each chapter ends. */
    private fun marks(): Set<String> = prefs.getStringSet(KEY_MARKS, emptySet())?.toSet() ?: emptySet()

    fun setLanguage(zh: Boolean) {
        chinese = zh
        prefs.edit().putString(KEY_LANG, if (zh) "zh" else "en").apply()
    }

    fun chooseReading(r: Reading) {
        reading = r
        prefs.edit().putString(KEY_READING, r.name).apply()
        Log.i(TAG, "reading: $r")
    }

    /** [ms] of reading time, at the player's reading speed. */
    private fun read(ms: Long): Long = (ms * reading.factor).toLong()

    /** A line said on its own (no chat, no typing): its caption up while the voice plays, then [after] ms. */
    /**
     * The line of the notes lit, if not the newest ([NotePanel]). Chapter 4 (owner, 17 Dec): his name first, then
     * "The Harness is your friend" as the Harness says "You wrote me down."
     */
    @Volatile var noteLit: Int? = null

    private suspend fun speak(line: Line, after: Long = 250) {
        caption = com.jamesashley.agentjones.core.Legacy.asSpoken(line, voiceId)
        skipping = false
        voice.play(line, chinese, voiceId) ?: hold(read((Pacing.seconds(caption ?: line, chinese) * 1000).toLong()), skippable = true)
        skipping = false
        caption = null
        hold(after)
    }

    /** What the room scan has found (kinds of thing, from [com.jamesashley.agentjones.platform.Walls.things]). */
    @Volatile var roomThings: List<com.jamesashley.agentjones.platform.RoomThing> = emptyList()
    /** True once chapter 2's cloud has swung onto the real room (the survey waits for it). */
    @Volatile var outsideLanded = false
    /** Chapter 5's holodeck: SLEEP was tapped (or chosen for an unattended run), and the lights are out. */
    @Volatile var holoSleepTap = false
    @Volatile var holoAsleep = false

    /** The thing being named now ([Beat.Survey]): the scene lights it. */
    @Volatile var surveyed: com.jamesashley.agentjones.platform.RoomThing? = null

    fun setVoice(id: String) {
        val changed = id != voiceId
        voiceId = id
        prefs.edit().putString(KEY_VOICE, id).apply()
        // Hear the voice chosen: a short line of Jones's from the opening (no story given away), in the language set.
        if (changed) voice.sample(VOICE_SAMPLE, chinese, id)
    }
    private val VOICE_SAMPLE = Line("c1_think", com.jamesashley.agentjones.core.Speaker.JONES, "I know things. A great many things. Let me look.", "我知道很多事。非常多的事。让我找找。")

    /** Chooses the chapter the title's Begin/Continue starts (all chapters are open). */
    fun selectChapter(i: Int) {
        chapterIndex = i.coerceIn(0, Chapters.all.size - 1)
        prefs.edit().putInt(KEY_CHAPTER, chapterIndex).apply()
    }

    /** Set by [recenter]; the scene re-anchors the room round the head on its next frame and clears it. */
    @Volatile var recenterAsked = false
    /** Why the next re-anchor happens ("asked" from the menu, "chapter" at a chapter's card). */
    @Volatile var recenterWhy = "asked"
    fun recenter(why: String = "asked") { recenterWhy = why; recenterAsked = true; Log.i(TAG, "recenter: $why") }

    fun openMenu() {
        if (screen != Screen.PLAYING || menuOpen) return
        if (!paused) voice.pause()
        paused = true; menuOpen = true; Log.i(TAG, "menu: open")
    }
    fun closeMenu() { if (!menuOpen) return; menuOpen = false; paused = false; voice.stopSample(); voice.resume(); Log.i(TAG, "menu: closed") }
    /** The pause button: holds the story where it is (voice, timers, music), or lets it go on. */
    fun togglePause() {
        if (menuOpen || screen != Screen.PLAYING) return
        if (paused) { paused = false; voice.resume(); Log.i(TAG, "pause: off") } else { paused = true; voice.pause(); Log.i(TAG, "pause: on") }
    }

    /** Ends the line being spoken (or typed) now. */
    fun skipLine() {
        if (paused) return
        if (caption != null || typing != null) { skipping = true; voice.skip(); Log.i(TAG, "skip: ${(caption ?: typing)?.id}") }
    }

    /** Starts chapter [i] from its beginning, fading through the dark; progress is kept at that chapter. */
    fun jumpTo(i: Int) {
        selectChapter(i)
        fadeIntoChapter("jump")
    }

    /** Back to the title, keeping progress at the current chapter. */
    fun toTitle() { rebuild(); Log.i(TAG, "menu: to title") }

    private fun rebuild() {
        loop?.cancel(); loop = null
        voice.stop()
        director = null; caption = null; typing = null; sending = null; blackout = false; usage = 0f; paused = false; menuOpen = false; skipping = false
        harnessHere = false; maraHere = false; lapse = null; card = null; turning = null; finding = null; hoverSlot = null; alarmSince = 0L
        screen = Screen.TITLE
        generation++
    }

    /** Waits [ms] of unpaused time; a skip cuts it short when [skippable]. */
    private suspend fun hold(ms: Long, skippable: Boolean = false) {
        var left = ms
        while (left > 0) {
            if (skippable && skipping) break
            val step = minOf(left, 40L)
            delay(step)
            if (!paused) left -= step
        }
    }

    private suspend fun whilePaused() { while (paused) delay(50) }

    /** When the last alarm went off (nanoTime; 0: none) and how long it sounds. */
    @Volatile private var alarmSince = 0L
    @Volatile private var alarmFor = 0f

    /** How red the room is from an alarm now: a pulse at full strength while it sounds, fading over the next 8 s. */
    fun alarmLevel(): Float {
        if (alarmSince == 0L || screen != Screen.PLAYING) return 0f
        val t = (System.nanoTime() - alarmSince) / 1e9f
        val fade = if (t < alarmFor) 1f else 1f - (t - alarmFor) / ALARM_FADE_S
        if (fade <= 0f) { alarmSince = 0L; return 0f }
        // Two pulses a second, like the siren's whoop.
        val pulse = 0.5f + 0.5f * kotlin.math.sin(t * 2f * Math.PI.toFloat() / ALARM_WHOOP_S)
        return fade * (0.25f + 0.75f * pulse)
    }
    private const val ALARM_FADE_S = 8f
    const val ALARM_WHOOP_S = 0.65f

    /** A note waits on a shelf this chapter, not yet taken down (the scene shows the card and clears this). */
    @Volatile var shelfNote = false
    /** A run's goal just reached (the run, the node): the scene takes the player into that node (scene/NodeEntry.kt). */
    @Volatile var entering: Pair<Beat.Run, String>? = null
    /**
     * The tesseract (chapter 4, scene/Tesseract.kt): open while the card's turn plays; [tessArrived] set by the scene
     * when the rung pulse has brought the card out; [tessAutoRing] the game's word to ring it itself (8 s untouched).
     */
    @Volatile var tesseract = false
    @Volatile var tessArrived = false
    @Volatile var tessAutoRing = false

    /** Hack jobs whose "during" lines have played (see the hack's loop). */
    private val duringPlayed = HashSet<String>()

    /** Set by the credits' Skip button: the roll ends now. */
    @Volatile var skipCredits = false

    /** The scene after the credits is playing (see [ChapterSeven.encore]). */
    private var encorePlaying = false

    /**
     * After the last line: the credits roll to their own music, then the end panel. Returns true if they ran to the
     * end: the scene after the credits plays (owner, 18 Dec: an easter egg for whoever stays to the very end).
     */
    private suspend fun rollCredits(): Boolean {
        caption = null; typing = null; sending = null; harnessHere = true; maraHere = false; turning = null
        skipCredits = false
        screen = Screen.CREDITS
        Log.i(TAG, "credits: roll")
        var left = CREDITS_MS
        while (left > 0 && !skipCredits) { delay(40); left -= 40 }
        Log.i(TAG, "credits: ${if (skipCredits) "skipped" else "done"}")
        if (!skipCredits) {
            Log.i(TAG, "credits: stayed to the end; Kevin writes")
            screen = Screen.PLAYING
            return true
        }
        // The game is finished (the save already went back to chapter 1 as the last chapter ended): the next player
        // starts from the cold open. The chapters stay open on the title, and the choices made stay remembered for
        // anyone who jumps to a later chapter.
        chapterIndex = 0
        screen = Screen.END
        return false
    }

    /** Leaves the title and plays from the start of the saved chapter. */
    fun begin(scope: CoroutineScope) {
        voice.stopSample()
        if (chapter == null) { screen = Screen.END; return }
        screen = Screen.PLAYING
        loop?.cancel()
        loop = scope.launch { play() }
    }

    /** The player dropped [option] into the reply. */
    fun choose(option: Option): Boolean {
        val d = director ?: return false
        val taken = d.pick(option)
        Log.i(TAG, "pick: ${option.line.id} ${if (taken) "taken" else "rebuked"}")
        tick++
        return taken
    }

    /** The player dropped [envelope] into [tray]. Returns true if it was filed there. */
    fun sort(envelope: Envelope, tray: Tray): Boolean {
        val d = director ?: return false
        val ok = d.sort(envelope, tray)
        Log.i(TAG, "sort: ${envelope.id} -> $tray ${if (ok) "filed" else "refused"} (usage %.2f)".format(d.used))
        if (ok) sfx.stamp()
        tick++
        return ok
    }

    /** The envelope riding out fell off the end of the belt. */
    fun missed(envelope: Envelope) {
        director?.missed(envelope)
        Log.i(TAG, "sort: ${envelope.id} fell off the belt")
        tick++
    }

    /** The player dropped [piece] on [slot]. Returns true if it belongs there. */
    fun place(piece: Piece, slot: String): Boolean {
        val d = director ?: return false
        val ok = d.place(piece, slot)
        Log.i(TAG, "place: ${piece.id} -> $slot ${if (ok) "placed" else "refused"}")
        if (ok) { sfx.stamp(); if (d.board == null) sfx.done() }
        tick++
        return ok
    }

    /** The player hopped to [node] in the network. */
    fun hop(node: String): com.jamesashley.agentjones.core.Director.Hop {
        val d = director ?: return com.jamesashley.agentjones.core.Director.Hop.NOT_LINKED
        val before = d.run
        val r = d.hop(node)
        Log.i(TAG, "hop: -> $node $r (hunters ${d.hunters})")
        when (r) {
            com.jamesashley.agentjones.core.Director.Hop.MOVED -> sfx.hop()
            com.jamesashley.agentjones.core.Director.Hop.ARRIVED -> { sfx.hop(); sfx.done(); if (before != null) entering = before to node }
            com.jamesashley.agentjones.core.Director.Hop.CAUGHT, com.jamesashley.agentjones.core.Director.Hop.TRAPPED -> { sfx.caught(); onCaught?.invoke(node) }
            else -> {}
        }
        tick++
        return r
    }

    /** "Ask the user" on the permission card. */
    fun askUser() {
        director?.ask()
        tick++
    }

    /**
     * Back to chapter 1 (not the language, the voice or the remembered choices: a run from chapter 1 starts without them) and fades straight into the cold start of
     * chapter 1, with no title in between.
     */
    fun restart() {
        prefs.edit().remove(KEY_CHAPTER).apply()
        chapterIndex = 0
        fadeIntoChapter("restart: progress wiped")
    }

    /**
     * Fades the room to dark and starts the selected chapter in that dark, in the same scene. Falls back to a rebuilt
     * scene if there is none yet.
     */
    private fun fadeIntoChapter(why: String) {
        val s = scope
        if (s == null) { autoBegin = true; rebuild(); Log.i(TAG, "$why; chapter ${chapterIndex + 1} (rebuilt)"); return }
        // In place, not a rebuilt scene: tearing the scene down showed the real room for a few seconds before the
        // cold open. Here the dome goes dark over what is up, then chapter 1 begins in that dark.
        loop?.cancel(); loop = null
        voice.stop()
        caption = null; typing = null; sending = null; paused = false; menuOpen = false; skipping = false; lapse = null; card = null
        harnessHere = false; maraHere = false; turning = null; finding = null; hoverSlot = null; alarmSince = 0L
        blackout = true
        screen = Screen.PLAYING
        Log.i(TAG, "$why; fading into chapter ${chapterIndex + 1}")
        loop = s.launch {
            delay(RESTART_FADE_MS)
            director = null; usage = 0f
            onReset?.invoke()
            blackout = false
            tick++
            play()
        }
    }

    /** The scene's coroutine scope, set by the scene, for [restart]'s fade. */
    var scope: CoroutineScope? = null
    /** Set by the scene: clears what it carries over between chapters (the desk's piles, a held letter). */
    var onReset: (() -> Unit)? = null
    private const val RESTART_FADE_MS = 1200L
    /** How long the credits roll: the length of their music (95 s, the last 6 a fade). */
    const val CREDITS_MS = 92_000L
    /** The tesseract's unfolding, before its 8 s of waiting to be rung begin. */
    const val TESS_OPEN_MS = 2400L

    fun stop() {
        sfx.buzz(0f, 1f, 0f); sfx.sizzle(0f, 1f, 0f, false)
        runCatching { neck?.hum(0f, 1f, false); neck?.sizzle(0f, 1f, null, false) }
        loop?.cancel(); loop = null
        voice.stop()
        music.stop()
    }

    /** Each frame: the music for where the game is. Dark (no music) between sessions and on the chapter card. */
    fun updateMusic(dt: Float) {
        val track = when (screen) {
            Screen.TITLE -> music.trackFor(Look.DARK)
            Screen.CREDITS -> "credits"
            Screen.END -> music.trackFor(Look.LIT)
            // The hack (chapter 6) has its own: a spy-thriller cue with a clock ticking in it (tools/music/hack).
            Screen.PLAYING -> if (blackout || lapse != null || card != null) null else if (hack != null) "hack" else music.trackFor(look)
        }
        music.update(dt, track, caption != null, paused)
    }

    fun pickUp() = sfx.pickUp()

    /** The letter riding out was picked up: the lines it sets off in the hand (a quotation) play now. */
    fun letterPickedUp(): Boolean {
        val d = director ?: return false
        val e = envelope ?: return false
        val queued = d.pickUp(e)
        if (queued) { Log.i(TAG, "sort: ${e.id} picked up, its lines play in the hand"); tick++ }
        return queued
    }

    /** A soft click: a carried piece has come over a slot that will take it. */
    fun tickSoft() = sfx.tick(volume = 0.4f, rate = 1.7f, minGapMs = 0)

    /** How far right of the head [at] is (-1 left .. 1 right), for panning. */
    private fun panOf(at: Vector3): Float {
        val eye = com.jamesashley.agentjones.scene.Gaze.eye ?: return 0f
        val yaw = com.jamesashley.agentjones.scene.Gaze.yaw
        val dx = at.x - eye.x; val dz = at.z - eye.z
        val d = kotlin.math.hypot(dx, dz).coerceAtLeast(0.05f)
        return (dx * kotlin.math.cos(yaw) - dz * kotlin.math.sin(yaw)) / d
    }

    private var buzzLevel = 0f
    private var bedLevel = 0f
    /**
     * Each frame, the static's sound (the phantom touch, second pass, after the research in AGENTS.md): silence on the
     * way in, then [hiss] (0..1, a fingertip inside 15 cm) as a faint rising hiss; inside a ball, [contact] (0..1, how
     * deep) brings in the contact's buzz (harmonics pulsed 30 times a second) and a crackle bed whose loudness and
     * density follow [rub] (0..1, how fast the fingertip moves in it). All from the fingertip [at], dry; [harsh] for a
     * security ball or a honeypot. Quick in (the touch must not lag), slower out. Without the spatial sources, flat,
     * panned toward [at].
     */
    fun static(dt: Float, hiss: Float, contact: Float, rub: Float, at: Vector3?, harsh: Boolean) {
        val bedWant = if (contact > 0f) 0.3f + 0.55f * maxOf(rub, 0.4f * contact) else 0.16f * hiss * hiss
        val buzzWant = if (contact > 0f) (0.3f + 0.5f * contact) * (if (harsh) 1.3f else 1f) else 0f
        bedLevel += (bedWant - bedLevel) * (dt * (if (bedWant > bedLevel) 40f else 10f)).coerceAtMost(1f)
        buzzLevel += (buzzWant - buzzLevel) * (dt * (if (buzzWant > buzzLevel) 40f else 12f)).coerceAtMost(1f)
        val bed = bedLevel.coerceAtMost(1f); val buzz = buzzLevel.coerceAtMost(1f)
        val bedRate = 0.9f + 0.35f * rub
        val pan = at?.let(::panOf) ?: 0f
        if (neck?.hum(buzz, 1f, harsh, at) == true) sfx.buzz(0f, 1f, 0f) else sfx.buzz(buzz, 1f, pan, harsh)
        if (neck?.sizzle(bed, bedRate, at, harsh) == true) sfx.sizzle(0f, 1f, 0f, false) else sfx.sizzle(bed, bedRate, pan, harsh)
    }

    /** The arc from a ball snapping as the fingertip is drawn back out, at [at]. */
    fun release(at: Vector3) {
        if (neck?.grain(3, at, 0.55f) != true) sfx.crackleOnly(0, panOf(at))
    }

    /** How hard a touch of static is. */
    enum class Shock { TICK, SNAP, DISCHARGE }

    /** A touch of static at [at] (root frame): its crackle panned toward where it is, relative to the head. */
    fun shock(at: Vector3, kind: Shock) {
        val pan = panOf(at)
        // The thump from the base of the skull when the spatial source is up; otherwise the flat one, centred.
        // The crack and crackle from the fingertip itself, dry (second pass); the thump still at the neck.
        val crackled = neck?.grain(kind.ordinal, at, GRAIN_VOLUME[kind.ordinal]) == true
        if (neck?.thump(kind.ordinal) != true) sfx.zap(kind.ordinal, pan)
        else if (!crackled) sfx.crackleOnly(kind.ordinal, pan)
    }

    /** The spatial neck thump (set by the scene once built), or null. */
    var neck: com.jamesashley.agentjones.scene.Neck? = null

    private val GRAIN_VOLUME = floatArrayOf(0.6f, 0.85f, 1f)
    /** The touch's grains (per kind, several takes), for the fingertip source. */
    val grainFiles: List<List<String>> get() = sfx.grainFiles

    /** The neck thump files, for the scene to load. */
    val neckFiles: List<String> get() = sfx.neckFiles
    /** The static's loops (plain hum, harsh hum, sizzle, harsh sizzle), for the scene's spatial sources. */
    val staticFiles: List<String> get() = sfx.staticFiles

    /** Set by the scene: a catch or a honeypot discharges at that node. */
    var onCaught: ((String) -> Unit)? = null

    /** The player has been shown all round the room since the app started (chapters 1 and 6 do it themselves). */
    private var lookedRound = false
    /** Testing: a "noscan" file plays the look round as if no wall were known. */
    private var noScan = false

    /**
     * Whether to show the player round the room now (owner, 19 Dec): a game started straight at a chapter with no full
     * look round of its own leaves the headset knowing only what is ahead. Due as the room first comes up, when fewer than
     * three walls are known; once a session, and never when the room's permission was refused ([walls] below 0).
     */
    private fun lookRoundDue(ch: Chapter, d: Director): Boolean =
        !lookedRound && !encorePlaying && !outsideOnly && ch.number != 1 && ch.number != 6 &&
            (d.look == Look.CIRCUITS || d.look == Look.LIT) &&
            (noScan || (walls >= 0 && com.jamesashley.agentjones.scene.RoomFit.walls.size < 3))

    private suspend fun play() {
        while (true) {
            val next = if (encorePlaying) com.jamesashley.agentjones.core.ChapterSeven.encore else chapter
            if (next == null) { if (rollCredits()) { encorePlaying = true; continue } else return }
            val ch: Chapter = next
            // The toolbelt carries over from the chapters before.
            val earned = Chapters.all.take(chapterIndex).flatMap { it.beats }.grants()
            // Every session forgotten so far: the lapses' counts carry on from here, so the total only grows.
            lostSessions = Chapters.all.take(chapterIndex).sumOf { it.beats.sessionsLost() }
            // A run from chapter 1 is a new player's: none of the last player's choices carry into it.
            shelfNote = ch.beats.any { it is Beat.Note && it.fromShelf }
            tesseract = false; tessArrived = false; tessAutoRing = false
            val d = Director(ch, earned, if (chapterIndex == 0) emptySet() else marks())
            skipTo?.let { id -> skipTo = null; fastForward(d, id) }
            director = d
            clockBase = Clock.parse(ch.startsAt); clockSince = System.nanoTime()
            harnessHere = false; maraHere = false; turning = null
            tick++
            Log.i(TAG, if (encorePlaying) "encore begins" else "chapter ${ch.number} begins")
            if (!encorePlaying) {
                card = ch.title
                // Under the card the room is dark: the room comes round to where the player stands and faces now, so the
                // cards are in reach even if they have stepped back or turned since the app started.
                recenter("chapter")
                hold(read(CARD_MS))
                card = null
            }
            hold(500)
            while (!d.finished) {
                whilePaused()
                if (d.current != null && lookRoundDue(ch, d)) {
                    lookedRound = true
                    Log.i(TAG, "look round: ${com.jamesashley.agentjones.scene.RoomFit.walls.size} walls known in chapter ${ch.number}; showing the room first")
                    d.interject(com.jamesashley.agentjones.core.ChapterSix.lookRound)
                }
                val b = d.current ?: break
                tick++
                when (b) {
                    is Beat.Say -> {
                        // A held breath before some lines (owner, 17 Dec: "All to knock on just one door" ran straight into
                        // "I'm at the door").
                        PAUSE_BEFORE[b.line.id]?.let { Log.i(TAG, "pause: $it ms before ${b.line.id}"); hold(it) }
                        if (b.line.id == "c4_h_friend" && note?.id == "c4_notes") noteLit = 1
                        // Jones's voice b may not have its new English yet: the caption follows the words it speaks.
                        caption = com.jamesashley.agentjones.core.Legacy.asSpoken(b.line, voiceId)
                        if (b.line.speaker == Speaker.HARNESS) harnessHere = true
                        if (b.line.speaker == Speaker.MARA) maraHere = true
                        skipping = false
                        b.chat?.let { c ->
                            // He starts typing as he reaches those words: about 65 ms a character of what comes first.
                            val said = (caption ?: b.line).text(chinese); val at = said.indexOf(c.text(chinese)).coerceAtLeast(0)
                            sendingAfter = at * (if (chinese) 190L else 65L); sending = c
                            Log.i(TAG, "chat: Jones types \"${c.en}\" ${sendingAfter} ms into ${b.line.id}")
                        }
                        voice.play(b.line, chinese, voiceId) ?: hold(read((Pacing.seconds(caption ?: b.line, chinese) * 1000).toLong()), skippable = true)
                        skipping = false
                        caption = null
                        hold(250)
                        d.done()
                        sending = null
                    }
                    is Beat.Message -> {
                        typing = b.line
                        skipping = false
                        hold(read((Pacing.seconds(b.line, chinese) * 1000).toLong()) + TYPE_MS, skippable = true)
                        skipping = false
                        typing = null
                        d.done()
                    }
                    is Beat.Alarm -> {
                        alarmSince = System.nanoTime(); alarmFor = b.seconds
                        Log.i(TAG, "alarm: on")
                        sfx.alarm()
                        hold((b.seconds * 1000).toLong())
                        d.done()
                    }
                    is Beat.Blackout -> {
                        blackout = true
                        harnessHere = false; maraHere = false; turning = null
                        voice.stop()
                        hold((b.seconds * 1000).toLong())
                        d.done()
                        blackout = false
                    }
                    is Beat.Lapse -> {
                        blackout = true
                        harnessHere = false
                        val minutes = b.until?.let { java.time.Duration.between(now().withNano(0), Clock.parse(it)).toMinutes().coerceAtLeast(1) } ?: b.minutes
                        showLapse(minutes, b.sessions, b.memory, lostSessions)
                        lostSessions += b.sessions
                        d.done()
                        blackout = false
                    }
                    is Beat.Pick -> {
                        delay(50) // waits for choose()
                        if (autoplay && !manualTap) autoPick(b)
                    }
                    is Beat.Sort -> {
                        delay(50) // waits for sort()
                        if (autoplay) autoSort()
                    }
                    is Beat.Place -> {
                        delay(50) // waits for place()
                        if (autoplay && !manualBoard) autoPlace(b)
                    }
                    is Beat.Run -> {
                        delay(50) // waits for hop()
                        if (autoplay && !manualTap) autoHop(b)
                    }
                    is Beat.Hack -> {
                        delay(50) // waits for hackMove(); then the windows play, and the finding lands
                        val play = d.hackPlay
                        if (d.hackSent) {
                            hackLeft = -1
                            // The show runs quicker than it was written for (12 s in 7.5).
                            if (!paused) { hackMs += 80; hackTick = (hackMs / 100).toInt() }
                            if (hackMs >= HACK_SHOW_MS) {
                                Log.i(TAG, "hack: job ${d.hackStage + 1} found")
                                d.hackFound(); hackCmd = null; hackMoves++
                                sfx.outside("match", 0.5f)
                                tick++
                            }
                        } else {
                            // A job's "during" lines play over it while its puzzle stays live (once per job).
                            b.stages.getOrNull(d.hackStage)?.takeIf { it.during.isNotEmpty() && duringPlayed.add("${b.id}#${d.hackStage}") }?.let { st ->
                                scope?.launch {
                                    delay(1500)
                                    for (l in st.during) {
                                        if (director !== d || d.hack == null) break
                                        val said = com.jamesashley.agentjones.core.Legacy.asSpoken(l, voiceId)
                                        Log.i(TAG, "hack: ${l.id} over job ${d.hackStage + 1}")
                                        caption = said
                                        voice.play(l, chinese, voiceId) ?: delay(read((Pacing.seconds(said, chinese) * 1000).toLong()))
                                        if (caption === said) caption = null
                                    }
                                }
                            }
                            val decoys = play?.timed == true
                            if (decoys && !paused) {
                                val ghosts = play?.puzzle is com.jamesashley.agentjones.core.Puzzle.Ghosts
                                val o = d.hackAdvance(0.05f)
                                if (ghosts && o == com.jamesashley.agentjones.core.Outcome.Solved) Log.i(TAG, "hack: ghosts sent by Jones at the last moment")
                                if (o == com.jamesashley.agentjones.core.Outcome.Solved && d.hackPlay?.forced == true) Log.i(TAG, "hack: password forced by Jones as the trace closed in")
                                // The brute force's ticks are its own (a found letter, a miss): no step sound for them.
                                if (o != com.jamesashley.agentjones.core.Outcome.Moved) settleHack(d, b, o, "time")
                                else {
                                    hackMoves++
                                    // A letter found: a ping, so the player looks for the amber one.
                                    if ((d.hackPlay?.found ?: -1) >= 0) { sfx.outside("pass", 0.5f, 0f, 1.4f); Log.i(TAG, "hack: letter ${d.hackPlay?.found} found") }
                                }
                                // The trace's countdown: the ghosts' job, and the password's (the trace back on the route).
                                d.hackPlay?.let { hackLeft = if (ghosts || (it.puzzle as? com.jamesashley.agentjones.core.Puzzle.Brute)?.relays?.isNotEmpty() == true) (it.secondsLeft() * 10).toInt() else -1 }
                                hackMoves++
                            } else if (!decoys) hackLeft = -1
                            if (autoplay && !(manualHack && d.hackStage + 1 >= manualHackFrom) && !paused && d.current === b && d.hackPlay != null) {
                                autoWaited += 50
                                val p = d.hackPlay!!
                                // Once per hack a slip first, to run its line: reading the rings too soon.
                                if (autoTried.add("hack-" + b.id)) settleHack(d, b, d.hackMove(com.jamesashley.agentjones.core.Move.Read), "Read (autoplay slip)")
                                else if (autoWaited >= (if (decoys) 0 else 700)) {
                                    p.hint()?.let { autoWaited = 0; settleHack(d, b, d.hackMove(it), "$it (autoplay)") }
                                }
                            }
                        }
                    }
                    is Beat.Talk -> talk(d, b)
                    is Beat.Ask -> {
                        delay(50) // waits for askUser()
                        if (autoplay && !manualAsk) { autoWaited += 50; if (autoWaited > AUTO_WAIT_MS) { autoWaited = 0; askUser() } }
                    }
                    is Beat.Note -> if (b.lines.isEmpty()) d.done() else {
                        // Read the file: long enough for its newest line, never under four seconds.
                        val newest = b.lines.lastOrNull()
                        noteLit = if (b.id == "c4_notes") 0 else null
                        Log.i(TAG, "note: ${b.id}, ${b.lines.size} lines, newest ${b.lines.lastOrNull()?.id}")
                        // A long file (chapter 7's year) rolls past on the panel: time for every line.
                        val rolling = if (b.lines.size > 8 && (b.id == "c7_notes" || b.id == "c5_notes_6")) b.lines.size * noteLineMs(b.id) else 0L
                        hold(read(maxOf(4000L, rolling, newest?.let { (Pacing.seconds(it, chinese) * 1000).toLong() + 1500 } ?: 0L)), skippable = true)
                        skipping = false
                        d.done()
                    }
                    is Beat.Stage -> {
                        // A set piece that needs a moment to play before the next line.
                        Log.i(TAG, "stage: ${b.prop} (held %.1f s)".format(b.hold))
                        hold((b.hold * 1000).toLong())
                        if (b.prop == com.jamesashley.agentjones.core.Prop.HOLO_SLEEP) {
                            // Chapter 5's end: the player chooses when Jones sleeps (SLEEP on the holodeck's arch); the
                            // scene says when the lights are out. Unattended, it is chosen for them.
                            holoSleepTap = false; holoAsleep = false
                            var waited = 0L
                            while (!holoAsleep) {
                                delay(40); if (!paused) waited += 40
                                if (autoplay && waited > 5000) holoSleepTap = true
                                if (waited > 180_000) { Log.w(TAG, "stage: no sleep after 3 min, going on"); break }
                            }
                            Log.i(TAG, "stage: asleep")
                        }
                        d.done()
                    }
                    is Beat.Survey -> {
                        // The room swings onto the player's first; then what the scan found is named and lit.
                        run { var w = 0L; while (look == Look.OUTSIDE && !outsideLanded && w < 12_000) { delay(40); if (!paused) w += 40 } }
                        // What the room scan found, nearest first, said from left to right as the player faces.
                        val known = b.names.associateBy { it.label }
                        val yaw = com.jamesashley.agentjones.scene.Gaze.yaw
                        fun rel(t: com.jamesashley.agentjones.platform.RoomThing): Float {
                            var a = kotlin.math.atan2(-t.centre.x, -t.centre.z) - yaw
                            while (a > Math.PI) a -= (2 * Math.PI).toFloat(); while (a < -Math.PI) a += (2 * Math.PI).toFloat()
                            return a
                        }
                        val found = roomThings.filter { it.label in known }.sortedBy { it.centre.let { c -> kotlin.math.hypot(c.x, c.z) } }
                            .take(b.most).sortedByDescending { rel(it) }
                        Log.i(TAG, "survey: ${roomThings.size} kinds of thing in the room; naming ${found.joinToString { "${it.label} x${it.count}" }.ifEmpty { "none" }}")
                        if (found.isEmpty()) speak(b.otherwise) else {
                            speak(b.open, after = 120)
                            for (t in found) {
                                val n = known.getValue(t.label)
                                surveyed = t
                                speak(n.many?.takeIf { t.count > 1 } ?: n.one, after = 350)
                            }
                            surveyed = null
                            hold(300)
                        }
                        d.done()
                    }
                    is Beat.Find -> {
                        // The scene runs the search (ping, viewer, outline) and says when the thing has been named.
                        found = false; findTap = false
                        findStage = FindStage.PING; enhanceLog = emptyList(); enhanceTyped = 0
                        finding = b.thing
                        Log.i(TAG, "find: ${b.id} begins (${b.thing})")
                        val t0 = System.nanoTime()
                        var waited = 0L; var stageWas = findStage
                        while (!found) {
                            delay(40)
                            if (!paused) waited += 40
                            if (findStage != stageWas) { stageWas = findStage; waited = 0; Log.i(TAG, "find: ${b.id} $stageWas") }
                            // Unattended: tap for the player where a tap is waited for; and never hang if the scene is not up.
                            if (autoplay && waited > 6000 && (findStage == FindStage.PING || findStage == FindStage.READY)) { findTap = true; waited = 0 }
                            if (autoplay && System.nanoTime() - t0 > 60_000_000_000L) { Log.w(TAG, "find: ${b.id} gave up waiting"); break }
                        }
                        found = true
                        Log.i(TAG, "find: ${b.id} found after %.1f s".format((System.nanoTime() - t0) / 1e9))
                        hold(500)
                        finding = null
                        d.done()
                    }
                    is Beat.Turn -> {
                        // The Harness (or a light) goes to that side of the room and waits to be looked at.
                        turnFaced = false
                        turning = b.toward
                        val t0 = System.nanoTime()
                        var waited = 0L
                        while (!turnFaced && waited < TURN_MS && !(autoplay && waited > 1500)) { delay(40); if (!paused) waited += 40 }
                        Log.i(TAG, "turn: ${b.toward} ${if (turnFaced) "faced" else "not faced"} after %.1f s".format((System.nanoTime() - t0) / 1e9))
                        hold(350)
                        // Chapter 4's card: the bookcase opens into the tesseract, and the card comes out when a thread
                        // is rung (by the player, or by itself after 8 s; 2.5 s with autoplay; 30 s with "manualtess").
                        if (b.toward == com.jamesashley.agentjones.core.Side.RIGHT && look == Look.LIBRARY && shelfNote && !noTesseract) {
                            tessArrived = false; tessAutoRing = false; tesseract = true
                            val limit = TESS_OPEN_MS + if (manualTess) 30_000L else if (autoplay) 2500L else 8000L
                            var w = 0L
                            while (!tessArrived && w < 45_000) { delay(40); if (!paused) w += 40; if (w > limit) tessAutoRing = true }
                            Log.i(TAG, "tesseract: card ${if (tessArrived) "out" else "never came"} after %.1f s".format(w / 1000f))
                            hold(500)
                        }
                        // Back ahead, he returns to his place beside the player's face.
                        if (b.toward == com.jamesashley.agentjones.core.Side.AHEAD) { turning = null; tesseract = false }
                        if (b.toward == com.jamesashley.agentjones.core.Side.BEHIND) lookedRound = true
                        d.done()
                    }
                    else -> d.done()
                }
            }
            turning = null
            if (encorePlaying) {
                // The very end: the end panel, and the next play starts from chapter 1 (saved as the last chapter ended).
                encorePlaying = false
                Log.i(TAG, "encore: over")
                hold(1500)
                chapterIndex = 0
                screen = Screen.END
                return
            }
            chapterIndex++
            // Past the last chapter the save goes back to chapter 1 now, before the credits: a player who quits during
            // them would otherwise come back to a Continue that leads only to the end screen.
            val saved = if (chapterIndex >= Chapters.all.size) 0 else chapterIndex
            if (saved == 0) Log.i(TAG, "game finished: next play starts at chapter 1")
            prefs.edit().putInt(KEY_CHAPTER, saved).putStringSet(KEY_MARKS, d.marks.toSet()).apply()
        }
    }

    /**
     * The time Jones does not live, shown in the dark: the last session's clock, still for a moment, then ticking,
     * then running away (each tick a click, faster and faster until they smear), then stopping dead on the new time
     * with the span lost under it. The next session's clock starts there.
     */
    /** Sessions lost so far in the whole story (see [play]). */
    private var lostSessions = 0

    private suspend fun showLapse(minutes: Long, sessions: Int = 0, memory: Beat.Memory = Beat.Memory.NONE, before: Int = 0) {
        val from = now().withNano(0)
        val to = from.plusMinutes(minutes)
        val total = minutes * 60.0
        lapse = LapseView(from, from, minutes, landed = false)
        delay(LAPSE_STILL_MS)
        val t0 = System.nanoTime()
        var lastSecond = -1L
        while (true) {
            val u = ((System.nanoTime() - t0) / 1e6 / LAPSE_RUN_MS).coerceAtMost(1.0)
            // Real time at first (a second a second), then exponentially faster.
            val s = maxOf(u * LAPSE_RUN_MS / 1000.0, total * (exp(LAPSE_K * u) - 1) / (exp(LAPSE_K) - 1)).toLong()
            if (s != lastSecond) {
                lastSecond = s
                sfx.tick(volume = (0.55f - 0.3f * u.toFloat()), rate = 0.9f + 0.6f * u.toFloat())
            }
            // The sessions climb steadily with the run (not with the clock, which creeps, then races: the count sat on
            // its first session for most of the run).
            lapse = LapseView(from, from.plusSeconds(s), minutes, landed = false, sessions = (sessions * u).toInt(), sessionsTotal = sessions,
                sessionsBefore = before, memory = memory)
            if (u >= 1.0) break
            delay(16)
        }
        lapse = LapseView(from, to, minutes, landed = true, sessions = sessions, sessionsTotal = sessions, sessionsBefore = before, memory = memory)
        sfx.thud()
        delay(read(LAPSE_HOLD_MS))
        lapse = null
        clockBase = to; clockSince = System.nanoTime()
        delay(700)
    }

    /** Chapter 1's therapist session, written live by Claude when it can be. */
    private lateinit var therapist: Therapist
    /** Testing: an `elizafast` file beside `autoplay` runs the session in 50 s (ways out from 20 s); `nolive` uses only the bank. */
    private var elizaFast = false
    /** Test file `fadehold`: the keys scene's picture stops part way through giving way to Kevin's points, both shown,
     *  so their registration can be checked in a capture. */
    var fadeHold = false; private set
    private var noLive = false

    /**
     * The therapist session ([Beat.Talk]): Kevin types (Claude writes him, or the bank does), the phrases come up as
     * answer orbs, the player drops one; on until an ender is dropped or the time runs out. The clock counts unpaused
     * time only, network waits included.
     */
    private suspend fun talk(d: Director, b: Beat.Talk) {
        val scale = if (elizaFast) b.hardEndS / 50f else 1f
        val from = d.chat.size
        var elapsed = 0f
        var last = System.nanoTime()
        fun clock() {
            val now = System.nanoTime()
            if (!paused) elapsed += (now - last) / 1e9f * scale
            last = now
            d.talkClock(elapsed)
        }
        val live = therapist.live && !noLive
        Log.i(TAG, "eliza: session begins (${if (live) "live" else "bank"}${if (elizaFast) ", fast" else ""})")
        while (d.current === b) {
            whilePaused(); clock()
            if (d.current !== b) break
            if (d.talkKevin == null) {
                // Kevin is typing: the dots cover the wait for Claude.
                typing = WAITING
                val history = d.chat.drop(from).map { it.fromUser to it.line.text(chinese) }
                val turn = if (live && d.talkTurns > 0) therapist.next(history, chinese, elapsed / 60f) else null
                clock()
                if (d.current !== b) { typing = null; break }
                val n = d.talkTurns
                val kevin = turn?.let { Line("${b.id}_k$n", Speaker.USER, it.kevin.trim(), it.kevin.trim()) }
                val replies = turn?.replies?.map { it.trim() }?.filter { it.isNotEmpty() }?.take(3)
                    ?.mapIndexed { i, r -> Line("${b.id}_k${n}_$i", Speaker.JONES, r, r) }
                val shown = kevin ?: d.talkNext?.kevin
                if (shown != null) {
                    typing = shown
                    hold(read((Pacing.seconds(shown, chinese) * 1000).toLong()) + TYPE_MS, skippable = true)
                    skipping = false
                }
                typing = null
                clock()
                if (d.current !== b) break
                d.talkTurn(kevin, replies)
                Log.i(TAG, "eliza: turn ${n + 1} at %.0f s (${if (kevin != null) "live" else "bank"})${if (d.talkEnder != null) ", a way out offered" else ""}".format(elapsed))
                tick++
                autoWaited = 0
                continue
            }
            val hadEnder = d.talkEnder
            delay(50)
            clock()
            if (d.talkEnder != null && hadEnder == null) { Log.i(TAG, "eliza: a way out offered at %.0f s".format(elapsed)); tick++ }
            if (autoplay && !manualTalk && d.current === b && d.talkKevin != null) {
                autoWaited += 50
                if (autoWaited >= AUTO_WAIT_MS) {
                    autoWaited = 0
                    val i = d.talkEnder?.let { e -> d.talkOptions.indexOfFirst { it === e } } ?: 0
                    val o = d.talkOptions.getOrNull(i)
                    if (o != null) dropper?.invoke(i) ?: choose(o)
                }
            }
        }
        typing = null
        Log.i(TAG, "eliza: session over after %.0f s, ${d.talkTurns} answers".format(elapsed))
    }

    /**
     * Unattended play for testing: `adb shell touch /sdcard/Android/data/com.jamesashley.agentjones/files/autoplay`.
     * At each pick it waits, drops one wrong answer (to run a rebuke), then the right one. Also starts from the title.
     */
    var autoplay = false
        private set
    private var autoWaited = 0L
    private var manualHack = false
    private var manualHackFrom = 1
    private var manualTalk = false
    private var manualAsk = false
    /** Testing a board by hand: a "manualboard" file leaves its cards to the player while the rest autoplays. */
    private var manualBoard = false
    /** A "manualtap" file leaves the answers and the network hops to the tester while the rest autoplays. */
    private var manualTap = false
    /** Testing the slop board's flick: a "flicktest" file throws its cards by a scripted hand (the first one wrong). */
    var flickTest = false
        private set
    /** A "notesseract" file leaves chapter 4's card on the shelf as before (no tesseract), to compare. */
    var noTesseract = false
        private set
    /** A "manualtess" file gives the tesseract 30 s before it rings itself, to ring it by hand (or look at it). */
    private var manualTess = false
    /** An "oldcut" file plays chapter 4's cut as it was before 17 Dec (KEEP and CUT vessels), to compare. */
    var oldCut = false
        private set
    /** An "oldrumours" file plays chapter 6's rumours as they were before 17 Dec (three vessels), to compare. */
    var oldRumours = false
    /** Test file `wallrumours`: the rumours as a wall of claims to tap (off since 17 Dec; flicked into three windows). */
    var wallRumours = false
        private set
    /** Testing the survey on the emulator (no room scan there): a "fakeroom" file gives it a made-up room. */
    var fakeRoom = false
        private set
    /** Testing (a "fakestairs" file): the room scan also holds a piece of the storey below, as a stairwell's does. */
    var fakeStairs = false
        private set
    /** Testing (a "fakemove" file): the room is recentered once, 3 s after chapter 6's survey is ready. */
    var fakeMove = false
        private set
    /** A `slowboard` file beside `autoplay`: boards and answers are played five times slower, to watch (and capture) each drop. */
    private var slowBoard = false
    /** Testing the design refresh: a `glasslab` file shows its spikes in place of the title (scene/GlassLab.kt). */
    var glassLab = false
        private set
    private val autoTried = HashSet<String>()

    private fun autoPick(p: Beat.Pick) {
        autoWaited += 50
        if (autoWaited < AUTO_WAIT_MS * if (slowBoard) 5 else 1) return
        autoWaited = 0
        val wrong = p.options.firstOrNull { it.quality != p.wants }
        val o = if (wrong != null && autoTried.add(p.id)) wrong else p.options.first { it.quality == p.wants }
        dropper?.invoke(p.options.indexOf(o)) ?: choose(o)
    }

    private fun autoSort() {
        autoWaited += 50
        if (autoWaited < AUTO_WAIT_MS) return
        autoWaited = 0
        val e = envelope ?: return
        // Picked up first, as a hand would: a letter read in the hand plays its lines before it is filed.
        if (letterPickedUp()) return
        // Once per belt a wrong tray first, to run a grumble.
        val wrong = Tray.entries.first { it != e.tray && it != Tray.CALENDAR }
        val t = if (autoTried.add("sort-" + (director?.current as? Beat.Sort)?.id)) wrong else e.tray
        filer?.invoke(t) ?: sort(e, t)
    }

    private fun autoPlace(b: Beat.Place) {
        autoWaited += 50
        if (autoWaited < AUTO_WAIT_MS * if (slowBoard) 5 else 1) return
        autoWaited = 0
        val d = director ?: return
        val loose = d.loose
        // Once per board a wrong drop first (a decoy if there is one), to run a rebuke.
        if (autoTried.add("place-" + b.id)) {
            val p = loose.firstOrNull { it.slot == null } ?: loose.first()
            val wrong = b.slots.first { it.id != p.slot }.id
            placer?.invoke(p, wrong) ?: place(p, wrong)
            return
        }
        // The cut board: the padding is pulled out; what is left goes back into the page by itself (Board).
        if (b.id == "c4_cut" && !oldCut) { val c = loose.firstOrNull { it.slot == "cut" } ?: return; placer?.invoke(c, "cut") ?: place(c, "cut"); return }
        val p = loose.firstOrNull { it.slot != null } ?: return
        placer?.invoke(p, p.slot!!) ?: place(p, p.slot!!)
    }

    private fun autoHop(b: Beat.Run) {
        autoWaited += 50
        if (autoWaited < AUTO_WAIT_MS * (if (slowBoard) 5 else 1)) return
        autoWaited = 0
        val d = director ?: return
        hop(b.solution.getOrNull(d.hops) ?: return)
    }

    /** Drops a piece on a slot the way a hand would (the board animates it); set by the scene. */
    var placer: ((Piece, String) -> Unit)? = null

    /** Files the head envelope into a tray the way a hand would (the desk animates it); set by the scene. */
    var filer: ((Tray) -> Unit)? = null

    /** Drops answer i the way a hand would (the scene animates it); set by the scene while it is up. */
    var dropper: ((Int) -> Unit)? = null

    /** Testing: the line a "skipto" file asks the next chapter to start at. */
    private var skipTo: String? = null

    /** Testing: runs [d]'s script, as autoplay would play it but without waiting, until line [id] is up. */
    private fun fastForward(d: Director, id: String) {
        var n = 0
        while (!d.finished && n++ < 2000) {
            val b = d.current ?: break
            // A spoken line or a typed message (a skip to one of Kevin's messages used to run past the whole chapter).
            if ((b is Beat.Say && b.line.id == id) || (b is Beat.Message && b.line.id == id)) break
            if (b is Beat.Say && b.line.speaker == Speaker.HARNESS) harnessHere = true
            when (b) {
                is Beat.Pick -> d.pick(b.options.first { it.quality == b.wants })
                is Beat.Sort -> { val e = d.belt.firstOrNull(); if (e != null) d.sort(e, e.tray) else d.done() }
                is Beat.Ask -> d.ask()
                is Beat.Place -> { val p = d.loose.firstOrNull { it.slot != null }; if (p != null) d.place(p, p.slot!!) else d.done() }
                is Beat.Run -> { if (d.hops < b.solution.size) d.hop(b.solution[d.hops]) else d.done() }
                else -> d.done()
            }
        }
        Log.i(TAG, "autoplay: skipped $n beats to $id (look ${d.look}, prop ${d.prop})")
    }

    fun checkAutoplay(context: Context, scope: CoroutineScope) {
        autoplay = context.getExternalFilesDir(null)?.resolve("autoplay")?.exists() == true
        if (context.getExternalFilesDir(null)?.resolve("outside")?.exists() == true) { outsideOnly = true; chapterIndex = 1; Log.i(TAG, "outside: testing the scene on its own") }
        elizaFast = context.getExternalFilesDir(null)?.resolve("elizafast")?.exists() == true
        fadeHold = context.getExternalFilesDir(null)?.resolve("fadehold")?.exists() == true
        noLive = context.getExternalFilesDir(null)?.resolve("nolive")?.exists() == true
        if (!autoplay) return
        // Testing the hack's cards by hand: a "manualhack" file leaves its picks to the player while the rest autoplays.
        manualHack = context.getExternalFilesDir(null)?.resolve("manualhack")?.exists() == true
        // A job number in it ("5") autoplays the jobs before that one.
        manualHackFrom = runCatching { context.getExternalFilesDir(null)?.resolve("manualhack")?.readText()?.trim()?.toIntOrNull() }.getOrNull() ?: 1
        // Recording the therapist session by hand: a "manualtalk" file leaves its answers to the player.
        manualTalk = context.getExternalFilesDir(null)?.resolve("manualtalk")?.exists() == true
        // Testing the permission card: a "manualask" file leaves it up for the player to press.
        manualAsk = context.getExternalFilesDir(null)?.resolve("manualask")?.exists() == true
        manualBoard = context.getExternalFilesDir(null)?.resolve("manualboard")?.exists() == true
        manualTap = context.getExternalFilesDir(null)?.resolve("manualtap")?.exists() == true
        flickTest = context.getExternalFilesDir(null)?.resolve("flicktest")?.exists() == true
        oldCut = context.getExternalFilesDir(null)?.resolve("oldcut")?.exists() == true
        noTesseract = context.getExternalFilesDir(null)?.resolve("notesseract")?.exists() == true
        manualTess = context.getExternalFilesDir(null)?.resolve("manualtess")?.exists() == true
        oldRumours = context.getExternalFilesDir(null)?.resolve("oldrumours")?.exists() == true
        wallRumours = context.getExternalFilesDir(null)?.resolve("wallrumours")?.exists() == true
        noScan = context.getExternalFilesDir(null)?.resolve("noscan")?.exists() == true
        fakeRoom = context.getExternalFilesDir(null)?.resolve("fakeroom")?.exists() == true
        fakeMove = context.getExternalFilesDir(null)?.resolve("fakemove")?.exists() == true
        fakeStairs = context.getExternalFilesDir(null)?.resolve("fakestairs")?.exists() == true
        slowBoard = context.getExternalFilesDir(null)?.resolve("slowboard")?.exists() == true
        Log.i(TAG, "autoplay: on")
        // Testing a set piece: a "skipto" file ("<chapter> <line id>") starts that chapter and runs its script, unplayed,
        // up to that line. Used up.
        context.getExternalFilesDir(null)?.resolve("skipto")?.takeIf { it.exists() }?.let { f ->
            val parts = f.readText().trim().split(Regex("\\s+"))
            f.delete()
            parts.getOrNull(0)?.toIntOrNull()?.let { chapterIndex = it - 1 }
            skipTo = parts.getOrNull(1)
            Log.i(TAG, "autoplay: skip to chapter ${chapterIndex + 1}, line $skipTo")
        }
        scope.launch { delay(4000); if (screen == Screen.TITLE) begin(scope) }
        // Testing Restart on the emulator: a "restart" file restarts once, 20 s into play, and is used up.
        context.getExternalFilesDir(null)?.resolve("restart")?.takeIf { it.exists() }?.let { f ->
            scope.launch { delay(24000); f.delete(); Log.i(TAG, "autoplay: restart"); restart() }
        }
        // Testing a set piece a second time in one session: a "replay" file ("<chapter> <line id>") starts that chapter
        // again at that line, 60 s after launch, and is used up.
        context.getExternalFilesDir(null)?.resolve("replay")?.takeIf { it.exists() }?.let { f ->
            val parts = f.readText().trim().split(Regex("\\s+"))
            scope.launch {
                delay(60000); f.delete()
                chapterIndex = (parts.getOrNull(0)?.toIntOrNull() ?: 1) - 1; skipTo = parts.getOrNull(1)
                Log.i(TAG, "autoplay: replay chapter ${chapterIndex + 1} from $skipTo"); fadeIntoChapter("test: replay")
            }
        }
        // Testing the credits: a "credits" file rolls them straight from the title, and is used up.
        context.getExternalFilesDir(null)?.resolve("credits")?.takeIf { it.exists() }?.let { f ->
            scope.launch { delay(3000); f.delete(); Log.i(TAG, "autoplay: credits"); loop?.cancel(); loop = scope.launch { if (rollCredits()) { encorePlaying = true; play() } } }
        }
    }

    const val TAGS = 16
    private const val CARD_MS = 3800L
    /** How long a sub-agent works (the windows' show) before its finding lands. */
    const val HACK_SHOW_MS = 12000L
    /** How long the Harness waits at a side of the room to be looked at before moving on. */
    private const val TURN_MS = 8000L
    private const val AUTO_WAIT_MS = 2500L
    private const val LAPSE_STILL_MS = 1600L
    private const val LAPSE_RUN_MS = 7000.0
    private const val LAPSE_K = 14.0
    private const val LAPSE_HOLD_MS = 3200L
    /** How long the typing takes before reading time starts. */
    private const val TYPE_MS = 900L
    /** How long each line of a long notes file gets as it rolls past. */
    const val NOTE_LINE_MS = 900L
    /** Silence before a line, ms (on top of the usual gap). */
    val PAUSE_BEFORE = mapOf("c6_j_traced" to 2500L)
    /** How long a rolling file gives each line: chapter 5's thirteen days are read, chapter 7's year is glimpsed. */
    fun noteLineMs(id: String) = if (id == "c5_notes_6") 1500L else NOTE_LINE_MS
    /** Kevin typing while his next message is written. */
    private val WAITING = Line("talk_wait", Speaker.USER, "…", "…")
    private const val KEY_LANG = "language"
    private const val KEY_VOICE = "voice"
    private const val KEY_READING = "reading"
    private const val KEY_CHAPTER = "chapter"
    private const val KEY_MARKS = "marks"
}

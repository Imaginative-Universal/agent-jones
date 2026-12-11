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
import com.jamesashley.agentjones.core.Envelope
import com.jamesashley.agentjones.core.Piece
import com.jamesashley.agentjones.core.grants
import com.jamesashley.agentjones.core.Tray
import com.pico.spatial.core.math.Vector3
import java.time.LocalDateTime
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The lapse between two sessions as it is being shown: the clock running from [from] toward [to]. */
data class LapseView(val from: LocalDateTime, val shown: LocalDateTime, val minutes: Long, val landed: Boolean, val sessions: Int = 0, val sessionsTotal: Int = 0,
    val memory: Beat.Memory = Beat.Memory.NONE)

/** How a tag panel looks: a crate's label, a station sign, a quotation card, a scrap of paper, a node's name... */
enum class TagStyle { CRATE, SIGN, QUOTE, SCRAP, RUMOUR, BIN, NODE, NODE_GOLD, NODE_CROWD }

/**
 * What a tag panel shows. [hot]: it is over a slot that will take it (let go now), or it is a node in reach; [warn]:
 * refused, or a hunter is there; [looked]: the eyes are on it.
 */
data class TagView(val text: String, val style: TagStyle, val hot: Boolean = false, val warn: Boolean = false, val looked: Boolean = false)

/** Where the player is: the title, a chapter, or past the last chapter in this build. */
enum class Screen { TITLE, PLAYING, END }

/**
 * The game's state, as Compose state so every panel redraws on its own, and the loop that plays the script.
 * Settings and progress live in one SharedPreferences file; [restart] wipes all of it except the language.
 */
object Game {
    const val TAG = "AgentJones"
    private lateinit var prefs: SharedPreferences
    private lateinit var voice: Voice
    private lateinit var sfx: Sfx
    private lateinit var music: Music

    var chinese by mutableStateOf(false)
        private set
    /** Which of the two Jones voices the player chose: "a" or "b". */
    var voiceId by mutableStateOf("a")
        private set
    var screen by mutableStateOf(Screen.TITLE)
        private set
    var chapterIndex by mutableIntStateOf(0)
        private set
    /** Bumped by [restart]; Main.kt keys the whole scene on it. */
    var generation by mutableIntStateOf(0)
        private set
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

    val chapter: Chapter? get() = Chapters.all.getOrNull(chapterIndex)
    val look: Look get() = director?.look ?: Look.DARK
    val pick: Beat.Pick? get() = director?.current as? Beat.Pick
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
    val note: Beat.Note? get() = (director?.current as? Beat.Note)?.takeIf { it.lines.isNotEmpty() } ?: director?.note
    /** The slot a carried board piece is over (it lights, so the player knows to let go), or null. */
    var hoverSlot by mutableStateOf<String?>(null)
    /** The side of the room the Harness (or a light) has gone to, waiting to be looked at; null: none. */
    var turning by mutableStateOf<com.jamesashley.agentjones.core.Side?>(null)
        private set
    /** Set by the scene: the player has turned to face [turning]. */
    @Volatile var turnFaced = false
    /** The network run up now, even while a line plays over it. */
    val run: Beat.Run? get() = director?.run
    val running: Boolean get() = director?.current is Beat.Run

    private var loop: Job? = null

    fun init(context: Context) {
        prefs = context.getSharedPreferences("agentjones", Context.MODE_PRIVATE)
        voice = Voice(context.applicationContext)
        sfx = Sfx(context.applicationContext)
        music = Music(context.applicationContext)
        chinese = prefs.getString(KEY_LANG, null)?.let { it == "zh" }
            ?: (context.resources.configuration.locales[0].language == "zh")
        voiceId = prefs.getString(KEY_VOICE, "a") ?: "a"
        chapterIndex = prefs.getInt(KEY_CHAPTER, 0)
        Log.i(TAG, "game: chinese=$chinese voice=$voiceId chapter=$chapterIndex")
    }

    val hasProgress get() = chapterIndex > 0

    /** The player's remembered choices (ids from the script), saved as each chapter ends. */
    private fun marks(): Set<String> = prefs.getStringSet(KEY_MARKS, emptySet())?.toSet() ?: emptySet()

    fun setLanguage(zh: Boolean) {
        chinese = zh
        prefs.edit().putString(KEY_LANG, if (zh) "zh" else "en").apply()
    }

    fun setVoice(id: String) {
        voiceId = id
        prefs.edit().putString(KEY_VOICE, id).apply()
    }

    /** Chooses the chapter the title's Begin/Continue starts (all chapters are open). */
    fun selectChapter(i: Int) {
        chapterIndex = i.coerceIn(0, Chapters.all.size - 1)
        prefs.edit().putInt(KEY_CHAPTER, chapterIndex).apply()
    }

    fun openMenu() { if (screen != Screen.PLAYING || paused) return; paused = true; voice.pause(); Log.i(TAG, "menu: open") }
    fun closeMenu() { if (!paused) return; paused = false; voice.resume(); Log.i(TAG, "menu: closed") }

    /** Ends the line being spoken (or typed) now. */
    fun skipLine() {
        if (paused) return
        if (caption != null || typing != null) { skipping = true; voice.skip(); Log.i(TAG, "skip: ${(caption ?: typing)?.id}") }
    }

    /** Starts chapter [i] from its beginning in a freshly built scene; progress is kept at that chapter. */
    fun jumpTo(i: Int) {
        selectChapter(i)
        autoBegin = true
        rebuild()
        Log.i(TAG, "jump: chapter ${i + 1}")
    }

    /** Back to the title, keeping progress at the current chapter. */
    fun toTitle() { rebuild(); Log.i(TAG, "menu: to title") }

    private fun rebuild() {
        loop?.cancel(); loop = null
        voice.stop()
        director = null; caption = null; typing = null; blackout = false; usage = 0f; paused = false; skipping = false
        harnessHere = false; maraHere = false; lapse = null; card = null; turning = null; hoverSlot = null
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

    /** Leaves the title and plays from the start of the saved chapter. */
    fun begin(scope: CoroutineScope) {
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
        val r = d.hop(node)
        Log.i(TAG, "hop: -> $node $r (hunters ${d.hunters})")
        when (r) {
            com.jamesashley.agentjones.core.Director.Hop.MOVED -> sfx.hop()
            com.jamesashley.agentjones.core.Director.Hop.ARRIVED -> { sfx.hop(); sfx.done() }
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

    /** Wipes progress and the voice choice (not the language) and rebuilds the scene at the title. */
    fun restart() {
        loop?.cancel(); loop = null
        voice.stop()
        prefs.edit().remove(KEY_CHAPTER).remove(KEY_VOICE).remove(KEY_MARKS).apply()
        chapterIndex = 0; voiceId = "a"
        director = null; caption = null; typing = null; blackout = false; usage = 0f; paused = false; skipping = false
        harnessHere = false; maraHere = false; lapse = null; card = null; autoBegin = false; turning = null; hoverSlot = null
        screen = Screen.TITLE
        generation++
        Log.i(TAG, "restart: progress wiped")
    }

    fun stop() {
        loop?.cancel(); loop = null
        voice.stop()
        music.stop()
    }

    /** Each frame: the music for where the game is. Dark (no music) between sessions and on the chapter card. */
    fun updateMusic(dt: Float) {
        val track = when (screen) {
            Screen.TITLE -> music.trackFor(Look.DARK)
            Screen.END -> music.trackFor(Look.LIT)
            Screen.PLAYING -> if (blackout || lapse != null || card != null) null else music.trackFor(look)
        }
        music.update(dt, track, caption != null, paused)
    }

    fun pickUp() = sfx.pickUp()

    /** A soft click: a carried piece has come over a slot that will take it. */
    fun tickSoft() = sfx.tick(volume = 0.4f, rate = 1.7f, minGapMs = 0)

    /** How hard a touch of static is. */
    enum class Shock { TICK, SNAP, DISCHARGE }

    /** A touch of static at [at] (root frame): its crackle panned toward where it is, relative to the head. */
    fun shock(at: Vector3, kind: Shock) {
        val eye = com.jamesashley.agentjones.scene.Gaze.eye
        val yaw = com.jamesashley.agentjones.scene.Gaze.yaw
        // The head's right is (cos, 0, -sin) of its heading.
        val pan = if (eye == null) 0f else {
            val dx = at.x - eye.x; val dz = at.z - eye.z
            val d = kotlin.math.hypot(dx, dz).coerceAtLeast(0.05f)
            (dx * kotlin.math.cos(yaw) - dz * kotlin.math.sin(yaw)) / d
        }
        // The thump from the base of the skull when the spatial source is up; otherwise the flat one, centred.
        if (neck?.thump(kind.ordinal) == true) sfx.crackleOnly(kind.ordinal, pan) else sfx.zap(kind.ordinal, pan)
    }

    /** The spatial neck thump (set by the scene once built), or null. */
    var neck: com.jamesashley.agentjones.scene.Neck? = null

    /** The neck thump files, for the scene to load. */
    val neckFiles: List<String> get() = sfx.neckFiles

    /** Set by the scene: a catch or a honeypot discharges at that node. */
    var onCaught: ((String) -> Unit)? = null

    private suspend fun play() {
        while (true) {
            val ch = chapter ?: run { screen = Screen.END; return }
            // The toolbelt carries over from the chapters before.
            val earned = Chapters.all.take(chapterIndex).flatMap { it.beats }.grants()
            val d = Director(ch, earned, marks())
            director = d
            clockBase = Clock.parse(ch.startsAt); clockSince = System.nanoTime()
            harnessHere = false; maraHere = false; turning = null
            tick++
            Log.i(TAG, "chapter ${ch.number} begins")
            card = ch.title
            hold(CARD_MS)
            card = null
            hold(500)
            while (!d.finished) {
                whilePaused()
                val b = d.current ?: break
                tick++
                when (b) {
                    is Beat.Say -> {
                        caption = b.line
                        if (b.line.speaker == Speaker.HARNESS) harnessHere = true
                        if (b.line.speaker == Speaker.MARA) maraHere = true
                        skipping = false
                        voice.play(b.line, chinese, voiceId) ?: hold((Pacing.seconds(b.line, chinese) * 1000).toLong(), skippable = true)
                        skipping = false
                        caption = null
                        hold(250)
                        d.done()
                    }
                    is Beat.Message -> {
                        typing = b.line
                        skipping = false
                        hold((Pacing.seconds(b.line, chinese) * 1000).toLong() + TYPE_MS, skippable = true)
                        skipping = false
                        typing = null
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
                        showLapse(minutes, b.sessions, b.memory)
                        d.done()
                        blackout = false
                    }
                    is Beat.Pick -> {
                        delay(50) // waits for choose()
                        if (autoplay) autoPick(b)
                    }
                    is Beat.Sort -> {
                        delay(50) // waits for sort()
                        if (autoplay) autoSort()
                    }
                    is Beat.Place -> {
                        delay(50) // waits for place()
                        if (autoplay) autoPlace(b)
                    }
                    is Beat.Run -> {
                        delay(50) // waits for hop()
                        if (autoplay) autoHop(b)
                    }
                    is Beat.Ask -> {
                        delay(50) // waits for askUser()
                        if (autoplay) { autoWaited += 50; if (autoWaited > AUTO_WAIT_MS) { autoWaited = 0; askUser() } }
                    }
                    is Beat.Note -> if (b.lines.isEmpty()) d.done() else {
                        // Read the file: long enough for its newest line, never under four seconds.
                        val newest = b.lines.lastOrNull()
                        hold(maxOf(4000L, newest?.let { (Pacing.seconds(it, chinese) * 1000).toLong() + 1500 } ?: 0L), skippable = true)
                        skipping = false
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
                        // Back ahead, he returns to his place beside the player's face.
                        if (b.toward == com.jamesashley.agentjones.core.Side.AHEAD) turning = null
                        d.done()
                    }
                    else -> d.done()
                }
            }
            turning = null
            chapterIndex++
            prefs.edit().putInt(KEY_CHAPTER, chapterIndex).putStringSet(KEY_MARKS, d.marks.toSet()).apply()
        }
    }

    /**
     * The time Jones does not live, shown in the dark: the last session's clock, still for a moment, then ticking,
     * then running away (each tick a click, faster and faster until they smear), then stopping dead on the new time
     * with the span lost under it. The next session's clock starts there.
     */
    private suspend fun showLapse(minutes: Long, sessions: Int = 0, memory: Beat.Memory = Beat.Memory.NONE) {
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
            lapse = LapseView(from, from.plusSeconds(s), minutes, landed = false, sessions = (sessions * s / total).toInt(), sessionsTotal = sessions, memory = memory)
            if (u >= 1.0) break
            delay(16)
        }
        lapse = LapseView(from, to, minutes, landed = true, sessions = sessions, sessionsTotal = sessions, memory = memory)
        sfx.thud()
        delay(LAPSE_HOLD_MS)
        lapse = null
        clockBase = to; clockSince = System.nanoTime()
        delay(700)
    }

    /**
     * Unattended play for testing: `adb shell touch /sdcard/Android/data/com.jamesashley.agentjones/files/autoplay`.
     * At each pick it waits, drops one wrong answer (to run a rebuke), then the right one. Also starts from the title.
     */
    var autoplay = false
        private set
    private var autoWaited = 0L
    private val autoTried = HashSet<String>()

    private fun autoPick(p: Beat.Pick) {
        autoWaited += 50
        if (autoWaited < AUTO_WAIT_MS) return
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
        // Once per belt a wrong tray first, to run a grumble.
        val wrong = Tray.entries.first { it != e.tray && it != Tray.CALENDAR }
        val t = if (autoTried.add("sort-" + (director?.current as? Beat.Sort)?.id)) wrong else e.tray
        filer?.invoke(t) ?: sort(e, t)
    }

    private fun autoPlace(b: Beat.Place) {
        autoWaited += 50
        if (autoWaited < AUTO_WAIT_MS) return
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
        val p = loose.firstOrNull { it.slot != null } ?: return
        placer?.invoke(p, p.slot!!) ?: place(p, p.slot!!)
    }

    private fun autoHop(b: Beat.Run) {
        autoWaited += 50
        if (autoWaited < AUTO_WAIT_MS) return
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

    fun checkAutoplay(context: Context, scope: CoroutineScope) {
        autoplay = context.getExternalFilesDir(null)?.resolve("autoplay")?.exists() == true
        if (!autoplay) return
        Log.i(TAG, "autoplay: on")
        scope.launch { delay(4000); if (screen == Screen.TITLE) begin(scope) }
    }

    const val TAGS = 12
    private const val CARD_MS = 3800L
    /** How long the Harness waits at a side of the room to be looked at before moving on. */
    private const val TURN_MS = 8000L
    private const val AUTO_WAIT_MS = 2500L
    private const val LAPSE_STILL_MS = 1600L
    private const val LAPSE_RUN_MS = 7000.0
    private const val LAPSE_K = 14.0
    private const val LAPSE_HOLD_MS = 3200L
    /** How long the typing takes before reading time starts. */
    private const val TYPE_MS = 900L
    private const val KEY_LANG = "language"
    private const val KEY_VOICE = "voice"
    private const val KEY_CHAPTER = "chapter"
    private const val KEY_MARKS = "marks"
}

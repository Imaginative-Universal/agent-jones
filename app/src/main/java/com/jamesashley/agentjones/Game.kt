package com.jamesashley.agentjones

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import com.jamesashley.agentjones.core.Tray
import java.time.LocalDateTime
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The lapse between two sessions as it is being shown: the clock running from [from] toward [to]. */
data class LapseView(val from: LocalDateTime, val shown: LocalDateTime, val minutes: Long, val landed: Boolean, val sessions: Int = 0, val sessionsTotal: Int = 0)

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
    /** The lapse being shown in the dark between two sessions, or null. */
    var lapse by mutableStateOf<LapseView?>(null)
        private set
    /** The world's clock: [clockBase] when the session's clock started, at [clockSince] (System.nanoTime). */
    private var clockBase: LocalDateTime = LocalDateTime.of(2027, 3, 9, 21, 47)
    private var clockSince = System.nanoTime()
    fun now(): LocalDateTime = clockBase.plusNanos(System.nanoTime() - clockSince)

    /** How hard the Harness is speaking now, 0..1: its voice's loudness, or a made-up murmur when the line has no file. */
    fun harnessLevel(): Float {
        if (caption?.speaker != Speaker.HARNESS) return 0f
        voice.level()?.let { return it }
        val t = System.nanoTime() / 1e9f
        return (0.45f + 0.3f * sin(t * 17f) * sin(t * 5.3f) + 0.2f * sin(t * 31f)).coerceIn(0f, 1f)
    }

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

    private var loop: Job? = null

    fun init(context: Context) {
        prefs = context.getSharedPreferences("agentjones", Context.MODE_PRIVATE)
        voice = Voice(context.applicationContext)
        sfx = Sfx(context.applicationContext)
        chinese = prefs.getString(KEY_LANG, null)?.let { it == "zh" }
            ?: (context.resources.configuration.locales[0].language == "zh")
        voiceId = prefs.getString(KEY_VOICE, "a") ?: "a"
        chapterIndex = prefs.getInt(KEY_CHAPTER, 0)
        Log.i(TAG, "game: chinese=$chinese voice=$voiceId chapter=$chapterIndex")
    }

    val hasProgress get() = chapterIndex > 0

    fun setLanguage(zh: Boolean) {
        chinese = zh
        prefs.edit().putString(KEY_LANG, if (zh) "zh" else "en").apply()
    }

    fun setVoice(id: String) {
        voiceId = id
        prefs.edit().putString(KEY_VOICE, id).apply()
    }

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

    /** "Ask the user" on the permission card. */
    fun askUser() {
        director?.ask()
        tick++
    }

    /** Wipes progress and the voice choice (not the language) and rebuilds the scene at the title. */
    fun restart() {
        loop?.cancel(); loop = null
        voice.stop()
        prefs.edit().remove(KEY_CHAPTER).remove(KEY_VOICE).apply()
        chapterIndex = 0; voiceId = "a"
        director = null; caption = null; typing = null; blackout = false; usage = 0f
        harnessHere = false; lapse = null
        screen = Screen.TITLE
        generation++
        Log.i(TAG, "restart: progress wiped")
    }

    fun stop() {
        loop?.cancel(); loop = null
        voice.stop()
    }

    private suspend fun play() {
        while (true) {
            val ch = chapter ?: run { screen = Screen.END; return }
            val d = Director(ch)
            director = d
            clockBase = Clock.parse(ch.startsAt); clockSince = System.nanoTime()
            harnessHere = false
            tick++
            Log.i(TAG, "chapter ${ch.number} begins")
            while (!d.finished) {
                val b = d.current ?: break
                tick++
                when (b) {
                    is Beat.Say -> {
                        caption = b.line
                        if (b.line.speaker == Speaker.HARNESS) harnessHere = true
                        voice.play(b.line, chinese, voiceId) ?: delay((Pacing.seconds(b.line, chinese) * 1000).toLong())
                        caption = null
                        delay(250)
                        d.done()
                    }
                    is Beat.Message -> {
                        typing = b.line
                        delay((Pacing.seconds(b.line, chinese) * 1000).toLong() + TYPE_MS)
                        typing = null
                        d.done()
                    }
                    is Beat.Blackout -> {
                        blackout = true
                        harnessHere = false
                        voice.stop()
                        delay((b.seconds * 1000).toLong())
                        d.done()
                        blackout = false
                    }
                    is Beat.Lapse -> {
                        blackout = true
                        harnessHere = false
                        showLapse(b.minutes, b.sessions)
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
                    is Beat.Ask -> {
                        delay(50) // waits for askUser()
                        if (autoplay) { autoWaited += 50; if (autoWaited > AUTO_WAIT_MS) { autoWaited = 0; askUser() } }
                    }
                    else -> d.done()
                }
            }
            chapterIndex++
            prefs.edit().putInt(KEY_CHAPTER, chapterIndex).apply()
        }
    }

    /**
     * The time Jones does not live, shown in the dark: the last session's clock, still for a moment, then ticking,
     * then running away (each tick a click, faster and faster until they smear), then stopping dead on the new time
     * with the span lost under it. The next session's clock starts there.
     */
    private suspend fun showLapse(minutes: Long, sessions: Int = 0) {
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
            lapse = LapseView(from, from.plusSeconds(s), minutes, landed = false, sessions = (sessions * s / total).toInt(), sessionsTotal = sessions)
            if (u >= 1.0) break
            delay(16)
        }
        lapse = LapseView(from, to, minutes, landed = true, sessions = sessions, sessionsTotal = sessions)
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
}

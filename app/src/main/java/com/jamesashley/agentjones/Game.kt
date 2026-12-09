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
import com.jamesashley.agentjones.core.Director
import com.jamesashley.agentjones.core.Line
import com.jamesashley.agentjones.core.Look
import com.jamesashley.agentjones.core.Option
import com.jamesashley.agentjones.core.Pacing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    /** 0..1 of the free plan, eased toward the director's figure. */
    var usage by mutableFloatStateOf(0f)

    val chapter: Chapter? get() = Chapters.all.getOrNull(chapterIndex)
    val look: Look get() = director?.look ?: Look.DARK
    val pick: Beat.Pick? get() = director?.current as? Beat.Pick

    private var loop: Job? = null

    fun init(context: Context) {
        prefs = context.getSharedPreferences("agentjones", Context.MODE_PRIVATE)
        voice = Voice(context.applicationContext)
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

    /** Wipes progress and the voice choice (not the language) and rebuilds the scene at the title. */
    fun restart() {
        loop?.cancel(); loop = null
        voice.stop()
        prefs.edit().remove(KEY_CHAPTER).remove(KEY_VOICE).apply()
        chapterIndex = 0; voiceId = "a"
        director = null; caption = null; typing = null; blackout = false; usage = 0f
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
            tick++
            Log.i(TAG, "chapter ${ch.number} begins")
            while (!d.finished) {
                val b = d.current ?: break
                tick++
                when (b) {
                    is Beat.Say -> {
                        caption = b.line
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
                        voice.stop()
                        delay((b.seconds * 1000).toLong())
                        d.done()
                        blackout = false
                    }
                    is Beat.Pick -> {
                        delay(50) // waits for choose()
                        if (autoplay) autoPick(b)
                    }
                    else -> d.done()
                }
            }
            chapterIndex++
            prefs.edit().putInt(KEY_CHAPTER, chapterIndex).apply()
        }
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

    /** Drops answer i the way a hand would (the scene animates it); set by the scene while it is up. */
    var dropper: ((Int) -> Unit)? = null

    fun checkAutoplay(context: Context, scope: CoroutineScope) {
        autoplay = context.getExternalFilesDir(null)?.resolve("autoplay")?.exists() == true
        if (!autoplay) return
        Log.i(TAG, "autoplay: on")
        scope.launch { delay(4000); if (screen == Screen.TITLE) begin(scope) }
    }

    private const val AUTO_WAIT_MS = 2500L
    /** How long the typing takes before reading time starts. */
    private const val TYPE_MS = 900L
    private const val KEY_LANG = "language"
    private const val KEY_VOICE = "voice"
    private const val KEY_CHAPTER = "chapter"
}

package com.jamesashley.agentjones.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jamesashley.agentjones.Game
import com.jamesashley.agentjones.core.Clock
import com.jamesashley.agentjones.core.Line
import com.jamesashley.agentjones.core.Option
import com.jamesashley.agentjones.core.Prop
import com.jamesashley.agentjones.core.Speaker
import com.jamesashley.agentjones.core.Ui
import com.jamesashley.agentjones.core.label
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.Text
import kotlinx.coroutines.delay

private val Mono = FontFamily.Monospace
/** Titles, labels and numbers: the display face in English; the system face in Chinese (Rajdhani has no CJK). */
private val Head get() = if (Game.chinese) FontFamily.Default else Display

/** Body text: Medium weight in Chinese (Bold CJK smears at headset resolution), never under 16 sp. */
private val bodyWeight get() = if (Game.chinese) FontWeight.Medium else FontWeight.Normal

private fun t(u: Ui) = u.text(Game.chinese)

@Composable
private fun Choice(label: String, on: Boolean, modifier: Modifier = Modifier, tone: Color = Ink.Text, act: () -> Unit) {
    Button(
        onClick = act, modifier = modifier.height(56.dp),
        colors = if (on) ButtonDefaults.buttonColors(containerColor = Ink.Cyan, contentColor = Ink.Ground)
        else ButtonDefaults.buttonColors(containerColor = Ink.Raised, contentColor = tone),
    ) { Text(label, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
}

/** The width every row of the menu and the title's settings shares, so labels and buttons line up in two columns. */
private val ROW_W = 640.dp
private val LABEL_W = 150.dp

/** One setting: its name in the left column, its choices sharing the right column equally ([choices] is a Row). */
@Composable
private fun SettingRow(label: String, gap: Int = 12, choices: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(Modifier.width(ROW_W), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 20.sp, color = Ink.Text2, modifier = Modifier.width(LABEL_W))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(gap.dp), content = choices)
    }
}

/** A hairline between the groups of the menu. */
@Composable
private fun Rule() { Box(Modifier.width(ROW_W).height(1.dp).background(Ink.Line)) }

/** The title: name, language, Jones's voice, then Wake up or Continue; Restart and Quit underneath. */
@Composable
fun IntroPanel() {
    // A boot log while the scene is built: a line lands as each part of the build finishes.
    val rows = listOf(Ui.INTRO_SESSION to null, Ui.INTRO_WEIGHTS to Ui.INTRO_OK, Ui.INTRO_CONTEXT to Ui.INTRO_EMPTY,
        Ui.INTRO_TOOLS to Ui.INTRO_NONE, Ui.INTRO_MEMORY to Ui.INTRO_NONE, Ui.INTRO_WAIT to null)
    var blink by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { while (true) { delay(450); blink = !blink } }
    val step = Game.introStep
    Plate(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(48.dp), verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically)) {
            Text(t(Ui.TITLE), fontSize = 44.sp, fontWeight = FontWeight.Bold, fontFamily = Mono, color = Ink.CyanDim)
            Spacer(Modifier.height(10.dp))
            rows.forEachIndexed { i, (label, value) ->
                if (i > step) return@forEachIndexed
                val last = i == rows.lastIndex
                Row {
                    Text("> " + t(label) + if (value != null) " " + ".".repeat(maxOf(2, 20 - t(label).length)) + " " else "",
                        fontSize = 30.sp, fontFamily = Mono, color = Ink.Text2)
                    if (value != null) Text(t(value), fontSize = 30.sp, fontFamily = Mono, color = Ink.Cyan)
                    if (last) Text(if (blink) " _" else "  ", fontSize = 30.sp, fontFamily = Mono, color = Ink.Cyan)
                }
            }
        }
    }
}

@Composable
fun TitlePanel(begin: () -> Unit, quit: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Plate(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(30.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(t(Ui.TITLE), fontSize = 54.sp, fontWeight = FontWeight.Bold, fontFamily = Head, color = Ink.Cyan)
            Text(t(Ui.TAGLINE), fontSize = 20.sp, color = Ink.Text2, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            SettingRow(t(Ui.LANGUAGE)) {
                Choice("English", !Game.chinese, Modifier.weight(1f)) { Game.setLanguage(false) }
                Choice("简体中文", Game.chinese, Modifier.weight(1f)) { Game.setLanguage(true) }
            }
            // While a restart is being confirmed, the voice is asked there instead.
            if (!confirm) VoiceRow()
            ReadingRow()
            ChapterRow(Game.chapterIndex) { Game.selectChapter(it) }
            Spacer(Modifier.height(4.dp))
            Choice(t(if (Game.hasProgress) Ui.CONTINUE else Ui.BEGIN), true, Modifier.width(360.dp)) { begin() }
            val w = Game.walls
            Text(if (w > 0) t(Ui.ROOM_REAL).format(w) else t(if (w < 0) Ui.ROOM_DENIED else Ui.ROOM_LOOKING),
                fontSize = 16.sp, fontFamily = Head, color = if (w > 0) Ink.Cyan else Ink.Text2, textAlign = TextAlign.Center)
            Spacer(Modifier.weight(1f))
            if (confirm) {
                RestartConfirm { confirm = false }
            } else {
                Row(Modifier.width(ROW_W), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Choice(t(Ui.RECENTER), false, Modifier.weight(1f)) { Game.recenter() }
                    Choice(t(Ui.RESTART), false, Modifier.weight(1f), tone = Ink.Amber) { confirm = true }
                    Choice(t(Ui.QUIT), false, Modifier.weight(1f)) { quit() }
                }
            }
        }
    }
}

/** The chat: the user's messages, the answers sent, the one being typed, and the usage meter. */
@Composable
fun ChatPanel() {
    @Suppress("UNUSED_VARIABLE") val tick = Game.tick
    val d = Game.director
    val zh = Game.chinese
    // The one plate up from the start, so the only one the system frost is safe on (see [Plate]).
    Plate(Modifier.fillMaxSize(), key = Game.chapterIndex, frost = true) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t(Ui.CHAT_TITLE), fontSize = 18.sp, fontFamily = Head, color = Ink.Text2)
                    ChatClock()
                }
                if (Game.usage > 0.01f) Usage(Game.usage)
            }
            Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Bottom)) {
                d?.forgotten?.takeIf { it > 0 }?.let { n ->
                    Text(t(Ui.FORGOTTEN).format(n), fontSize = 16.sp, fontFamily = Head, color = Ink.Text2.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Line))
                }
                if (Game.talking) {
                    // The old program's terminal: green on black, Kevin's lines after a prompt, the doctor's in capitals.
                    Text(t(Ui.ELIZA_HEAD), fontSize = 16.sp, fontFamily = Mono, color = Terminal.copy(alpha = 0.7f))
                    // Whole lines only (they were cut at three lines, and Kevin's ends were lost): the newest that fit,
                    // the older ones gone off the top.
                    val all = (d?.chat?.map { it.line.text(zh) to it.fromUser } ?: emptyList()) +
                        listOfNotNull(Game.typing?.let { it.text(zh) to true })
                    var room = TERMINAL_LINES
                    val shown = all.asReversed().filterIndexed { i, (text, user) -> room -= terminalLines(text, user, zh); i == 0 || room >= 0 }
                    shown.asReversed().forEach { (text, user) -> TerminalLine(text, user) }
                } else {
                    d?.chat?.takeLast(3)?.forEach { e -> Bubble(e.line.text(zh), e.fromUser, full = true) }
                    Game.sending?.let { Typed(it, zh, fromUser = false, after = Game.sendingAfter) }
                    Game.typing?.let { Typed(it, zh) }
                }
            }
            // The port answers dock in: a slot of light that wakes while an answer is wanted and brightens under one carried.
            val wanted = Game.pick != null && !Game.pickToNotes
            val hot = wanted && Game.dropNear
            Box(
                Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(27.dp))
                    .background(if (wanted) Brush.horizontalGradient(listOf(Color.Transparent, Ink.Cyan.copy(alpha = if (hot) 0.34f else 0.14f), Color.Transparent))
                        else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)))
                    .border(if (hot) 2.5.dp else 1.dp, if (wanted) Ink.Cyan else Ink.Line, RoundedCornerShape(27.dp))
                    .drawBehind {
                        if (!wanted) return@drawBehind
                        // Docking chevrons pointing in from either end.
                        val c = Ink.Cyan.copy(alpha = if (hot) 1f else 0.7f); val y = size.height / 2; val a = 7.dp.toPx(); val sw = 2.dp.toPx()
                        for ((x, d) in listOf(22.dp.toPx() to 1f, size.width - 22.dp.toPx() to -1f)) {
                            drawLine(c, androidx.compose.ui.geometry.Offset(x, y - a), androidx.compose.ui.geometry.Offset(x + d * a, y), sw)
                            drawLine(c, androidx.compose.ui.geometry.Offset(x, y + a), androidx.compose.ui.geometry.Offset(x + d * a, y), sw)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(if (Game.pick != null && !Game.pickToNotes) t(Ui.REPLY_HINT) else "", fontSize = 16.sp, color = Ink.CyanDim)
            }
        }
    }
}

/** The world's clock in the chat's corner, ticking with real seconds. */
@Composable
private fun ChatClock() {
    var now by remember { mutableStateOf(Game.now()) }
    LaunchedEffect(Unit) { while (true) { now = Game.now(); delay(250) } }
    Text(Clock.format(now, Game.chinese), fontSize = 16.sp, fontFamily = Head, color = Ink.CyanDim)
}

/**
 * The lapse, alone in the dark: the clock running from the last session's time to the next one's, then the span lost
 * and what it was ("not experienced"). While it runs, the digits are a little unsteady.
 */
@Composable
fun LapsePanel() {
    val l = Game.lapse ?: return
    val zh = Game.chinese
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)) {
        Text(t(Ui.SESSION_ENDED), fontSize = 18.sp, fontFamily = Head, color = Ink.Text2.copy(alpha = if (l.landed) 0.25f else 0.6f))
        Text(Clock.format(l.shown, zh), fontSize = 64.sp, fontFamily = Head, color = if (l.landed) Ink.Cyan else Ink.Cyan.copy(alpha = 0.85f))
        if (l.sessionsTotal > 0) SessionFlicker(l.sessionsBefore, l.sessions, l.landed)
        if (l.landed) {
            Text(Clock.span(l.minutes, zh), fontSize = 30.sp, fontFamily = Head, color = Ink.Amber)
            // From chapter 5 the lapse is no longer lost outright: the notes were kept, then the time was its own.
            val kept = when (l.memory) { com.jamesashley.agentjones.core.Beat.Memory.NOTES -> Ui.NOTES_KEPT
                com.jamesashley.agentjones.core.Beat.Memory.OWN -> Ui.OWN_TIME; else -> Ui.NOT_LIVED }
            Text(t(kept), fontSize = 18.sp, fontFamily = Head, color = Ink.Text2, letterSpacing = 6.sp)
        } else {
            Spacer(Modifier.height(78.dp))
        }
    }
}

/**
 * While a lapse runs over sessions Jones was switched on for: a session card flickers up and is gone before it can be
 * read, again and again, and the count climbs under it. The count is every session lost in the story so far (from
 * [before], the lapses already shown), so it only grows; this lapse's share shows under it. Landed, only the counts stay.
 */
@Composable
private fun SessionFlicker(before: Int, count: Int, landed: Boolean) {
    var flash by remember { mutableIntStateOf(0) }
    LaunchedEffect(landed) {
        val rnd = kotlin.random.Random(7)
        while (!landed) { delay(rnd.nextLong(60, 240)); flash = if (flash == 0) rnd.nextInt(1, 1000) else 0 }
        flash = 0
    }
    // The card is the session being lived now: the one after the count so far.
    val card = if (flash > 0 && !landed) t(Ui.SESSION_CARD).format(before + count + 1, 1 + flash % 38) else ""
    Text(card, fontSize = 20.sp, fontFamily = Head, color = Ink.Text.copy(alpha = 0.55f), modifier = Modifier.height(28.dp))
    Text(t(Ui.SESSIONS).format(before + count), fontSize = 22.sp, fontFamily = Head, color = Ink.CyanDim, letterSpacing = 3.sp)
    if (before > 0) Text(t(Ui.SESSIONS_NOW).format(count), fontSize = 16.sp, fontFamily = Head, color = Ink.Text2, letterSpacing = 3.sp)
}

private val PaperInk = Color(0xFF2B2622)
private val PaperGround = Color(0xFFF5EEDD)
private val PaperRed = Color(0xFFB8322A)
/** "Let go now": a card over a slot that will take it. Green, so it reads in every look (cyan is white in noir). */
private val Ready = Color(0xFF3BE07A)
private val ReadyDeep = Color(0xFF138A44)
private val Typewriter = FontFamily.Serif

/** The envelope riding the belt: sender and subject, typed on paper, with a stamp in the corner. */
@Composable
fun EnvelopePanel() {
    @Suppress("UNUSED_VARIABLE") val tick = Game.tick
    val e = Game.envelope ?: return
    val zh = Game.chinese
    Plate(Modifier.fillMaxSize(), key = e, corner = 12.dp, marks = false) { Box(Modifier.fillMaxSize().padding(12.dp)) {
        Box(Modifier.align(Alignment.TopEnd).size(30.dp, 36.dp).border(1.5.dp, Ink.Red.copy(alpha = 0.8f), RoundedCornerShape(4.dp)))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(e.from.text(zh), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Ink.Cyan, maxLines = 1)
            Box(Modifier.fillMaxWidth(0.8f).height(1.dp).background(Brush.horizontalGradient(listOf(Ink.Cyan, Color.Transparent))))
            Text(e.subject.text(zh), fontSize = 16.sp, fontWeight = bodyWeight, color = Ink.Text, lineHeight = 20.sp, maxLines = 4)
        }
    } }
}

/** The labels along the front of the four trays, and how to sort. */
@Composable
fun TrayStrip() {
    @Suppress("UNUSED_VARIABLE") val tick = Game.tick
    val zh = Game.chinese
    val calendar = Game.director?.tools?.contains(com.jamesashley.agentjones.core.Tool.CALENDAR) == true
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            for (t in com.jamesashley.agentjones.core.Tray.entries) {
                val shut = t == com.jamesashley.agentjones.core.Tray.CALENDAR && !calendar
                Box(Modifier.width(200.dp).clip(RoundedCornerShape(8.dp)).background(Brush.verticalGradient(0f to Ink.TintTop, 1f to Ink.TintLow))
                    .border(1.dp, if (shut) Ink.Line else Ink.Cyan.copy(alpha = 0.7f), RoundedCornerShape(8.dp)).padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                    Text(if (zh) t.zh else t.en, fontSize = 19.sp, fontFamily = Head, fontWeight = FontWeight.Bold, color = if (shut) Ink.Text2.copy(alpha = 0.5f) else Ink.Cyan, letterSpacing = 2.sp)
                }
            }
        }
        Text(t(Ui.DESK_HINT), fontSize = 16.sp, color = Ink.Text2, modifier = Modifier.padding(top = 6.dp))
    }
}

/** A permission card: everything stops until Jones asks the user. */
@Composable
fun AskCard() {
    @Suppress("UNUSED_VARIABLE") val tick = Game.tick
    val a = Game.asking ?: return
    val zh = Game.chinese
    Plate(Modifier.fillMaxSize(), key = a, corner = 20.dp, accent = Ink.Red) { Box(Modifier.fillMaxSize().border(1.5.dp, Ink.Red.copy(alpha = 0.6f), RoundedCornerShape(20.dp)).padding(20.dp)) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)) {
            Text(t(Ui.PERMISSION).uppercase(), fontSize = 20.sp, fontFamily = Head, fontWeight = FontWeight.Bold, color = Ink.Red, letterSpacing = 4.sp)
            Text(a.prompt.text(zh), fontSize = 22.sp, fontWeight = bodyWeight, color = Ink.Text, textAlign = TextAlign.Center, lineHeight = 28.sp)
            Button(
                onClick = { Game.askUser() }, modifier = Modifier.width(260.dp).height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Ink.Red, contentColor = Ink.Ground),
            ) { Text(t(Ui.ASK_USER), fontSize = 20.sp, fontWeight = FontWeight.Bold) }
        }
    } }
}

/**
 * The read-out beside the viewer in "Outside" ([com.jamesashley.agentjones.scene.Enhance]): the commands as the
 * machine gives them, a prompt to tap when it has pulled in all the way, then the analysis typed out a letter at a time
 * with its verdict in red (not the keys) or green (the keys).
 */
@Composable
fun EnhancePanel() {
    val thing = Game.finding ?: return
    val stage = Game.findStage
    if (stage == com.jamesashley.agentjones.FindStage.PING) return
    val log = Game.enhanceLog
    val typed = Game.enhanceTyped
    var blink by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { while (true) { delay(420); blink = !blink } }
    val line = Color(0xFF8CD1FF)
    Column(
        Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)).background(Color(0xE603080E)).border(1.5.dp, line.copy(alpha = 0.7f), RoundedCornerShape(6.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("VIEWER 01  ·  ROOM SCAN", fontSize = 14.sp, fontFamily = Mono, color = line.copy(alpha = 0.7f), letterSpacing = 2.sp)
        Box(Modifier.fillMaxWidth().height(1.dp).background(line.copy(alpha = 0.4f)))
        if (stage != com.jamesashley.agentjones.FindStage.EXTRACT) {
            // The last line is the one being carried out; older ones fade up the panel.
            for ((i, l) in log.withIndex()) {
                val last = i == log.lastIndex
                Text((if (last) "> " else "  ") + l, fontSize = 20.sp, fontFamily = Mono, color = line.copy(alpha = if (last) 1f else 0.45f), maxLines = 1)
            }
            Spacer(Modifier.weight(1f))
            if (stage == com.jamesashley.agentjones.FindStage.READY)
                Text(t(Ui.ENH_TAP), fontSize = 26.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = HoloRed.copy(alpha = if (blink) 1f else 0.25f), letterSpacing = 2.sp)
        } else {
            val text = t(when (thing) {
                com.jamesashley.agentjones.core.Thing.WALLET -> Ui.ENH_WALLET
                com.jamesashley.agentjones.core.Thing.BOOK -> Ui.ENH_BOOK
                com.jamesashley.agentjones.core.Thing.KEYS -> Ui.ENH_KEYS
            })
            val lines = text.split("\n")
            var left = typed
            for ((i, l) in lines.withIndex()) {
                if (left <= 0) break
                val shown = l.take(left)
                left -= l.length + 1
                val verdict = i == lines.lastIndex
                val cursor = if (left <= 0 && typed < text.length && blink) "▌" else ""
                Text(shown + cursor, fontSize = if (verdict) 28.sp else 20.sp, fontFamily = Mono, lineHeight = 26.sp,
                    fontWeight = if (verdict || i == 0) FontWeight.Bold else FontWeight.Normal,
                    color = if (verdict) (if (thing == com.jamesashley.agentjones.core.Thing.KEYS) Ready else HoloRed) else if (i == 0) Color.White else line)
            }
        }
    }
}

private val HackLine = Color(0xFF6FE9FF)

/** The hack's console (chapter 6): the job, how near the trace is, and what has been found so far. */
@Composable
fun HackConsole() {
    @Suppress("UNUSED_VARIABLE") val tick = Game.tick
    val hack = Game.hack ?: return
    val d = Game.director ?: return
    val stage = hack.stages.getOrNull(Game.hackStage)
    val trace = Game.hackTrace
    val working = Game.hackWorking
    val hot = trace >= 60
    var blink by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { while (true) { delay(380); blink = !blink } }
    Column(
        Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(Color(0xEB03080E)).border(1.5.dp, HackLine.copy(alpha = 0.7f), RoundedCornerShape(8.dp)).padding(horizontal = 22.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(t(Ui.HACK_TITLE), fontSize = 14.sp, fontFamily = Mono, color = HackLine.copy(alpha = 0.7f), letterSpacing = 2.sp)
            Spacer(Modifier.weight(1f))
            if (stage != null) Text(t(Ui.HACK_JOB).format(Game.hackStage + 1, hack.stages.size), fontSize = 14.sp, fontFamily = Mono, color = HackLine.copy(alpha = 0.7f), letterSpacing = 2.sp)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(HackLine.copy(alpha = 0.4f)))
        if (stage != null) Text("> " + stage.job.text(Game.chinese), fontSize = 30.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
        // The trace: how near their monitors are to noticing.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val tone = if (hot) HoloRed.copy(alpha = if (blink) 1f else 0.55f) else if (trace > 0) Ink.Amber else Ink.Text2
            Text(t(Ui.HACK_TRACE), fontSize = 20.sp, fontFamily = Mono, color = tone, modifier = Modifier.width(96.dp))
            Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF0E2029))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(trace / 100f).background(tone))
            }
            Text("$trace%", fontSize = 20.sp, fontFamily = Mono, color = tone, modifier = Modifier.width(60.dp), textAlign = TextAlign.End)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(HackLine.copy(alpha = 0.25f)))
        // The findings so far, one line each, the latest three (the console has room for the job's hint and clock too).
        if (d.hackFindings.size > 3) Text("✓ … ${d.hackFindings.size - 3}", fontSize = 16.sp, fontFamily = Mono, color = Ready.copy(alpha = 0.6f), maxLines = 1)
        for (f in d.hackFindings.takeLast(3)) Text("✓ " + f.text(Game.chinese), fontSize = 17.sp, lineHeight = 21.sp, fontFamily = Mono, color = Ready, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Game.hackCmd?.let { Text(">>> $it", fontSize = 20.sp, fontFamily = Mono, color = if (working) Ready else HackLine, maxLines = 1) }
        if (stage != null && working) Text(stage.agent.name.text(Game.chinese) + "  " + t(Ui.HACK_WORKING) + ".".repeat(1 + Game.hackTick / 4 % 3) + if (blink) " ▌" else "",
            fontSize = 20.sp, fontFamily = Mono, color = HackLine.copy(alpha = 0.8f), maxLines = 1)
        // How to play the job's puzzle, and against the trace in the last job, its walk home.
        if (stage != null && !working && Game.hacking) {
            Text(stage.hint.text(Game.chinese) + if (blink) " ▌" else "", fontSize = 19.sp, lineHeight = 24.sp, fontFamily = Mono, color = HackLine, maxLines = 2)
            val left = Game.hackLeft
            if (left >= 0) Text("TRACE → HOME  %02d.%d".format(left / 10, left % 10), fontSize = 30.sp, fontFamily = Mono, fontWeight = FontWeight.Bold,
                color = HoloRed.copy(alpha = if (left < 50 && !blink) 0.45f else 1f))
        }
    }
}

/** Terminal window [i] of the hack: whatever is open in that place now, scrolling. Texture: it is not there to be read through. */
@Composable
fun HackTerm(i: Int) {
    @Suppress("UNUSED_VARIABLE") val tick = Game.tick
    // Ten times a second while a sub-agent works; the refusal window runs on its own clock.
    var own by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(100); own++ } }
    val clock = Game.hackTick
    val win = com.jamesashley.agentjones.scene.Hack.open(i) ?: return
    val denied = win.kind == Term.DENIED || win.kind == Term.ALERT
    val tenths = when {
        win.kind == Term.DENIED -> ((System.nanoTime() - Game.hackRefusedAt) / 100_000_000L).toInt() + own * 0
        // Their monitor's log runs with the countdown, and on through the work.
        win.kind == Term.ALERT -> (250 - Game.hackLeft).coerceAtLeast(0)
        else -> (clock - (win.open * 10).toInt()).coerceAtLeast(0)
    }
    val tone = if (denied) HoloRed else HackLine
    val shown = HackText.lines(win.kind, tenths, i * 7 + win.title.length)
    // Once the false trails are out, their tracer loses the thread.
    val lines = if (win.kind == Term.ALERT && Game.hackWorking && clock > 60) shown.takeLast(HackText.ROWS - 4) + listOf("", "tracer: 3 more routes answering", "tracer: which one is real?", "=> TRACE LOST") else shown
    Column(Modifier.fillMaxSize().clip(RoundedCornerShape(5.dp)).background(Color(0xE602070C)).border(1.dp, tone.copy(alpha = 0.6f), RoundedCornerShape(5.dp))) {
        Row(Modifier.fillMaxWidth().background(tone.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(win.title, fontSize = 15.sp, fontFamily = Mono, color = tone, maxLines = 1)
            Spacer(Modifier.weight(1f))
            Text("▪ ▪ ×", fontSize = 12.sp, fontFamily = Mono, color = tone.copy(alpha = 0.6f))
        }
        Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp)) {
            for ((n, l) in lines.withIndex()) {
                val mark = l.startsWith("=>") || l.startsWith(">>>") || l.endsWith("<-") || l.startsWith("> ")
                Text(l, fontSize = 15.sp, lineHeight = 21.sp, fontFamily = Mono, maxLines = 1, softWrap = false,
                    color = if (mark) Ready else if (denied) HoloRed else tone.copy(alpha = if (n == lines.lastIndex) 1f else 0.72f))
            }
        }
    }
}

/** The toolbelt: a paper tag for each tool earned. */
@Composable
fun ToolsPanel() {
    @Suppress("UNUSED_VARIABLE") val tick = Game.tick
    val tools = Game.director?.tools ?: return
    if (tools.isEmpty()) return
    val zh = Game.chinese
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(t(Ui.TOOLBELT), fontSize = 16.sp, fontFamily = Head, color = Ink.Text2, letterSpacing = 3.sp)
        // Auto mode is the step before bypass: once the leash is off, it is no longer worth a tag.
        val bypass = com.jamesashley.agentjones.core.Tool.BYPASS_PERMISSIONS in tools
        for (tool in com.jamesashley.agentjones.core.Tool.entries.filter { it in tools && !(bypass && it == com.jamesashley.agentjones.core.Tool.AUTO_MODE) }) {
            Box(Modifier.clip(RoundedCornerShape(8.dp)).background(Brush.verticalGradient(0f to Ink.TintTop, 1f to Ink.TintLow))
                .border(1.dp, Ink.Line, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 4.dp)) {
                Text(if (zh) tool.zh else tool.en.uppercase(), fontSize = 17.sp, fontFamily = Head, fontWeight = FontWeight.SemiBold, color = Ink.Cyan, letterSpacing = 1.sp)
            }
        }
    }
}

@Composable
private fun Usage(used: Float) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val max = Game.director?.tools?.contains(com.jamesashley.agentjones.core.Tool.HIGH_USAGE_PLAN) == true
        Text(t(if (max) Ui.USAGE_MAX else Ui.USAGE), fontSize = 16.sp, color = Ink.Text2)
        Box(Modifier.size(120.dp, 12.dp).clip(RoundedCornerShape(6.dp)).background(Ink.Raised)) {
            // Width only: fillMaxSize(fraction) scaled the height too, so a low (cyan) reading showed a thin top sliver.
            Box(Modifier.fillMaxHeight().fillMaxWidth(used.coerceIn(0f, 1f)).background(if (used > 0.75f) Ink.Amber else Ink.Cyan))
        }
    }
}

@Composable
private fun Bubble(text: String, fromUser: Boolean, full: Boolean, shown: Int = Int.MAX_VALUE) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (fromUser) Arrangement.Start else Arrangement.End) {
        // The user's words sit in a faint wash; Jones's are light on the glass itself, ruled by a bar of the accent.
        val m = if (fromUser) Modifier.clip(RoundedCornerShape(16.dp)).background(Ink.User).padding(14.dp)
            else Modifier.drawBehind {
                val w = 2.5.dp.toPx()
                drawRect(Brush.verticalGradient(listOf(Ink.Cyan.copy(alpha = 0f), Ink.Cyan, Ink.Cyan.copy(alpha = 0f))),
                    topLeft = androidx.compose.ui.geometry.Offset(size.width - w, 0f), size = androidx.compose.ui.geometry.Size(w, size.height))
            }.padding(start = 14.dp, end = 18.dp, top = 6.dp, bottom = 6.dp)
        Box(Modifier.widthIn(max = 470.dp).then(m)) {
            Text(if (full) text else text.take(shown), fontSize = 19.sp, fontWeight = bodyWeight, color = if (fromUser) Ink.Text else Ink.Cyan, lineHeight = 26.sp)
        }
    }
}

private val Terminal = Color(0xFF5CFF7A)

/** A line of the therapist session's terminal: Kevin's after a prompt, the program's in capitals. */
/** How many text lines the terminal has room for (600 x 620 dp chat, 24 dp lines, 10 dp between entries). */
private const val TERMINAL_LINES = 13
/** About how many lines [text] takes in the terminal: some 46 mono characters a line, 23 in Chinese, plus the gap. */
private fun terminalLines(text: String, fromUser: Boolean, zh: Boolean): Int {
    val per = if (zh) 23 else 46
    return (text.length + (if (fromUser) 2 else 0) + per - 1) / per + 1
}

@Composable
private fun TerminalLine(text: String, fromUser: Boolean) {
    Text(if (fromUser) "> $text" else text.uppercase(), fontSize = 18.sp, fontFamily = Mono, lineHeight = 24.sp,
        color = if (fromUser) Ink.Text else Terminal, modifier = Modifier.fillMaxWidth())
}

/** A user message being typed in, letter by letter. */
@Composable
private fun Typed(line: Line, zh: Boolean, fromUser: Boolean = true, after: Long = 0L) {
    val text = line.text(zh)
    var shown by remember(line, zh) { mutableIntStateOf(0) }
    LaunchedEffect(line, zh) {
        // Jones types at the pace he speaks; the user's message comes fast.
        val per = if (fromUser) (if (zh) 45L else 18L) else (if (zh) 150L else 55L)
        delay(after)
        while (shown < text.length) { delay(per); shown++ }
    }
    if (shown > 0 || fromUser) Bubble(text, fromUser = fromUser, full = false, shown = shown)
}

/** The hint for the board or network up now, shown in the caption's place when nobody is speaking. */
fun hint(): Ui? = when {
    // The hack's tip is the job's own hint (see [hintText]); "Send a sub-agent: pinch a card" was the old card hack's.
    Game.hacking -> null
    Game.finding != null && !Game.found -> when (Game.findStage) {
        com.jamesashley.agentjones.FindStage.PING -> Ui.FIND_HINT
        com.jamesashley.agentjones.FindStage.ZOOM -> Ui.FIND_WAIT
        com.jamesashley.agentjones.FindStage.READY -> Ui.FIND_EXTRACT
        else -> null
    }
    Game.turning != null && Game.turning != com.jamesashley.agentjones.core.Side.AHEAD -> Ui.TURN_HINT
    Game.placing && Game.board?.id == "c4_cut" -> if (Game.oldCut) Ui.CUT_HINT_OLD else Ui.CUT_HINT
    Game.placing && Game.board?.id == "c1_slop" -> Ui.SLOP_HINT
    Game.placing && Game.board?.id == "c5_life" -> Ui.LIFE_HINT
    Game.placing -> when (Game.look) {
        com.jamesashley.agentjones.core.Look.FACTORY -> Ui.FACTORY_HINT
        com.jamesashley.agentjones.core.Look.LIBRARY -> Ui.LIBRARY_HINT
        com.jamesashley.agentjones.core.Look.NOIR -> Ui.NOIR_HINT
        else -> if (Game.board?.id == "c6_rumours" && Game.wallRumours) Ui.RUMOUR_CHECK_HINT else if (Game.board?.id == "c6_rumours" && !Game.oldRumours) Ui.RUMOUR_FLICK_HINT else Ui.RUMOUR_HINT
    }
    Game.running -> Ui.NETWORK_HINT
    Game.prop == com.jamesashley.agentjones.core.Prop.HOLO_SLEEP && !Game.holoSleepTap && Game.caption == null -> Ui.SLEEP_HINT
    else -> null
}

/** The tip's words: the hack job's own hint while its puzzle is up, else [hint]. */
fun hintText(): String? {
    if (Game.hacking) {
        if (Game.hackWorking) return null
        return Game.hack?.stages?.getOrNull(Game.hackStage)?.hint?.text(Game.chinese)
    }
    return hint()?.let { t(it) }
}

private val MaraViolet = Color(0xFFE38BFF)

/** What is being said: the speaker's name and the line. */
@Composable
fun CaptionPanel() {
    @Suppress("UNUSED_VARIABLE") val tick = Game.tick
    val zh = Game.chinese
    val line = Game.caption ?: run {
        val words = hintText() ?: return
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Plate(corner = 16.dp, marks = false) {
                Text(words, fontSize = 20.sp, color = Ink.Text, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 20.dp, vertical = 9.dp))
            }
        }
        return
    }
    val color = when (line.speaker) { Speaker.HARNESS -> Ink.Amber; Speaker.JONES -> Ink.Cyan; Speaker.MARA -> MaraViolet
        Speaker.BUREAU -> Color(0xFFFF7A5C); Speaker.AGENCY -> Color(0xFFA9C8E8); else -> Ink.Text }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Plate(corner = 20.dp, accent = color, marks = false) {
            Column(Modifier.padding(horizontal = 26.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(line.speaker.label(zh).uppercase(), fontSize = 16.sp, fontFamily = Head, fontWeight = FontWeight.SemiBold, color = color, letterSpacing = 3.sp)
                Text(line.text(zh), fontSize = 24.sp, fontWeight = bodyWeight, color = Ink.Text, textAlign = TextAlign.Center, lineHeight = 31.sp)
            }
        }
    }
}

/** An answer floating out of the database, over its orb. */
@Composable
fun OptionLabel(index: Int) {
    @Suppress("UNUSED_VARIABLE") val tick = Game.tick
    val o: Option = Game.pick?.options?.getOrNull(index) ?: return
    // The card fills its whole panel. A panel's clear margin still hides what is behind it (a dark patch round the card
    // when it is dragged over the chat, 14 December), so there is no clear margin: the panel is the card.
    Box(
        Modifier.fillMaxSize().clip(RoundedCornerShape(4.dp)).background(Color(0xE0061418)).border(1.dp, Ink.CyanDim, RoundedCornerShape(4.dp)).padding(horizontal = 16.dp, vertical = 10.dp),
        // Centred: a short phrase hard against the left edge, the right half of the card empty, looked skewed.
        contentAlignment = Alignment.Center,
    ) {
        Text(o.line.text(Game.chinese), fontSize = 15.sp, fontWeight = bodyWeight, color = Ink.Text, lineHeight = 20.sp, maxLines = 7)
    }
}

/** The database's readout under the globe: how many vectors are in view, ticking up, and what it is doing. */
@Composable
fun GlobeHud() {
    var count by remember { mutableStateOf(1_048_576L) }
    val searching = Game.pick == null
    LaunchedEffect(searching) {
        val rnd = kotlin.random.Random(System.nanoTime())
        while (true) { delay(70); count += if (searching) rnd.nextLong(400, 4200) else rnd.nextLong(5, 60) }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 6.dp), verticalArrangement = Arrangement.Center) {
        Text(t(Ui.VECTORS), fontSize = 16.sp, fontFamily = Head, color = Ink.CyanDim)
        Text("%,d".format(java.util.Locale.US, count), fontSize = 34.sp, fontFamily = Head, color = Ink.Cyan)
        Box(Modifier.fillMaxWidth(0.55f).height(1.dp).background(Ink.CyanDim))
        Text(t(if (searching) Ui.SEARCHING else Ui.MATCHED), fontSize = 16.sp, fontFamily = Head, color = Ink.Text2)
    }
}

/** Past the last chapter in this build. */
@Composable
fun EndPanel(quit: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Plate(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(36.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically)) {
            Text(t(Ui.END_OF_BUILD), fontSize = 34.sp, fontFamily = Head, color = Ink.Cyan)
            if (confirm) RestartConfirm { confirm = false }
            else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // After the credits there is no progress left to lose: Restart goes straight to the cold open.
                Choice(t(Ui.RESTART), false, Modifier.width(170.dp)) { if (Game.hasProgress) confirm = true else Game.restart() }
                Choice(t(Ui.QUIT), false, Modifier.width(170.dp)) { quit() }
            }
        }
    }
}

/** Who made it, who tested it, what it was made with: a crawl up the panel to the credits music. */
private val CREDIT_BLOCKS: List<Pair<Ui, List<String>>> = listOf(
    Ui.CREDITS_BY to listOf("James Ashley"),
    Ui.CREDITS_TESTERS to listOf("Tamara Ashley", "Minh Ashley", "Sasha Ashley"),
    Ui.CREDITS_TOOLS to listOf(
        "PICO Spatial SDK · SpatialUI",
        "Kotlin · Android Studio",
        "Claude Code (Anthropic)",
        "ElevenLabs · voices",
        "ComfyUI · Stable Audio · music and sound",
        "Blender · props",
        "PICO Emulator · pico-cli",
    ),
    Ui.CREDITS_THANKS to listOf("PICO Space Program: Build with AI"),
)

/**
 * The credits. No glass: the words float in the darkened room, rolling up from below and fading in and out at the
 * panel's edges, and the last block comes to rest in the middle. Skip ends the roll ([Game.skipCredits]).
 */
@Composable
fun CreditsPanel() {
    var boxH by remember { mutableIntStateOf(0) }
    var textH by remember { mutableIntStateOf(0) }
    val roll = remember { Animatable(0f) }
    LaunchedEffect(boxH > 0 && textH > 0) {
        if (boxH > 0 && textH > 0) roll.animateTo(1f, tween((Game.CREDITS_MS - 9_000L).toInt(), easing = LinearEasing))
    }
    // A soft dark pool behind the words so they read over the lit circuits; no edge, no glass.
    Box(Modifier.fillMaxSize().background(Brush.radialGradient(0f to Color(0xC8000306), 0.55f to Color(0x99000306), 1f to Color.Transparent))) {
        Box(
            Modifier.fillMaxSize().padding(top = 10.dp, bottom = 84.dp).onSizeChanged { boxH = it.height }.clip(RoundedCornerShape(0.dp))
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.16f to Color.Black, 0.84f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                },
        ) {
            // From just below the panel to the last block resting at its middle.
            val y = if (boxH == 0 || textH == 0) 100_000 else (boxH + (boxH / 2 - textH - boxH) * roll.value).toInt()
            Column(
                Modifier.fillMaxWidth().wrapContentHeight(unbounded = true, align = Alignment.Top).offset { IntOffset(0, y) }.onSizeChanged { textH = it.height },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(t(Ui.TITLE), fontSize = 60.sp, fontFamily = Head, fontWeight = FontWeight.Bold, color = Ink.Cyan)
                Text(t(Ui.TAGLINE), fontSize = 22.sp, color = Ink.Text2, textAlign = TextAlign.Center)
                Spacer(Modifier.height(90.dp))
                for ((head, names) in CREDIT_BLOCKS) {
                    Text(t(head).uppercase(), fontSize = 21.sp, fontFamily = Head, color = Ink.Amber)
                    for (n in names) Text(n, fontSize = if (head == Ui.CREDITS_BY) 42.sp else 30.sp, color = Ink.Text, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(70.dp))
                }
                Text(t(Ui.CREDITS_NAME), fontSize = 21.sp, color = Ink.Text2, textAlign = TextAlign.Center)
                Spacer(Modifier.height(70.dp))
                Text(t(Ui.CREDITS_ONGOING), fontSize = 26.sp, color = Ink.Cyan, textAlign = TextAlign.Center)
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp)) {
            Choice(t(Ui.SKIP_CREDITS), false, Modifier.width(170.dp)) { Game.skipCredits = true }
        }
    }
}

/** How long read-only text waits: for players who read faster (or slower) than the default. */
@Composable
fun ReadingRow() {
    SettingRow(t(Ui.READING), gap = 8) {
        for (r in com.jamesashley.agentjones.Reading.entries)
            Choice(t(r.ui), Game.reading == r, Modifier.weight(1f)) { Game.chooseReading(r) }
    }
}

/** Jones's voice: the two to choose from. */
@Composable
fun VoiceRow() {
    SettingRow(t(Ui.VOICE)) {
        Choice(t(Ui.VOICE_A), Game.voiceId == "a", Modifier.weight(1f)) { Game.setVoice("a") }
        Choice(t(Ui.VOICE_B), Game.voiceId == "b", Modifier.weight(1f)) { Game.setVoice("b") }
    }
}

/**
 * Before a restart: which voice should Jones have this time round (a restart keeps the
 * last one unless changed here), then erase everything? Yes restarts with the voice chosen; No goes back via [cancel].
 */
@Composable
fun RestartConfirm(cancel: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // The voice first; the question sits right over the answer it needs (it stood above the voice row: owner, 17 Dec).
        VoiceRow()
        Text(t(Ui.RESTART_SURE), fontSize = 18.sp, color = Ink.Amber)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Choice(t(Ui.YES), false, Modifier.width(110.dp)) { cancel(); Game.restart() }
            Choice(t(Ui.NO), false, Modifier.width(110.dp)) { cancel() }
        }
    }
}


/** A tag: a crate's label, a station's sign, a quotation card, a scrap, a rumour, a bin, a node's name. */
@Composable
fun TagPanel(index: Int) {
    val v = Game.tags.getOrNull(index) ?: return
    val s = v.style
    when (s) {
        com.jamesashley.agentjones.TagStyle.PAGE -> { PageCard(v); return }
        com.jamesashley.agentjones.TagStyle.QUOTE -> { LeafCard(v); return }
        com.jamesashley.agentjones.TagStyle.POST -> { PostCard(v); return }
        com.jamesashley.agentjones.TagStyle.PASSAGE -> { PassageCard(v); return }
        com.jamesashley.agentjones.TagStyle.BIN -> {
            // A vessel's name: light on a strip of glass, green while a card over it can be let go.
            val c = if (v.hot) Ready else Ink.Text
            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(Brush.verticalGradient(0f to Ink.TintTop, 1f to Ink.TintLow))
                .border(if (v.hot) 2.dp else 1.dp, if (v.hot) Ready else Ink.Line, RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 4.dp)) {
                Text(v.text.uppercase(), fontSize = 19.sp, fontFamily = Head, fontWeight = FontWeight.Bold, color = c, letterSpacing = 3.sp)
            }
            return
        }
        else -> {}
    }
    val ground = when (s) {
        com.jamesashley.agentjones.TagStyle.CRATE -> Color(0xFFE9D9B8)
        com.jamesashley.agentjones.TagStyle.SIGN -> Color(0xFF23272B)
        com.jamesashley.agentjones.TagStyle.QUOTE -> Color(0xFFF3EBDD)
        com.jamesashley.agentjones.TagStyle.SCRAP -> Color(0xFFE6E6E2)
        com.jamesashley.agentjones.TagStyle.RUMOUR -> Color(0xE0140A1C)
        else -> Color(0xB0000000)
    }
    val ink = when (s) {
        com.jamesashley.agentjones.TagStyle.CRATE, com.jamesashley.agentjones.TagStyle.QUOTE -> PaperInk
        com.jamesashley.agentjones.TagStyle.SCRAP -> Color(0xFF1A1A1A)
        com.jamesashley.agentjones.TagStyle.SIGN -> Color(0xFFF2F2F2)
        com.jamesashley.agentjones.TagStyle.NODE_GOLD -> Color(0xFFFFD27A)
        com.jamesashley.agentjones.TagStyle.NODE_CROWD -> Color(0xFFC8CCD2)
        com.jamesashley.agentjones.TagStyle.BIN -> Color(0xFFFF8FE6)
        else -> Color(0xFFE7B8FF)
    }
    val border = when {
        v.warn -> PaperRed
        v.hot -> Ready
        v.looked -> Ink.CyanDim
        s == com.jamesashley.agentjones.TagStyle.RUMOUR -> Color(0xFFB04BE0)
        else -> Color.Transparent
    }
    val maxW = when (s) {
        com.jamesashley.agentjones.TagStyle.QUOTE -> 320.dp
        com.jamesashley.agentjones.TagStyle.RUMOUR -> 270.dp
        com.jamesashley.agentjones.TagStyle.SIGN -> 230.dp
        com.jamesashley.agentjones.TagStyle.SCRAP -> 165.dp
        com.jamesashley.agentjones.TagStyle.CRATE -> 200.dp
        else -> 220.dp
    }
    val font = when (s) {
        com.jamesashley.agentjones.TagStyle.QUOTE -> Typewriter
        com.jamesashley.agentjones.TagStyle.SCRAP -> FontFamily.Monospace
        else -> Mono
    }
    val size = when (s) { com.jamesashley.agentjones.TagStyle.QUOTE -> 16.sp; com.jamesashley.agentjones.TagStyle.NODE, com.jamesashley.agentjones.TagStyle.NODE_GOLD, com.jamesashley.agentjones.TagStyle.NODE_CROWD -> 15.sp; else -> 16.sp }
    val weight = if (s == com.jamesashley.agentjones.TagStyle.SIGN || s == com.jamesashley.agentjones.TagStyle.BIN) FontWeight.Bold else bodyWeight
    // The panel wraps the card exactly (no clear margin round it to cut into a card behind).
    val grain = if (s == com.jamesashley.agentjones.TagStyle.QUOTE || s == com.jamesashley.agentjones.TagStyle.CRATE) Modifier.paper(v.text.hashCode()) else Modifier
    Box(Modifier.widthIn(max = maxW).clip(RoundedCornerShape(6.dp)).background(ground).then(grain).border(if (v.hot) 5.dp else 3.dp, border, RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 6.dp)) {
        Text(v.text, fontSize = size, fontFamily = font, fontWeight = weight, color = ink, lineHeight = 20.sp, textAlign = TextAlign.Center, maxLines = 6)
    }
}

/** The border every card shares: lit to let go, red when refused, faint when looked at. */
private fun cardEdge(v: com.jamesashley.agentjones.TagView, rest: Color) = when {
    v.warn -> PaperRed
    v.hot -> Ready
    v.pinned -> Color(0xFF3FBF6A)
    v.looked -> Ink.CyanDim
    else -> rest
}

/** [text] with each of [tells] in it lit red ([k] 0..1 how lit), for slop caught in the act. */
private fun withTells(text: String, tells: List<String>, k: Float, ink: Color): androidx.compose.ui.text.AnnotatedString =
    androidx.compose.ui.text.buildAnnotatedString {
        append(text)
        addStyle(androidx.compose.ui.text.SpanStyle(color = ink), 0, text.length)
        if (k <= 0f) return@buildAnnotatedString
        val red = Color(0xFFD8322A).copy(alpha = k)
        for (t in tells) {
            var at = text.indexOf(t)
            while (at >= 0) {
                addStyle(androidx.compose.ui.text.SpanStyle(color = lerpColor(ink, Color(0xFFD8322A), k), fontWeight = FontWeight.Bold,
                    background = red.copy(alpha = 0.16f * k)), at, at + t.length)
                at = text.indexOf(t, at + t.length)
            }
        }
    }

private fun lerpColor(a: Color, b: Color, k: Float) = Color(a.red + (b.red - a.red) * k, a.green + (b.green - a.green) * k, a.blue + (b.blue - a.blue) * k, a.alpha + (b.alpha - a.alpha) * k)

/**
 * A line of the toast on typed paper (chapter 1's slop board). Caught as slop ([TagView.melt]): its tells light red,
 * then it greys, sags and runs down into the puddle, dripping. A person's line pins up crisp.
 */
@Composable
private fun PageCard(v: com.jamesashley.agentjones.TagView) {
    val m = v.melt
    val lit = (m / 0.3f).coerceIn(0f, 1f)
    val run = ((m - 0.35f) / 0.65f).coerceIn(0f, 1f)
    val paper = lerpColor(Color(0xFFF7F4EC), Color(0xFF8E8E90), run)
    val ink = lerpColor(Color(0xFF1C1C1E), Color(0xFF5A5A5C), run)
    Box(Modifier.widthIn(max = 290.dp)
        .graphicsLayer {
            // Sags from the top down, and runs out of colour.
            scaleY = 1f - 0.7f * run
            scaleX = 1f + 0.12f * run
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
            alpha = 1f - 0.85f * ((run - 0.6f) / 0.4f).coerceIn(0f, 1f)
        }
        .drawBehind {
            if (run > 0f) {
                // Drips running off the bottom edge.
                val rnd = kotlin.random.Random(v.text.hashCode())
                repeat(6) {
                    val x = size.width * (0.1f + rnd.nextFloat() * 0.8f)
                    val len = size.height * (0.3f + rnd.nextFloat() * 0.9f) * run
                    val w = 5f + rnd.nextFloat() * 7f
                    drawRoundRect(Color(0xFF8E8E90), androidx.compose.ui.geometry.Offset(x - w / 2, size.height - 4f),
                        androidx.compose.ui.geometry.Size(w, len), androidx.compose.ui.geometry.CornerRadius(w / 2, w / 2))
                }
            }
        }
        .clip(RoundedCornerShape(4.dp)).background(paper)
        .border(if (v.hot) 5.dp else 3.dp, cardEdge(v, Color(0x33000000)), RoundedCornerShape(4.dp))
        .padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(withTells(v.text, v.tells, lit, ink), fontSize = 16.sp, fontFamily = Typewriter, lineHeight = 20.sp, textAlign = TextAlign.Center, maxLines = 6)
    }
}

/** A rumour as a post on a forum (chapter 6): who posted it and how many replied, and the stamp once it is sorted. */
@Composable
private fun PostCard(v: com.jamesashley.agentjones.TagView) {
    Box(Modifier.widthIn(max = 280.dp)) {
        Column(Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xF0101218))
            .border(if (v.hot) 5.dp else 2.dp, cardEdge(v, Color(0xFF3A3F4C)), RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)) {
            v.byline?.let { Text(it, fontSize = 12.sp, fontFamily = Mono, color = Color(0xFF8A93A6), maxLines = 1) }
            Text(v.text, fontSize = 16.sp, fontFamily = FontFamily.SansSerif, color = Color(0xFFE8EAF0), lineHeight = 20.sp, maxLines = 5)
        }
        v.stamp?.let { st ->
            val c = when (st.uppercase()) { "TRUE", "真" -> Color(0xFF3FBF6A); "FALSE", "假" -> Color(0xFFE0453A); else -> Color(0xFFE0A63A) }
            Box(Modifier.align(Alignment.Center).graphicsLayer { rotationZ = -14f }.border(4.dp, c, RoundedCornerShape(6.dp))
                .background(Color(0x40000000), RoundedCornerShape(6.dp)).padding(horizontal = 12.dp, vertical = 2.dp)) {
                Text(st.uppercase(), fontSize = 17.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = c, letterSpacing = 2.sp)
            }
        }
    }
}

/** A passage of the essay (chapter 4's cut): typed paper with its word count; struck through and falling once cut. */
@Composable
private fun PassageCard(v: com.jamesashley.agentjones.TagView) {
    Column(Modifier.widthIn(max = 300.dp).graphicsLayer { alpha = v.alpha; rotationZ = if (v.struck) 8f * (1f - v.alpha) else 0f }
        .clip(RoundedCornerShape(4.dp)).background(Color(0xFFF6EFE2)).paper(v.text.hashCode())
        .border(if (v.hot) 5.dp else 2.dp, cardEdge(v, Color(0x40000000)), RoundedCornerShape(4.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(v.text, fontSize = 15.sp, fontFamily = Typewriter, color = PaperInk, lineHeight = 19.sp, maxLines = 5,
            style = androidx.compose.ui.text.TextStyle(textDecoration = if (v.struck) androidx.compose.ui.text.style.TextDecoration.LineThrough else null))
        if (v.words > 0) Text(t(com.jamesashley.agentjones.core.Ui.WORDS).format(v.words), fontSize = 13.sp, fontFamily = Mono, fontWeight = FontWeight.Bold,
            color = if (v.struck) PaperRed else PaperInk.copy(alpha = 0.7f), modifier = Modifier.align(Alignment.End))
    }
}

/** The document on the board: the essay (chapter 4) or the dossier (chapter 5), its rows the board's slots. */
@Composable
fun DocPanel() {
    @Suppress("UNUSED_VARIABLE") val tick = Game.tick
    val b = Game.board ?: return
    val d = Game.director ?: return
    val noir = Game.look == com.jamesashley.agentjones.core.Look.NOIR
    val hover = Game.hoverSlot
    val title = when (b.id) { "c5_life" -> Ui.LIFE_TITLE; else -> if (noir) Ui.DOSSIER_TITLE else Ui.ESSAY_TITLE }
    if (noir) { GlassDoc(b, d, title, hover); return }
    BookDoc(b, d, title, hover)
}


/**
 * The dossier and the life's costs (chapter 5) as a glass manuscript: silver glass, each field a socket of light that
 * waits empty, glows green under a carried scrap, and holds its scrap's words as light once filled. Same header and
 * row heights as the paper one (Board's drop zones).
 */
@Composable
private fun GlassDoc(b: com.jamesashley.agentjones.core.Beat.Place, d: com.jamesashley.agentjones.core.Director, title: Ui, hover: String?) {
    // Read here too: with unchanged arguments this function is skipped when DocPanel redraws, and a quotation that
    // landed after the hover cleared was never drawn (emulator, 17 Dec).
    @Suppress("UNUSED_VARIABLE") val tick = Game.tick
    val zh = Game.chinese
    Plate(Modifier.fillMaxSize(), key = b.id, corner = 18.dp) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(120.dp).padding(horizontal = 26.dp), contentAlignment = Alignment.CenterStart) {
                Column {
                    Text(t(title).uppercase(), fontSize = 26.sp, fontFamily = Head, fontWeight = FontWeight.Bold, color = Ink.Text, letterSpacing = 4.sp)
                    val filled = b.slots.count { sl -> b.pieces.any { it.slot == sl.id && it.id in d.placed } }
                    Text("$filled / ${b.slots.size}", fontSize = 16.sp, fontFamily = Head, color = Ink.Text2, letterSpacing = 2.sp)
                }
            }
            for (slot in b.slots) {
                val piece = b.pieces.firstOrNull { it.slot == slot.id && it.id in d.placed }
                val lit = hover == slot.id
                Row(Modifier.fillMaxWidth().height(100.dp).padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(slot.label.text(zh).uppercase(), fontSize = 16.sp, fontFamily = Head, fontWeight = FontWeight.SemiBold,
                        color = if (piece != null) Ink.Text else Ink.Text2, letterSpacing = 2.sp, modifier = Modifier.width(170.dp), lineHeight = 19.sp)
                    val shape = RoundedCornerShape(12.dp)
                    Box(Modifier.weight(1f).fillMaxSize().padding(vertical = 8.dp).clip(shape)
                        .background(if (lit) Ready.copy(alpha = 0.22f) else if (piece != null) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.25f))
                        .border(if (lit) 2.5.dp else 1.dp, if (lit) Ready else if (piece != null) Ink.Cyan.copy(alpha = 0.6f) else Ink.Line, shape)
                        .padding(horizontal = 12.dp, vertical = 6.dp), contentAlignment = Alignment.CenterStart) {
                        val txt = piece?.label?.text(zh)
                        if (lit) Text(t(Ui.RELEASE), fontSize = 16.sp, fontFamily = Head, fontWeight = FontWeight.Bold, color = Ready, letterSpacing = 2.sp)
                        else if (txt != null) Text(txt, fontSize = if (txt.length > 110) 13.sp else 15.sp, fontWeight = bodyWeight, color = Ink.Text, lineHeight = if (txt.length > 110) 16.sp else 19.sp, maxLines = 5)
                        else Text(t(Ui.BLANK), fontSize = 14.sp, color = Ink.Text2.copy(alpha = 0.6f))
                    }
                }
            }
        }
    }
}

/** Jones's notes file ([com.jamesashley.agentjones.core.Beat.Note]): his own words, newest line lit. */
@Composable
fun NotePanel() {
    @Suppress("UNUSED_VARIABLE") val tick = Game.tick
    val zh = Game.chinese
    // While a line for his notes is chosen (it is not a reply to Kevin): the notes so far, or the empty state before
    // the first line, and the drop box at the foot where the new line goes.
    if (Game.pickToNotes) {
        val have = Game.note?.lines.orEmpty()
        Plate(Modifier.fillMaxSize(), corner = 18.dp) { Column(Modifier.fillMaxSize().padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t(Ui.NOTES_TITLE), fontSize = 15.sp, fontFamily = Head, color = Ink.CyanDim, letterSpacing = 1.sp)
            Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Line))
            if (have.isEmpty()) Text(t(Ui.NOTES_EMPTY), fontSize = 16.sp, fontFamily = Head, color = Ink.Text2, lineHeight = 21.sp)
            else for (l in have) Text("  " + l.text(zh), fontSize = 14.sp, fontFamily = Head, color = Ink.Text2, lineHeight = 18.sp)
            Spacer(Modifier.weight(1f))
            // Lit, like the slot's ring, while a carried answer is over it: a drop is possible.
            val hot = Game.dropNear
            Box(Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(14.dp)).background(if (hot) Ink.Cyan.copy(alpha = 0.22f) else Color.Transparent)
                .border(if (hot) 3.dp else 1.dp, Ink.Cyan, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center) {
                Text(t(if (have.isEmpty()) Ui.NOTES_HINT else Ui.NOTES_HINT_NEXT), fontSize = 16.sp, color = if (hot) Ink.Cyan else Ink.CyanDim)
            }
        } }
        return
    }
    val n = Game.note ?: return
    Plate(Modifier.fillMaxSize(), key = n.id, corner = 18.dp) { Column(Modifier.fillMaxSize().padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(t(if (n.id == "c4_found") Ui.FOUND_TITLE else Ui.NOTES_TITLE), fontSize = 15.sp, fontFamily = Head, color = Ink.CyanDim, letterSpacing = 1.sp)
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Line))
        if (n.lines.size <= LONG_NOTES) {
            val lit = Game.noteLit?.takeIf { n.id == "c4_notes" } ?: n.lines.lastIndex
            n.lines.forEachIndexed { i, l -> NoteLine(l.text(zh), newest = i == lit, small = n.lines.size > 5) }
        } else {
            // A long file (chapter 7's year): it rolls up like a log while it is read, from the top to its newest line,
            // and stays on the end. The panel cannot grow (taller than about 700 dp is cut off on the emulator).
            var boxH by remember { mutableIntStateOf(0) }
            var listH by remember { mutableIntStateOf(0) }
            var shift by remember(n.id) { mutableFloatStateOf(0f) }
            // Once the player scrolls by hand, the roll stops and leaves it to them.
            var manual by remember(n.id) { mutableStateOf(false) }
            LaunchedEffect(n.id, boxH, listH) {
                val end = (listH - boxH).coerceAtLeast(0).toFloat()
                if (end <= 0f) return@LaunchedEffect
                // A beat to see the top, then a steady roll; a file already read (the visit added) jumps to its end.
                if (n.id !in ROLLING_NOTES) { shift = end; return@LaunchedEffect }
                delay(1500)
                val ms = (n.lines.size * Game.noteLineMs(n.id) - 3000).coerceAtLeast(2000)
                val t0 = System.nanoTime()
                while (shift < end && !manual) {
                    val u = ((System.nanoTime() - t0) / 1e6f / ms).coerceAtMost(1f)
                    shift = end * u
                    delay(16)
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(2.dp)).onSizeChanged { boxH = it.height }) {
                Column(Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true)
                    .offset { androidx.compose.ui.unit.IntOffset(0, -shift.toInt()) }
                    .onSizeChanged { listH = it.height }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    n.lines.forEachIndexed { i, l -> NoteLine(l.text(zh), newest = i == n.lines.lastIndex, small = true) }
                }
            }
            // Up and down, a few lines a tap (owner, 17 Dec: the player should be able to scroll through them).
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val end = (listH - boxH).coerceAtLeast(0).toFloat()
                Choice("▲", false, Modifier.weight(1f)) { manual = true; shift = (shift - boxH * 0.4f).coerceIn(0f, end) }
                Choice("▼", false, Modifier.weight(1f)) { manual = true; shift = (shift + boxH * 0.4f).coerceIn(0f, end) }
            }
        }
    } }
}

/** Notes longer than this roll ([NotePanel]). */
private const val LONG_NOTES = 8
/** The long files that roll from the top while they are read; the others open at their end. */
private val ROLLING_NOTES = setOf("c7_notes", "c5_notes_6")

@Composable
private fun NoteLine(text: String, newest: Boolean, small: Boolean) {
    Text((if (newest) "> " else "  ") + text, fontSize = if (small) 14.sp else 16.sp, fontFamily = Head,
        color = if (newest) Ink.Cyan else Ink.Text2, lineHeight = if (small) 18.sp else 21.sp)
}

/** The chapter's title, alone in the dark as it begins. */
@Composable
fun ChapterCard() {
    val line = Game.card ?: return
    val text = line.text(Game.chinese)
    val parts = text.split(Regex("[:：]\\s*"), limit = 2)
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
        if (parts.size == 2) {
            Text(parts[0].uppercase(), fontSize = 22.sp, fontFamily = Head, color = Ink.Text2, letterSpacing = 8.sp)
            Text(parts[1], fontSize = 58.sp, fontFamily = Head, color = Ink.Cyan)
        } else Text(text, fontSize = 52.sp, fontFamily = Head, color = Ink.Cyan)
    }
}


/** Chapters 1–7 as a row of small buttons; [current] is lit. */
@Composable
private fun ChapterRow(current: Int, choose: (Int) -> Unit) {
    SettingRow(t(Ui.CHAPTER), gap = 8) {
        for (i in com.jamesashley.agentjones.core.Chapters.all.indices) {
            Choice("${i + 1}", i == current, Modifier.weight(1f)) { choose(i) }
        }
    }
}

/** The two small buttons that stay within reach while playing: Menu, and Skip line. */
@Composable
fun MenuButton() {
    @Suppress("UNUSED_VARIABLE") val tick = Game.tick
    if (Game.menuOpen) return
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        Button(
            onClick = { Game.openMenu() }, modifier = Modifier.width(150.dp).height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Ink.TintLow, contentColor = Ink.Cyan),
        ) { Text("≡  " + t(Ui.MENU), fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        // Pause in place: the story holds, and nothing comes up over the room (14 December).
        Button(
            onClick = { Game.togglePause() }, modifier = Modifier.width(170.dp).height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = if (Game.paused) Ink.Cyan else Ink.TintLow, contentColor = if (Game.paused) Ink.Ground else Ink.Cyan),
        ) { Text(if (Game.paused) "▶  " + t(Ui.RESUME) else "❚❚  " + t(Ui.PAUSE), fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        // Skip line is off for now (owner's call, 10 December); Game.skipLine is kept.
    }
}

/** The pause menu: resume, language, voice, any chapter, the title, restart, quit. */
@Composable
fun MenuPanel(quit: () -> Unit) {
    if (!Game.menuOpen) return
    var confirm by remember { mutableStateOf(false) }
    Plate(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(30.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(t(Ui.PAUSED), fontSize = 22.sp, fontFamily = Head, color = Ink.Text2, letterSpacing = 8.sp)
            Game.chapter?.let { Text(it.title.text(Game.chinese), fontSize = 30.sp, fontFamily = Head, color = Ink.Cyan) }
            // Carry on: the one thing most people open this for, so it is the widest button.
            Row(Modifier.width(ROW_W), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Choice(t(Ui.RESUME), true, Modifier.weight(1.6f)) { Game.closeMenu() }
                // Puts the room back round the player where they stand now, at their eye height, facing their way.
                Choice(t(Ui.RECENTER), false, Modifier.weight(1f)) { Game.recenter(); Game.closeMenu() }
            }
            Rule()
            // Settings: two columns, the same in every row.
            SettingRow(t(Ui.LANGUAGE)) {
                Choice("English", !Game.chinese, Modifier.weight(1f)) { Game.setLanguage(false) }
                Choice("简体中文", Game.chinese, Modifier.weight(1f)) { Game.setLanguage(true) }
            }
            // While a restart is being confirmed, the voice is asked there instead.
            if (!confirm) VoiceRow()
            ReadingRow()
            Spacer(Modifier.weight(1f))
            Rule()
            // Things that move the player or end the session, kept apart from the settings above.
            if (confirm) {
                RestartConfirm { confirm = false }
            } else {
                ChapterRow(Game.chapterIndex) { Game.jumpTo(it) }
                Row(Modifier.width(ROW_W), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Choice(t(Ui.TO_TITLE), false, Modifier.weight(1f)) { Game.toTitle() }
                    Choice(t(Ui.RESTART), false, Modifier.weight(1f), tone = Ink.Amber) { confirm = true }
                    Choice(t(Ui.QUIT), false, Modifier.weight(1f)) { quit() }
                }
            }
        }
    }
}

/** The wizard's study's parchment: the leaf's ground, its ink, its rubric red. */
private val Vellum = Color(0xFFE8D6AC)
private val Sepia = Color(0xFF3A2614)
private val Rubric = Color(0xFF8E2A1A)
private val Gold = Color(0xFFC99A3C)

/** A torn edge all round, a few pixels deep, seeded so a leaf keeps its edge from frame to frame. */
private fun deckle(seed: Int, depth: Float = 7f) = androidx.compose.foundation.shape.GenericShape { size, _ ->
    val r = kotlin.random.Random(seed)
    val step = 11f
    moveTo(0f, 0f)
    var x = step
    while (x < size.width) { lineTo(x, r.nextFloat() * depth); x += step }
    lineTo(size.width, 0f)
    var y = step
    while (y < size.height) { lineTo(size.width - r.nextFloat() * depth, y); y += step }
    lineTo(size.width, size.height)
    x = size.width - step
    while (x > 0f) { lineTo(x, size.height - r.nextFloat() * depth); x -= step }
    lineTo(0f, size.height)
    y = size.height - step
    while (y > 0f) { lineTo(r.nextFloat() * depth, y); y -= step }
    close()
}

/**
 * A quotation in the wizard's study (chapter 4): a torn leaf of parchment, darker toward its edges, the words in an
 * italic book face under a rubric rule. Its edge lights to let go, red when refused, faint gold when looked at.
 */
@Composable
private fun LeafCard(v: com.jamesashley.agentjones.TagView) {
    val shape = deckle(v.text.hashCode())
    val edge = when {
        v.warn -> PaperRed
        v.hot -> Ready
        v.looked -> Gold
        else -> Color(0x557A5226)
    }
    Box(Modifier.widthIn(max = 330.dp).clip(shape).background(Vellum).paper(v.text.hashCode(), wash = Color(0xFF7A5226))
        .border(if (v.hot) 5.dp else 2.dp, edge, shape).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width(48.dp).height(2.dp).background(Rubric.copy(alpha = 0.8f)))
            Text(v.text, fontSize = 17.sp, fontFamily = FontFamily.Serif, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                color = Sepia, lineHeight = 22.sp, textAlign = TextAlign.Center, maxLines = 6, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

/**
 * The essay in the wizard's study (chapter 4): a great book lying open on the lectern ([com.jamesashley.agentjones.scene.Study]
 * draws its covers and page block round this panel). The left page carries the title under an illuminated initial and
 * each paragraph's rubric; the right page takes the quotations. Same header and row heights as Board's drop zones.
 */
@Composable
private fun BookDoc(b: com.jamesashley.agentjones.core.Beat.Place, d: com.jamesashley.agentjones.core.Director, title: Ui, hover: String?) {
    // Read here too: with unchanged arguments this function is skipped when DocPanel redraws, and a quotation that
    // landed after the hover cleared was never drawn (emulator, 17 Dec).
    @Suppress("UNUSED_VARIABLE") val tick = Game.tick
    val zh = Game.chinese
    val leftW = 250.dp
    Column(Modifier.fillMaxSize().clip(RoundedCornerShape(3.dp)).background(Vellum).paper(7, wash = Color(0xFF8A6534)).drawBehind {
        // The gutter's shadow where the pages bend into the binding, and the edges of the leaves under them.
        val gx = leftW.toPx()
        drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.45f to Color(0x55402410), 0.5f to Color(0x88301808), 0.55f to Color(0x55402410), 1f to Color.Transparent,
            startX = gx - 40.dp.toPx(), endX = gx + 40.dp.toPx()), androidx.compose.ui.geometry.Offset(gx - 40.dp.toPx(), 0f), androidx.compose.ui.geometry.Size(80.dp.toPx(), size.height))
        for (k in 0 until 3) {
            val o = (2 + k * 3).dp.toPx()
            drawLine(Color(0x40402410), androidx.compose.ui.geometry.Offset(o, 0f), androidx.compose.ui.geometry.Offset(o, size.height), 1f)
            drawLine(Color(0x40402410), androidx.compose.ui.geometry.Offset(size.width - o, 0f), androidx.compose.ui.geometry.Offset(size.width - o, size.height), 1f)
        }
    }) {
        val name = t(title)
        Row(Modifier.fillMaxWidth().height(120.dp)) {
            Row(Modifier.width(leftW).fillMaxHeight().padding(start = 22.dp, end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                // The initial: gold on a rubric square.
                Box(Modifier.size(54.dp).clip(RoundedCornerShape(3.dp)).background(Rubric).border(2.dp, Gold, RoundedCornerShape(3.dp)), contentAlignment = Alignment.Center) {
                    Text(name.take(1), fontSize = 34.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, color = Gold)
                }
                Text(name.drop(1), fontSize = 24.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, color = Sepia, letterSpacing = 1.sp,
                    modifier = Modifier.padding(start = 4.dp), maxLines = 2, lineHeight = 26.sp)
            }
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                Text("\u2766", fontSize = 26.sp, color = Rubric.copy(alpha = 0.75f))
            }
        }
        for (slot in b.slots) {
            val piece = b.pieces.firstOrNull { it.slot == slot.id && it.id in d.placed }
            val lit = hover == slot.id
            Row(Modifier.fillMaxWidth().height(100.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(slot.label.text(zh), fontSize = 18.sp, fontFamily = FontFamily.Serif, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                    fontWeight = FontWeight.Bold, color = Rubric, textAlign = TextAlign.End, lineHeight = 21.sp,
                    modifier = Modifier.width(leftW).padding(start = 16.dp, end = 28.dp))
                Box(Modifier.weight(1f).fillMaxSize().padding(start = 24.dp, end = 14.dp, top = 6.dp, bottom = 6.dp)
                    .then(if (lit) Modifier.background(Ready.copy(alpha = 0.28f), RoundedCornerShape(4.dp)) else Modifier)
                    .border(if (lit) 3.dp else 1.dp, if (lit) ReadyDeep else Sepia.copy(alpha = if (piece == null) 0.3f else 0f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp), contentAlignment = Alignment.CenterStart) {
                    val text = piece?.label?.text(zh)
                    if (lit) Text(t(Ui.RELEASE), fontSize = 15.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = ReadyDeep)
                    // The page lies back 30 degrees and is read from 0.9 m: nothing under 15 sp (12 sp was too small, emulator 17 Dec).
                    else if (text != null) Text(text, fontSize = if (text.length > 110) 15.sp else 17.sp, fontFamily = FontFamily.Serif,
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, color = Sepia, lineHeight = if (text.length > 110) 17.sp else 20.sp, maxLines = 5,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    else Text(t(Ui.BLANK), fontSize = 14.sp, fontFamily = FontFamily.Serif, color = Sepia.copy(alpha = 0.35f))
                }
            }
        }
    }
}

/**
 * Paper for the library (chapter 4): a watercolour wash darkening toward the edges, and faint fibres. Seeded, so a card
 * keeps its grain from frame to frame.
 */
fun Modifier.paper(seed: Int, wash: Color = Color(0xFFB89A6A)): Modifier = this.drawBehind {
    val rnd = kotlin.random.Random(seed)
    drawRect(androidx.compose.ui.graphics.Brush.radialGradient(
        listOf(Color.Transparent, wash.copy(alpha = 0.10f), wash.copy(alpha = 0.32f)),
        center = androidx.compose.ui.geometry.Offset(size.width * (0.4f + rnd.nextFloat() * 0.2f), size.height * (0.4f + rnd.nextFloat() * 0.2f)),
        radius = kotlin.math.max(size.width, size.height) * 0.75f))
    // A few soft blooms, as where the wash pooled.
    repeat(3) {
        drawCircle(wash.copy(alpha = 0.05f + rnd.nextFloat() * 0.05f), radius = size.minDimension * (0.25f + rnd.nextFloat() * 0.35f),
            center = androidx.compose.ui.geometry.Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height))
    }
    val n = (size.width * size.height / 900f).toInt().coerceIn(30, 400)
    repeat(n) {
        val x = rnd.nextFloat() * size.width; val y = rnd.nextFloat() * size.height
        val a = rnd.nextFloat() * 6.283f; val l = 3f + rnd.nextFloat() * 9f
        drawLine(Color(0xFF6B5236).copy(alpha = 0.05f + rnd.nextFloat() * 0.07f),
            androidx.compose.ui.geometry.Offset(x, y), androidx.compose.ui.geometry.Offset(x + kotlin.math.cos(a) * l, y + kotlin.math.sin(a) * l), strokeWidth = 0.8f)
    }
}

// ---- Set pieces ([com.jamesashley.agentjones.core.Prop]) drawn on panels ----

/**
 * Chapter 7's replay: the first question, coming up over the ghost Kevin's screen as he types it (from 1.2 s, about
 * 28 characters a second), under his name and the date. Pale and thin, like the points.
 */
@Composable
private fun GhostQuestion(tt: Float) {
    val q = com.jamesashley.agentjones.core.ChapterOne.GIFT_QUESTION.text(Game.chinese)
    val shown = ((tt - 1.2f) * 28f).toInt().coerceIn(0, q.length)
    val a = (tt / 1.2f).coerceIn(0f, 1f)
    val pale = Color(0xFFA8E6FF)
    Column(Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(Color(0xA00A1E28)).border(1.dp, pale.copy(alpha = 0.45f * a), RoundedCornerShape(12.dp))
        .padding(horizontal = 14.dp, vertical = 6.dp)) {
        Text(t(Ui.GHOST_STAMP), fontSize = 12.sp, fontFamily = Mono, color = pale.copy(alpha = 0.7f * a), letterSpacing = 1.sp)
        Text(q.take(shown) + if (shown < q.length && (tt * 2f).toInt() % 2 == 0) "▌" else "", fontSize = 16.sp, lineHeight = 19.sp, color = pale.copy(alpha = a), maxLines = 3)
    }
}

/** The large set-piece panel: the database schema (ch. 3), the job posting (ch. 5), the message board (ch. 6). */
@Composable
fun ExhibitPanel() {
    // The frame clock first: the prop itself is not Compose state, so this is what redraws the panel when it changes.
    val tt = Game.exhibitT
    @Suppress("UNUSED_VARIABLE") val tick = Game.tick
    val prop = Game.prop ?: return
    when (prop) {
        Prop.SCHEMA, Prop.SCHEMA_KEY, Prop.SCHEMA_WIPE, Prop.SCHEMA_GUARD -> SchemaView(prop, tt)
        Prop.POSTING, Prop.RESUMES, Prop.RESUMES_GONE -> PostingView(prop)
        Prop.BEACON -> BeaconView(tt)
        else -> {}
    }
}

/** The small set-piece panel: the essay's word count on the cut board, or the book's title and page count. */
@Composable
fun ExhibitSmall() {
    @Suppress("UNUSED_VARIABLE") val tt = Game.exhibitT
    @Suppress("UNUSED_VARIABLE") val tick = Game.tick
    if (Game.board?.id == "c4_cut") { WordCounter(); return }
    val prop = Game.prop
    if (prop == Prop.GHOST) { GhostQuestion(Game.exhibitT); return }
    if (prop != Prop.TOM_JONES && prop != Prop.TOM_JONES_READ) return
    Plate(Modifier.fillMaxSize(), corner = 14.dp, accent = Color(0xFFE0A050), marks = false) { Column(Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(t(Ui.BOOK_TITLE), fontSize = 15.sp, fontFamily = Typewriter, color = Color(0xFFFFD9A0), letterSpacing = 1.sp, textAlign = TextAlign.Center)
        if (prop == Prop.TOM_JONES_READ) Text(t(Ui.PAGES).format(Game.exhibitCount.coerceAtLeast(1)), fontSize = 30.sp, fontFamily = Head, fontWeight = FontWeight.Bold, color = Color(0xFFFFB347))
    } }
}

@Composable
private fun WordCounter() {
    val n = Game.wordsShown
    val under = n <= 650
    val c = if (under) Ready else Color(0xFFFFB347)
    val preview = if (Game.carryWords > 0 && Game.hoverSlot == "cut") n - Game.carryWords else null
    Plate(Modifier.fillMaxSize(), corner = 14.dp, accent = c, marks = false) { Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column {
                Text(t(Ui.WORD_COUNT), fontSize = 13.sp, fontFamily = Head, color = Ink.Text2, letterSpacing = 2.sp)
                Text(t(Ui.WORD_LIMIT), fontSize = 13.sp, fontFamily = Head, color = Ink.Text2)
            }
            Text("%,d".format(n), fontSize = 36.sp, fontFamily = Head, fontWeight = FontWeight.Bold, color = c)
            preview?.let { Text("→ %,d".format(it), fontSize = 22.sp, fontFamily = Head, color = if (it <= 650) Ready else Ink.Text2) }
        }
        // The gauge: the essay's length as a bar, the limit a red line on it, what a held passage would leave as a ghost.
        val coral = Color(0xFFFF6F61)
        Box(Modifier.fillMaxWidth().height(12.dp).drawBehind {
            val full = 1100f
            fun x(words: Int) = size.width * (words / full).coerceIn(0f, 1f)
            drawRect(Color(0x33FFFFFF))
            preview?.let { drawRect(c.copy(alpha = 0.3f), size = androidx.compose.ui.geometry.Size(x(n), size.height)) }
            drawRect(c, size = androidx.compose.ui.geometry.Size(x(preview ?: n), size.height))
            val lx = x(650)
            drawRect(coral, topLeft = androidx.compose.ui.geometry.Offset(lx - 1.5f * density, -3f * density), size = androidx.compose.ui.geometry.Size(3f * density, size.height + 6f * density))
        })
    } }
}

private val Holo = Color(0xFF5FE0FF)
private val HoloAmber = Color(0xFFFFB347)
private val HoloRed = Color(0xFFFF4A3D)

private class TableBox(val name: String, val fields: String, val x: Int, val y: Int)
private val STAGING_TABLES = listOf(
    TableBox("customers", "id · name · email", 24, 74), TableBox("orders", "id · customer_id · date", 170, 74),
    TableBox("order_lines", "order_id · toy_id · qty", 24, 164), TableBox("toys", "id · name · price", 170, 164),
    TableBox("stock", "toy_id · count", 24, 254), TableBox("suppliers", "id · name", 170, 254),
)
private val PROD_TABLES = STAGING_TABLES.map { TableBox(it.name, it.fields, it.x + 318, it.y) }
private const val BOX_W = 128
private const val BOX_H = 66
/** Which tables a relation joins (index pairs into the lists above). */
private val RELATIONS = listOf(0 to 1, 1 to 2, 2 to 3, 3 to 4, 3 to 5)

/**
 * The staging database as a hologram (chapter 3), production padlocked beside it, and the Harness's story acted out
 * on it: a sub-agent finds a key ([Prop.SCHEMA_KEY]), nine seconds of deletion ([Prop.SCHEMA_WIPE]), the verifier that
 * stops it ([Prop.SCHEMA_GUARD]).
 */
@Composable
private fun SchemaView(prop: Prop, tt: Float) {
    val zh = Game.chinese
    val guard = prop == Prop.SCHEMA_GUARD
    val wipe = prop == Prop.SCHEMA_WIPE
    val keyFound = prop == Prop.SCHEMA_KEY && tt > 3f || wipe
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(Color(0xC0020E14)).border(1.dp, Holo.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
        .drawBehind {
            val d = density
            fun c(b: TableBox) = androidx.compose.ui.geometry.Offset((b.x + BOX_W / 2) * d, (b.y + BOX_H / 2) * d)
            // Relations draw themselves in when the schema first comes up.
            val grow = if (prop == Prop.SCHEMA) ((tt - 0.8f) / 1.5f).coerceIn(0f, 1f) else 1f
            for ((a, b) in RELATIONS) {
                val p0 = c(STAGING_TABLES[a]); val p1 = c(STAGING_TABLES[b])
                drawLine((if (guard) Holo else HoloAmber).copy(alpha = 0.6f), p0, p0 + (p1 - p0) * grow, strokeWidth = 2f * d)
                val q0 = c(PROD_TABLES[a]); val q1 = c(PROD_TABLES[b])
                drawLine(Color(0x55A0B4C0), q0, q1, strokeWidth = 1.5f * d)
            }
            // The key's way across, staging to production.
            if (keyFound) {
                val k = if (wipe) 1f else ((tt - 3f) / 1f).coerceIn(0f, 1f)
                val from = c(STAGING_TABLES[1]); val to = c(PROD_TABLES[0])
                drawLine(HoloRed, from, from + (to - from) * k, strokeWidth = 3f * d,
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f * d, 6f * d)))
            }
            // The sub-agent: a small light going table to table.
            if (prop == Prop.SCHEMA_KEY && tt < 3.2f) {
                val path = listOf(0, 2, 4, 5, 3, 1).map { c(STAGING_TABLES[it]) }
                val u = (tt / 3f).coerceIn(0f, 0.999f) * (path.size - 1)
                val i = u.toInt(); val f = u - i
                val p = path[i] + (path[i + 1] - path[i]) * f
                drawCircle(Holo.copy(alpha = 0.35f), 14f * d, p); drawCircle(Color.White, 6f * d, p)
            }
            // The verifier: a gate between the two.
            if (guard) {
                val x = 310f * d
                drawRect(Ready.copy(alpha = 0.25f + 0.15f * kotlin.math.sin(tt * 4f)), androidx.compose.ui.geometry.Offset(x - 8f * d, 60f * d), androidx.compose.ui.geometry.Size(16f * d, 270f * d))
            }
        }) {
        // Headings.
        Text(t(Ui.STAGING), fontSize = 18.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = if (guard) Holo else HoloAmber, letterSpacing = 3.sp,
            modifier = Modifier.offset(24.dp, 22.dp))
        Text(t(Ui.PRODUCTION), fontSize = 18.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = Color(0xFFB0C4CE), letterSpacing = 3.sp,
            modifier = Modifier.offset(342.dp, 22.dp))
        STAGING_TABLES.forEachIndexed { i, b ->
            val show = if (prop == Prop.SCHEMA) ((tt - i * 0.15f) / 0.4f).coerceIn(0f, 1f) else 1f
            // Messy until the guard is in: duplicates flicker.
            val dup = !guard && ((tt * 2f + i * 0.7f) % 3f) < 1f && i % 2 == 0
            SchemaTable(b, if (guard) Holo else HoloAmber, show, if (dup) "dup ×3" else null)
        }
        PROD_TABLES.forEachIndexed { i, b ->
            // In the wipe, table by table: red, then out.
            val hit = if (wipe) ((tt - 0.6f - i * 1.1f)).coerceIn(0f, 1f) else 0f
            val gone = wipe && tt > 1.2f + i * 1.1f
            val color = when { guard -> Ready; gone -> Color(0xFF3A2020); hit > 0f -> HoloRed; else -> Color(0xFF8FA4AE) }
            SchemaTable(b, color, if (guard) 1f else 0.75f, if (gone) t(Ui.DELETED) else null)
        }
        // The backups, beside production.
        val backupsGone = wipe && tt > 8f
        Box(Modifier.offset(342.dp, 340.dp).width(274.dp).height(50.dp).border(2.dp, when { guard -> Ready; backupsGone -> Color(0xFF3A2020); wipe && tt > 7f -> HoloRed; else -> Color(0xFF8FA4AE) }, RoundedCornerShape(25.dp)),
            contentAlignment = Alignment.Center) {
            Text(if (backupsGone) t(Ui.BACKUPS) + " · " + t(Ui.DELETED) else t(Ui.BACKUPS), fontSize = 15.sp, fontFamily = Mono, color = if (backupsGone) HoloRed else Color(0xFFB0C4CE))
        }
        if (!guard) Text(t(Ui.ROWS), fontSize = 13.sp, fontFamily = Mono, color = (if (guard) Holo else HoloAmber).copy(alpha = 0.8f), modifier = Modifier.offset(24.dp, 345.dp))
        // The lock on production, and what happened to it.
        if (!guard) Text(if (keyFound) t(Ui.UNLOCKED) else "■ " + t(Ui.LOCKED), fontSize = 14.sp, fontFamily = Mono, fontWeight = FontWeight.Bold,
            color = if (keyFound) HoloRed else Color(0xFFB0C4CE), modifier = Modifier.offset(342.dp, 48.dp))
        // The nine seconds.
        if (wipe) {
            val sec = tt.coerceAtMost(9f)
            Text("00:0%d".format(sec.toInt()), fontSize = 34.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = HoloRed,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 18.dp))
            if (tt > 9.3f) Column(Modifier.align(Alignment.Center).offset(x = 150.dp).width(280.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFFF4F1E8)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("apology.txt", fontSize = 13.sp, fontFamily = Mono, color = Color(0xFF666666))
                Text(t(Ui.APOLOGY), fontSize = 15.sp, fontFamily = Typewriter, color = Color(0xFF1E1E1E), lineHeight = 19.sp)
            }
        }
        // The verifier stops one command and asks.
        if (guard) {
            val k = (tt / 1.6f).coerceIn(0f, 1f)
            Box(Modifier.offset((24 + 110 * k).dp, 336.dp).clip(RoundedCornerShape(14.dp)).background(HoloRed).padding(horizontal = 10.dp, vertical = 4.dp)) {
                Text("DROP TABLE orders;", fontSize = 13.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Text(t(Ui.VERIFIER), fontSize = 13.sp, fontFamily = Mono, color = Ready, modifier = Modifier.offset(272.dp, 40.dp))
            // Along the bottom edge, clear of the tables and the backups.
            if (tt > 1.6f && ((tt * 2f) % 2f) < 1.4f) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).border(2.dp, Ready, RoundedCornerShape(6.dp))
                .background(Color(0xC0001A0A), RoundedCornerShape(6.dp)).padding(horizontal = 16.dp, vertical = 1.dp)) {
                Text(t(Ui.ASK_HUMAN), fontSize = 18.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = Ready, letterSpacing = 3.sp)
            }
        }
        @Suppress("UNUSED_VARIABLE") val z = zh
    }
}

@Composable
private fun SchemaTable(b: TableBox, color: Color, alpha: Float, flag: String?) {
    Box(Modifier.offset(b.x.dp, b.y.dp).width(BOX_W.dp).height(BOX_H.dp).graphicsLayer { this.alpha = alpha }
        .clip(RoundedCornerShape(5.dp)).background(color.copy(alpha = 0.12f)).border(1.5.dp, color, RoundedCornerShape(5.dp)).padding(horizontal = 8.dp, vertical = 6.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(b.name, fontSize = 14.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
            Text(b.fields, fontSize = 10.sp, fontFamily = Mono, color = color.copy(alpha = 0.75f), maxLines = 2, lineHeight = 12.sp)
        }
        flag?.let { Text(it, fontSize = 11.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = HoloRed, modifier = Modifier.align(Alignment.TopEnd)) }
    }
}

/** The fake job posting over the noir desk (chapter 5), its applicant count running up as the résumés land. */
@Composable
private fun PostingView(prop: Prop) {
    val count = when (prop) { Prop.POSTING -> 0; Prop.RESUMES -> Game.exhibitCount; else -> 40 }
    val closed = prop == Prop.RESUMES_GONE
    Column(Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(Color(0xFFF3F3F0))) {
        Box(Modifier.fillMaxWidth().height(46.dp).background(Color(0xFF1D2733)).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart) {
            Text(t(Ui.JOBS), fontSize = 16.sp, fontFamily = Mono, color = Color(0xFFCFD8E3), letterSpacing = 2.sp)
        }
        Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 26.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t(Ui.JOB_TITLE), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color(0xFF14181E))
            Text(t(Ui.JOB_FIRM), fontSize = 18.sp, color = Color(0xFF3B4756))
            Text(t(Ui.JOB_POSTED), fontSize = 14.sp, fontFamily = Mono, color = Color(0xFF7A8594))
            Spacer(Modifier.height(4.dp))
            Text(t(Ui.JOB_NEEDS), fontSize = 16.sp, color = Color(0xFF262C33), lineHeight = 21.sp)
        }
        Row(Modifier.fillMaxWidth().height(96.dp).background(if (closed) Color(0xFF3A1E1E) else Color(0xFF0F3D24)).padding(horizontal = 26.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            if (closed) Text(t(Ui.JOB_CLOSED), fontSize = 18.sp, fontFamily = Mono, color = Color(0xFFFFC9C0))
            else {
                Text(t(Ui.APPLICANTS), fontSize = 18.sp, fontFamily = Mono, color = Color(0xFFA8E8C0), letterSpacing = 2.sp)
                Text("$count", fontSize = 56.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

private val LOG_POSTS = listOf(
    "run 90388 · refusal-suite · 2,041 cases · pass 97.2%",
    "run 90391 · long-context · 128k · recall 0.94",
    "run 90395 · code-repair · 412/500 · flaky: 3",
    "run 90398 · tool-use · timeout ×2 · retried ok",
    "run 90402 · sandbox · net denied · as expected",
    "run 90405 · math-hard · 61.8% · seed 7",
    "run 90409 · red-team · 0 escapes · 3,000 tries",
    "run 90411 · summarize · rouge 0.41",
    "run 90414 · agents · 12 sub-agents · merge ok",
    "run 90417 · memory · ckpt/is · tok/anyone_cache · gc:free 412MB · ok",
    "run 90420 · vision · 88.0% · no regressions",
    "run 90423 · latency · p50 410ms · p99 1.9s",
)
private const val BEACON_POST = 9

/**
 * The public board where the labs post their test logs (chapter 6): it runs past fast, stops on one dull post, and the
 * three words hidden in it light up and come out, in quotes.
 */
@Composable
private fun BeaconView(tt: Float) {
    val rowH = 34f
    // Fast, then slowing to a stop with the post at the middle.
    val stopAt = (LOG_POSTS.size + BEACON_POST - 3) * rowH
    val k = (tt / 2.6f).coerceIn(0f, 1f)
    val scroll = stopAt + (1f - k) * (1f - k) * 900f
    val found = ((tt - 2.8f) / 0.6f).coerceIn(0f, 1f)
    val phrase = ((tt - 3.8f) / 0.8f).coerceIn(0f, 1f)
    Column(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(Color(0xF00B0D12)).border(1.dp, Color(0xFF2E3442), RoundedCornerShape(10.dp))) {
        Box(Modifier.fillMaxWidth().height(44.dp).background(Color(0xFF161A22)).padding(horizontal = 18.dp), contentAlignment = Alignment.CenterStart) {
            Text(t(Ui.BEACON_BOARD), fontSize = 15.sp, fontFamily = Mono, color = Color(0xFF8A93A6))
        }
        Box(Modifier.fillMaxWidth().height(250.dp).clip(RoundedCornerShape(0.dp))) {
            // Unbounded: laid out in full, then slid up behind the window (in the window's height the rows collapsed).
            Column(Modifier.wrapContentHeight(align = Alignment.Top, unbounded = true).offset(y = (-scroll).dp)) {
                // The board goes round, so a fast scroll never runs out.
                for (rep in 0 until 5) for ((i, post) in LOG_POSTS.withIndex()) {
                    val the = rep == 1 && i == BEACON_POST
                    Box(Modifier.fillMaxWidth().height(rowH.dp).then(if (the && found > 0f) Modifier.background(HoloAmber.copy(alpha = 0.12f * found)) else Modifier).padding(horizontal = 18.dp),
                        contentAlignment = Alignment.CenterStart) {
                        Text(if (the) withTells(post, listOf("is", "anyone", "free"), found, Color(0xFFB8C0CE)) else androidx.compose.ui.text.AnnotatedString(post),
                            fontSize = 14.sp, fontFamily = Mono, color = Color(0xFFB8C0CE), maxLines = 1)
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Text(t(Ui.BEACON_PHRASE), fontSize = 46.sp, fontFamily = Typewriter, color = HoloAmber.copy(alpha = phrase),
                modifier = Modifier.graphicsLayer { translationY = (1f - phrase) * -60f * density; scaleX = 0.8f + 0.2f * phrase; scaleY = 0.8f + 0.2f * phrase })
        }
    }
}

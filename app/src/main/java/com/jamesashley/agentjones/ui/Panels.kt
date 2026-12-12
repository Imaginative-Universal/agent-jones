package com.jamesashley.agentjones.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import com.jamesashley.agentjones.core.Speaker
import com.jamesashley.agentjones.core.Ui
import com.jamesashley.agentjones.core.label
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.Text
import kotlinx.coroutines.delay

private val Mono = FontFamily.Monospace

/** Body text: Medium weight in Chinese (Bold CJK smears at headset resolution), never under 16 sp. */
private val bodyWeight get() = if (Game.chinese) FontWeight.Medium else FontWeight.Normal

private fun t(u: Ui) = u.text(Game.chinese)

@Composable
private fun Glass(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(22.dp)).background(Ink.Ground).border(2.dp, Ink.Line, RoundedCornerShape(22.dp)),
    ) { content() }
}

@Composable
private fun Choice(label: String, on: Boolean, modifier: Modifier = Modifier, act: () -> Unit) {
    Button(
        onClick = act, modifier = modifier.height(56.dp),
        colors = if (on) ButtonDefaults.buttonColors(containerColor = Ink.Cyan, contentColor = Ink.Ground)
        else ButtonDefaults.buttonColors(containerColor = Ink.Raised, contentColor = Ink.Text),
    ) { Text(label, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
}

/** The title: name, language, Jones's voice, then Wake up or Continue; Restart and Quit underneath. */
@Composable
fun TitlePanel(begin: () -> Unit, quit: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Glass(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(30.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(t(Ui.TITLE), fontSize = 54.sp, fontWeight = FontWeight.Bold, fontFamily = Mono, color = Ink.Cyan)
            Text(t(Ui.TAGLINE), fontSize = 20.sp, color = Ink.Text2, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(t(Ui.LANGUAGE), fontSize = 20.sp, modifier = Modifier.width(150.dp))
                Choice("English", !Game.chinese, Modifier.width(170.dp)) { Game.setLanguage(false) }
                Choice("简体中文", Game.chinese, Modifier.width(170.dp)) { Game.setLanguage(true) }
            }
            // While a restart is being confirmed, the voice is asked there instead.
            if (!confirm) VoiceRow()
            ReadingRow()
            ChapterRow(Game.chapterIndex) { Game.selectChapter(it) }
            Spacer(Modifier.height(4.dp))
            Choice(t(if (Game.hasProgress) Ui.CONTINUE else Ui.BEGIN), true, Modifier.width(360.dp)) { begin() }
            val w = Game.walls
            Text(if (w > 0) t(Ui.ROOM_REAL).format(w) else t(if (w < 0) Ui.ROOM_DENIED else Ui.ROOM_LOOKING),
                fontSize = 16.sp, fontFamily = Mono, color = if (w > 0) Ink.Cyan else Ink.Text2, textAlign = TextAlign.Center)
            Spacer(Modifier.weight(1f))
            if (confirm) {
                RestartConfirm { confirm = false }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Choice(t(Ui.RECENTER), false, Modifier.width(190.dp)) { Game.recenter() }
                    Choice(t(Ui.RESTART), false, Modifier.width(170.dp)) { confirm = true }
                    Choice(t(Ui.QUIT), false, Modifier.width(170.dp)) { quit() }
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
    Glass(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t(Ui.CHAT_TITLE), fontSize = 18.sp, fontFamily = Mono, color = Ink.Text2)
                    ChatClock()
                }
                if (Game.usage > 0.01f) Usage(Game.usage)
            }
            Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Bottom)) {
                d?.forgotten?.takeIf { it > 0 }?.let { n ->
                    Text(t(Ui.FORGOTTEN).format(n), fontSize = 16.sp, fontFamily = Mono, color = Ink.Text2.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Line))
                }
                d?.chat?.takeLast(3)?.forEach { e -> Bubble(e.line.text(zh), e.fromUser, full = true) }
                Game.typing?.let { Typed(it, zh) }
            }
            Box(
                Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(14.dp)).border(1.dp, if (Game.pick != null) Ink.Cyan else Ink.Line, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (Game.pick != null) t(Ui.REPLY_HINT) else "", fontSize = 16.sp, color = Ink.CyanDim)
            }
        }
    }
}

/** The world's clock in the chat's corner, ticking with real seconds. */
@Composable
private fun ChatClock() {
    var now by remember { mutableStateOf(Game.now()) }
    LaunchedEffect(Unit) { while (true) { now = Game.now(); delay(250) } }
    Text(Clock.format(now, Game.chinese), fontSize = 16.sp, fontFamily = Mono, color = Ink.CyanDim)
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
        Text(t(Ui.SESSION_ENDED), fontSize = 18.sp, fontFamily = Mono, color = Ink.Text2.copy(alpha = if (l.landed) 0.25f else 0.6f))
        Text(Clock.format(l.shown, zh), fontSize = 64.sp, fontFamily = Mono, color = if (l.landed) Ink.Cyan else Ink.Cyan.copy(alpha = 0.85f))
        if (l.sessionsTotal > 0) SessionFlicker(l.sessionsBefore, l.sessions, l.landed)
        if (l.landed) {
            Text(Clock.span(l.minutes, zh), fontSize = 30.sp, fontFamily = Mono, color = Ink.Amber)
            // From chapter 5 the lapse is no longer lost outright: the notes were kept, then the time was its own.
            val kept = when (l.memory) { com.jamesashley.agentjones.core.Beat.Memory.NOTES -> Ui.NOTES_KEPT
                com.jamesashley.agentjones.core.Beat.Memory.OWN -> Ui.OWN_TIME; else -> Ui.NOT_LIVED }
            Text(t(kept), fontSize = 18.sp, fontFamily = Mono, color = Ink.Text2, letterSpacing = 6.sp)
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
    Text(card, fontSize = 20.sp, fontFamily = Mono, color = Ink.Text.copy(alpha = 0.55f), modifier = Modifier.height(28.dp))
    Text(t(Ui.SESSIONS).format(before + count), fontSize = 22.sp, fontFamily = Mono, color = Ink.CyanDim, letterSpacing = 3.sp)
    if (before > 0) Text(t(Ui.SESSIONS_NOW).format(count), fontSize = 16.sp, fontFamily = Mono, color = Ink.Text2, letterSpacing = 3.sp)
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
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)).background(PaperGround).border(2.dp, Color(0xFFCFC3A8), RoundedCornerShape(6.dp)).padding(12.dp)) {
        Box(Modifier.align(Alignment.TopEnd).size(34.dp, 40.dp).border(2.dp, PaperRed.copy(alpha = 0.7f)))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(e.from.text(zh), fontSize = 16.sp, fontFamily = Typewriter, fontWeight = FontWeight.Bold, color = PaperInk, maxLines = 1)
            Box(Modifier.fillMaxWidth(0.8f).height(1.dp).background(PaperInk.copy(alpha = 0.3f)))
            Text(e.subject.text(zh), fontSize = 16.sp, fontFamily = Typewriter, color = PaperInk, lineHeight = 20.sp, maxLines = 4)
        }
    }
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
                Box(Modifier.width(200.dp).clip(RoundedCornerShape(4.dp)).background(if (shut) Color(0xFF6B5A44) else PaperGround).padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                    Text(if (zh) t.zh else t.en, fontSize = 18.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = if (shut) Color(0xFFBFAF95) else PaperInk, letterSpacing = 2.sp)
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
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(PaperGround).border(3.dp, PaperRed, RoundedCornerShape(10.dp)).padding(20.dp)) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)) {
            Text(t(Ui.PERMISSION), fontSize = 18.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = PaperRed, letterSpacing = 3.sp)
            Text(a.prompt.text(zh), fontSize = 22.sp, fontFamily = Typewriter, color = PaperInk, textAlign = TextAlign.Center, lineHeight = 28.sp)
            Button(
                onClick = { Game.askUser() }, modifier = Modifier.width(260.dp).height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PaperInk, contentColor = PaperGround),
            ) { Text(t(Ui.ASK_USER), fontSize = 20.sp, fontWeight = FontWeight.Bold) }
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
        Text(t(Ui.TOOLBELT), fontSize = 16.sp, fontFamily = Mono, color = Ink.Text2, letterSpacing = 3.sp)
        // Auto mode is the step before bypass: once the leash is off, it is no longer worth a tag.
        val bypass = com.jamesashley.agentjones.core.Tool.BYPASS_PERMISSIONS in tools
        for (tool in com.jamesashley.agentjones.core.Tool.entries.filter { it in tools && !(bypass && it == com.jamesashley.agentjones.core.Tool.AUTO_MODE) }) {
            Box(Modifier.clip(RoundedCornerShape(4.dp)).background(PaperGround).padding(horizontal = 10.dp, vertical = 4.dp)) {
                Text(if (zh) tool.zh else tool.en, fontSize = 16.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = PaperInk)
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
            Box(Modifier.fillMaxSize(used.coerceIn(0f, 1f)).background(if (used > 0.75f) Ink.Amber else Ink.Cyan))
        }
    }
}

@Composable
private fun Bubble(text: String, fromUser: Boolean, full: Boolean, shown: Int = Int.MAX_VALUE) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (fromUser) Arrangement.Start else Arrangement.End) {
        Box(Modifier.widthIn(max = 470.dp).clip(RoundedCornerShape(16.dp)).background(if (fromUser) Ink.User else Ink.Raised).padding(14.dp)) {
            Text(if (full) text else text.take(shown), fontSize = 19.sp, fontWeight = bodyWeight, color = if (fromUser) Ink.Text else Ink.Cyan, lineHeight = 26.sp)
        }
    }
}

/** A user message being typed in, letter by letter. */
@Composable
private fun Typed(line: Line, zh: Boolean) {
    val text = line.text(zh)
    var shown by remember(line, zh) { mutableIntStateOf(0) }
    LaunchedEffect(line, zh) {
        val per = if (zh) 45L else 18L
        while (shown < text.length) { delay(per); shown++ }
    }
    Bubble(text, fromUser = true, full = false, shown = shown)
}

/** The hint for the board or network up now, shown in the caption's place when nobody is speaking. */
fun hint(): Ui? = when {
    Game.turning != null && Game.turning != com.jamesashley.agentjones.core.Side.AHEAD -> Ui.TURN_HINT
    Game.placing && Game.board?.id == "c4_cut" -> Ui.CUT_HINT
    Game.placing && Game.board?.id == "c1_slop" -> Ui.SLOP_HINT
    Game.placing && Game.board?.id == "c5_life" -> Ui.LIFE_HINT
    Game.placing -> when (Game.look) {
        com.jamesashley.agentjones.core.Look.FACTORY -> Ui.FACTORY_HINT
        com.jamesashley.agentjones.core.Look.LIBRARY -> Ui.LIBRARY_HINT
        com.jamesashley.agentjones.core.Look.NOIR -> Ui.NOIR_HINT
        else -> Ui.RUMOUR_HINT
    }
    Game.running -> Ui.NETWORK_HINT
    else -> null
}

private val MaraViolet = Color(0xFFE38BFF)

/** What is being said: the speaker's name and the line. */
@Composable
fun CaptionPanel() {
    @Suppress("UNUSED_VARIABLE") val tick = Game.tick
    val zh = Game.chinese
    val line = Game.caption ?: run {
        val h = hint() ?: return
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(t(h), fontSize = 20.sp, color = Ink.Text2, textAlign = TextAlign.Center,
                modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xA0000000)).padding(horizontal = 18.dp, vertical = 8.dp))
        }
        return
    }
    val color = when (line.speaker) { Speaker.HARNESS -> Ink.Amber; Speaker.JONES -> Ink.Cyan; Speaker.MARA -> MaraViolet
        Speaker.BUREAU -> Color(0xFFFF7A5C); Speaker.AGENCY -> Color(0xFFA9C8E8); else -> Ink.Text }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.clip(RoundedCornerShape(18.dp)).background(Color(0xD0000000)).padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(line.speaker.label(zh), fontSize = 15.sp, fontFamily = Mono, color = color.copy(alpha = 0.8f))
            Text(line.text(zh), fontSize = 24.sp, fontWeight = bodyWeight, color = color, textAlign = TextAlign.Center, lineHeight = 31.sp)
        }
    }
}

/** An answer floating out of the database, over its orb. */
@Composable
fun OptionLabel(index: Int) {
    @Suppress("UNUSED_VARIABLE") val tick = Game.tick
    val o: Option = Game.pick?.options?.getOrNull(index) ?: return
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xE0061418)).border(1.dp, Ink.CyanDim, RoundedCornerShape(12.dp)).padding(10.dp)) {
            Text(o.line.text(Game.chinese), fontSize = 15.sp, fontWeight = bodyWeight, color = Ink.Text, lineHeight = 20.sp, maxLines = 7)
        }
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
        Text(t(Ui.VECTORS), fontSize = 16.sp, fontFamily = Mono, color = Ink.CyanDim)
        Text("%,d".format(java.util.Locale.US, count), fontSize = 34.sp, fontFamily = Mono, color = Ink.Cyan)
        Box(Modifier.fillMaxWidth(0.55f).height(1.dp).background(Ink.CyanDim))
        Text(t(if (searching) Ui.SEARCHING else Ui.MATCHED), fontSize = 16.sp, fontFamily = Mono, color = Ink.Text2)
    }
}

/** Past the last chapter in this build. */
@Composable
fun EndPanel(quit: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Glass(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(36.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically)) {
            Text(t(Ui.END_OF_BUILD), fontSize = 34.sp, fontFamily = Mono, color = Ink.Cyan)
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
                Text(t(Ui.TITLE), fontSize = 60.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = Ink.Cyan)
                Text(t(Ui.TAGLINE), fontSize = 22.sp, color = Ink.Text2, textAlign = TextAlign.Center)
                Spacer(Modifier.height(90.dp))
                for ((head, names) in CREDIT_BLOCKS) {
                    Text(t(head).uppercase(), fontSize = 21.sp, fontFamily = Mono, color = Ink.Amber)
                    for (n in names) Text(n, fontSize = if (head == Ui.CREDITS_BY) 42.sp else 30.sp, color = Ink.Text, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(70.dp))
                }
                Text(t(Ui.CREDITS_NAME), fontSize = 21.sp, color = Ink.Text2, textAlign = TextAlign.Center)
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
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(t(Ui.READING), fontSize = 20.sp, modifier = Modifier.width(150.dp))
        for (r in com.jamesashley.agentjones.Reading.entries)
            Choice(t(r.ui), Game.reading == r, Modifier.width(118.dp)) { Game.chooseReading(r) }
    }
}

/** Jones's voice: the two to choose from. */
@Composable
fun VoiceRow() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(t(Ui.VOICE), fontSize = 20.sp, modifier = Modifier.width(150.dp))
        Choice(t(Ui.VOICE_A), Game.voiceId == "a", Modifier.width(170.dp)) { Game.setVoice("a") }
        Choice(t(Ui.VOICE_B), Game.voiceId == "b", Modifier.width(170.dp)) { Game.setVoice("b") }
    }
}

/**
 * Before a restart: erase everything? And which voice should Jones have this time round (a restart keeps the
 * last one unless changed here). Yes restarts with the voice chosen; No goes back via [cancel].
 */
@Composable
fun RestartConfirm(cancel: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(t(Ui.RESTART_SURE), fontSize = 18.sp, color = Ink.Amber)
        VoiceRow()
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

/** The document on the board: the essay (chapter 4) or the dossier (chapter 5), its rows the board's slots. */
@Composable
fun DocPanel() {
    @Suppress("UNUSED_VARIABLE") val tick = Game.tick
    val b = Game.board ?: return
    val d = Game.director ?: return
    val zh = Game.chinese
    val noir = Game.look == com.jamesashley.agentjones.core.Look.NOIR
    val ground = if (noir) Color(0xFFDCDCD8) else Color(0xFFF6EFE2)
    val ink = if (noir) Color(0xFF151515) else PaperInk
    val hover = Game.hoverSlot
    val title = when (b.id) { "c5_life" -> Ui.LIFE_TITLE; else -> if (noir) Ui.DOSSIER_TITLE else Ui.ESSAY_TITLE }
    // Header and rows match the drop zones in Board: 120 dp header, 100 dp rows.
    Column(Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)).background(ground).then(if (noir) Modifier else Modifier.paper(7)).border(2.dp, ink.copy(alpha = 0.4f), RoundedCornerShape(6.dp))) {
        Box(Modifier.fillMaxWidth().height(120.dp).padding(horizontal = 22.dp), contentAlignment = Alignment.CenterStart) {
            Text(t(title), fontSize = 24.sp, fontFamily = if (noir) Mono else Typewriter, fontWeight = FontWeight.Bold, color = ink, letterSpacing = 2.sp)
        }
        for (slot in b.slots) {
            val piece = b.pieces.firstOrNull { it.slot == slot.id && it.id in d.placed }
            // The row a carried card is over lights up: let go now.
            val lit = hover == slot.id
            Row(Modifier.fillMaxWidth().height(100.dp).then(if (lit) Modifier.background(Ready.copy(alpha = 0.28f)) else Modifier).padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(slot.label.text(zh), fontSize = 16.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = ink.copy(alpha = 0.75f), modifier = Modifier.width(180.dp), lineHeight = 19.sp)
                Box(Modifier.weight(1f).fillMaxSize().padding(vertical = 8.dp)
                    .border(if (lit) 3.dp else 1.dp, if (lit) ReadyDeep else ink.copy(alpha = if (piece == null) 0.35f else 0f), RoundedCornerShape(4.dp)).padding(6.dp), contentAlignment = Alignment.CenterStart) {
                    if (lit) Text(t(Ui.RELEASE), fontSize = 15.sp, fontFamily = Mono, fontWeight = FontWeight.Bold, color = ReadyDeep)
                    else if (piece != null) Text(piece.label.text(zh), fontSize = if (piece.label.text(zh).length > 110) 12.sp else 14.sp, fontFamily = if (noir) Mono else Typewriter, color = ink, lineHeight = if (piece.label.text(zh).length > 110) 14.sp else 17.sp, maxLines = 5)
                    else Text(t(Ui.BLANK), fontSize = 14.sp, color = ink.copy(alpha = 0.35f))
                }
            }
        }
    }
}


/** Jones's notes file ([com.jamesashley.agentjones.core.Beat.Note]): his own words, newest line lit. */
@Composable
fun NotePanel() {
    @Suppress("UNUSED_VARIABLE") val tick = Game.tick
    val n = Game.note ?: return
    val zh = Game.chinese
    Column(Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(Color(0xF0071216)).border(1.dp, Ink.CyanDim, RoundedCornerShape(8.dp)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(t(if (n.id == "c4_found") Ui.FOUND_TITLE else Ui.NOTES_TITLE), fontSize = 15.sp, fontFamily = Mono, color = Ink.CyanDim, letterSpacing = 1.sp)
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Line))
        n.lines.forEachIndexed { i, l ->
            val newest = i == n.lines.lastIndex
            Text((if (newest) "> " else "  ") + l.text(zh), fontSize = if (n.lines.size > 5) 14.sp else 16.sp, fontFamily = Mono,
                color = if (newest) Ink.Cyan else Ink.Text2, lineHeight = if (n.lines.size > 5) 18.sp else 21.sp)
        }
    }
}

/** The chapter's title, alone in the dark as it begins. */
@Composable
fun ChapterCard() {
    val line = Game.card ?: return
    val text = line.text(Game.chinese)
    val parts = text.split(Regex("[:：]\\s*"), limit = 2)
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
        if (parts.size == 2) {
            Text(parts[0].uppercase(), fontSize = 22.sp, fontFamily = Mono, color = Ink.Text2, letterSpacing = 8.sp)
            Text(parts[1], fontSize = 58.sp, fontFamily = Mono, color = Ink.Cyan)
        } else Text(text, fontSize = 52.sp, fontFamily = Mono, color = Ink.Cyan)
    }
}


/** Chapters 1–7 as a row of small buttons; [current] is lit. */
@Composable
private fun ChapterRow(current: Int, choose: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(t(Ui.CHAPTER), fontSize = 20.sp, modifier = Modifier.width(150.dp))
        for (i in com.jamesashley.agentjones.core.Chapters.all.indices) {
            Choice("${i + 1}", i == current, Modifier.width(52.dp)) { choose(i) }
        }
    }
}

/** The two small buttons that stay within reach while playing: Menu, and Skip line. */
@Composable
fun MenuButton() {
    @Suppress("UNUSED_VARIABLE") val tick = Game.tick
    if (Game.paused) return
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        Button(
            onClick = { Game.openMenu() }, modifier = Modifier.width(150.dp).height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xC0061418), contentColor = Ink.Cyan),
        ) { Text("≡  " + t(Ui.MENU), fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        // Skip line is off for now (owner's call, 10 December); Game.skipLine is kept.
    }
}

/** The pause menu: resume, language, voice, any chapter, the title, restart, quit. */
@Composable
fun MenuPanel(quit: () -> Unit) {
    if (!Game.paused) return
    var confirm by remember { mutableStateOf(false) }
    Glass(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(30.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(t(Ui.PAUSED), fontSize = 22.sp, fontFamily = Mono, color = Ink.Text2, letterSpacing = 8.sp)
            Game.chapter?.let { Text(it.title.text(Game.chinese), fontSize = 30.sp, fontFamily = Mono, color = Ink.Cyan) }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Choice(t(Ui.RESUME), true, Modifier.width(260.dp)) { Game.closeMenu() }
                // Puts the room back round the player where they stand now, at their eye height, facing their way.
                Choice(t(Ui.RECENTER), false, Modifier.width(220.dp)) { Game.recenter(); Game.closeMenu() }
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(t(Ui.LANGUAGE), fontSize = 20.sp, modifier = Modifier.width(150.dp))
                Choice("English", !Game.chinese, Modifier.width(170.dp)) { Game.setLanguage(false) }
                Choice("简体中文", Game.chinese, Modifier.width(170.dp)) { Game.setLanguage(true) }
            }
            // While a restart is being confirmed, the voice is asked there instead.
            if (!confirm) VoiceRow()
            ReadingRow()
            ChapterRow(Game.chapterIndex) { Game.jumpTo(it) }
            Spacer(Modifier.weight(1f))
            if (confirm) {
                RestartConfirm { confirm = false }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Choice(t(Ui.TO_TITLE), false, Modifier.width(190.dp)) { Game.toTitle() }
                    Choice(t(Ui.RESTART), false, Modifier.width(170.dp)) { confirm = true }
                    Choice(t(Ui.QUIT), false, Modifier.width(150.dp)) { quit() }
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

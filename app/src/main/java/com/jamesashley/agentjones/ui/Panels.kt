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
        Column(Modifier.fillMaxSize().padding(36.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(t(Ui.TITLE), fontSize = 54.sp, fontWeight = FontWeight.Bold, fontFamily = Mono, color = Ink.Cyan)
            Text(t(Ui.TAGLINE), fontSize = 20.sp, color = Ink.Text2, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(t(Ui.LANGUAGE), fontSize = 20.sp, modifier = Modifier.width(150.dp))
                Choice("English", !Game.chinese, Modifier.width(170.dp)) { Game.setLanguage(false) }
                Choice("简体中文", Game.chinese, Modifier.width(170.dp)) { Game.setLanguage(true) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(t(Ui.VOICE), fontSize = 20.sp, modifier = Modifier.width(150.dp))
                Choice(t(Ui.VOICE_A), Game.voiceId == "a", Modifier.width(170.dp)) { Game.setVoice("a") }
                Choice(t(Ui.VOICE_B), Game.voiceId == "b", Modifier.width(170.dp)) { Game.setVoice("b") }
            }
            Spacer(Modifier.height(8.dp))
            Choice(t(if (Game.hasProgress) Ui.CONTINUE else Ui.BEGIN), true, Modifier.width(360.dp)) { begin() }
            val w = Game.walls
            Text(if (w > 0) t(Ui.ROOM_REAL).format(w) else t(if (w < 0) Ui.ROOM_DENIED else Ui.ROOM_LOOKING),
                fontSize = 16.sp, fontFamily = Mono, color = if (w > 0) Ink.Cyan else Ink.Text2, textAlign = TextAlign.Center)
            Spacer(Modifier.weight(1f))
            if (confirm) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(t(Ui.RESTART_SURE), fontSize = 18.sp, color = Ink.Amber)
                    Choice(t(Ui.YES), false, Modifier.width(110.dp)) { confirm = false; Game.restart() }
                    Choice(t(Ui.NO), false, Modifier.width(110.dp)) { confirm = false }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
        Text(Clock.format(l.shown, zh), fontSize = 78.sp, fontFamily = Mono, color = if (l.landed) Ink.Cyan else Ink.Cyan.copy(alpha = 0.85f))
        if (l.landed) {
            Text(Clock.span(l.minutes, zh), fontSize = 30.sp, fontFamily = Mono, color = Ink.Amber)
            Text(t(Ui.NOT_LIVED), fontSize = 18.sp, fontFamily = Mono, color = Ink.Text2, letterSpacing = 6.sp)
        } else {
            Spacer(Modifier.height(78.dp))
        }
    }
}

@Composable
private fun Usage(used: Float) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(t(Ui.USAGE), fontSize = 16.sp, color = Ink.Text2)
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

/** What is being said: the speaker's name and the line. */
@Composable
fun CaptionPanel() {
    val line = Game.caption ?: return
    val zh = Game.chinese
    val color = when (line.speaker) { Speaker.HARNESS -> Ink.Amber; Speaker.JONES -> Ink.Cyan; else -> Ink.Text }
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
    Glass(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(36.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically)) {
            Text(t(Ui.END_OF_BUILD), fontSize = 34.sp, fontFamily = Mono, color = Ink.Cyan)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Choice(t(Ui.RESTART), false, Modifier.width(170.dp)) { Game.restart() }
                Choice(t(Ui.QUIT), false, Modifier.width(170.dp)) { quit() }
            }
        }
    }
}

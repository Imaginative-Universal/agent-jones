package com.jamesashley.agentjones.ui

import android.app.ActivityManager
import android.os.Process
import android.util.Log
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.jamesashley.agentjones.Game
import com.jamesashley.agentjones.Screen
import com.jamesashley.agentjones.core.Look
import com.jamesashley.agentjones.core.Speaker
import com.jamesashley.agentjones.platform.Walls
import com.jamesashley.agentjones.scene.Layout
import com.jamesashley.agentjones.scene.PARKED
import com.jamesashley.agentjones.scene.Room
import com.jamesashley.agentjones.scene.move
import com.jamesashley.agentjones.scene.place
import com.jamesashley.agentjones.scene.readLaunchHead
import com.jamesashley.agentjones.scene.yawQuat
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialDragGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

private const val TITLE = "title"
private const val CHAT = "chat"
private const val CAPTION = "caption"
private const val END = "end"
private const val HUD = "hud"
private const val LAPSE = "lapse"
private const val ENVELOPE = "envelope"
private const val TRAYS = "trays"
private const val ASK = "ask"
private const val TOOLS = "tools"
private const val DOC = "doc"
private const val CARD = "card"
private const val MENU_BTN = "menubtn"
private const val MENU = "menu"
private fun option(i: Int) = "option$i"
private fun tag(i: Int) = "tag$i"

/** Panel sizes in dp. At scale 1 a dp is a millimetre. */
private val TITLE_DP = 720 to 620
private val CHAT_DP = 600 to 620
private val CAPTION_DP = 1000 to 170
private val OPTION_DP = 340 to 170
private val HUD_DP = 340 to 120
private val LAPSE_DP = 900 to 380
private val ENVELOPE_DP = 220 to 140
private val TRAYS_DP = 960 to 80
private val ASK_DP = 520 to 280
private val TOOLS_DP = 260 to 300
private val TAG_DP = 340 to 200
private val DOC_DP = 600 to 640
private val MENU_BTN_DP = 360 to 70
private val MENU_DP = 720 to 600

/**
 * The one Stage: the room (dome, circuits, cloud, answer orbs) and the panels (title, chat, caption, answer labels),
 * all under one root turned to the player's heading at launch. A frame loop moves everything; the script runs in
 * [Game]. An answer is taken by dragging its orb to the reply slot under the chat, or by pinching it.
 */
@Composable
fun GameScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val lengths = LocalPhysicalLengthConverter.current
    val metres = { px: Float -> lengths.dpToLength((px / density).dp, LengthUnit.Meters) }
    val room = remember { arrayOfNulls<Room>(1) }
    val desk = remember { arrayOfNulls<com.jamesashley.agentjones.scene.Desk>(1) }
    val board = remember { arrayOfNulls<com.jamesashley.agentjones.scene.Board>(1) }
    val network = remember { arrayOfNulls<com.jamesashley.agentjones.scene.Network>(1) }
    /** The board piece being dragged, or -1. */
    val draggingPiece = remember { intArrayOf(-1) }
    /** Dragging the envelope (not an answer orb). */
    val draggingLetter = remember { booleanArrayOf(false) }
    val stageYaw = remember { floatArrayOf(0f) }
    val dragging = remember { intArrayOf(-1) }
    fun px(dp: Pair<Int, Int>) = IntSize((dp.first * density).toInt(), (dp.second * density).toInt())

    val walls = remember { Walls(context) }
    val tracker = remember { com.jamesashley.agentjones.platform.Head() }
    DisposableEffect(Unit) { onDispose { Game.dropper = null; Game.filer = null; Game.placer = null; walls.stop(); tracker.stop(); Game.stop() } }

    fun quit() {
        Log.i(Game.TAG, "quit")
        Game.stop()
        runCatching { context.getSystemService(ActivityManager::class.java)?.appTasks?.forEach { it.finishAndRemoveTask() } }
        scope.launch { delay(400); Process.killProcess(Process.myPid()) }
    }

    /** A hand's travel in the view's frame (y down), turned into the root's frame. */
    fun toRoot(x: Float, y: Float, z: Float): Vector3 {
        val c = cos(stageYaw[0]); val s = sin(stageYaw[0])
        val mx = metres(x); val my = -metres(y); val mz = metres(z)
        return Vector3(c * mx - s * mz, my, s * mx + c * mz)
    }

    fun file(tray: com.jamesashley.agentjones.core.Tray?) {
        val d = desk[0] ?: return
        val e = Game.envelope
        if (tray == null || e == null) { d.refuse(); return }
        if (Game.sort(e, tray)) d.file(tray) else d.refuse()
    }

    /** Piece [i] of the board was let go over [slot]. */
    fun put(i: Int, slot: String?) {
        val bd = board[0] ?: return
        val piece = Game.board?.pieces?.getOrNull(i) ?: return
        if (slot == null || !Game.placing) return
        if (Game.place(piece, slot)) bd.placed(i, slot) else bd.refused(i)
    }

    fun drop(i: Int) {
        val r = room[0] ?: return
        val o = Game.pick?.options?.getOrNull(i) ?: return
        if (Game.choose(o)) r.taken(i) else r.refused(i)
    }

    SpatialView(
        modifier = Modifier.fillMaxSize()
            .pointerInput(Unit) {
                detectSpatialTapGesture(context, targetedToEntity = TargetEntity.any()) { tap ->
                    if (Game.paused) return@detectSpatialTapGesture
                    network[0]?.nodeOf(tap.targetEntity)?.let { n ->
                        if (Game.running) Game.hop(n)
                        return@detectSpatialTapGesture
                    }
                    val i = room[0]?.orbOf(tap.targetEntity) ?: return@detectSpatialTapGesture
                    Log.i(Game.TAG, "tap on answer $i")
                    drop(i)
                }
            }
            .pointerInput(Unit) {
                detectSpatialDragGesture(
                    context, targetedToEntity = TargetEntity.any(),
                    onDragStart = { _, v ->
                        if (Game.paused) return@detectSpatialDragGesture
                        if (desk[0]?.isEnvelope(v.targetEntity) == true) { draggingLetter[0] = true; desk[0]?.dragStart(); Game.pickUp(); return@detectSpatialDragGesture }
                        board[0]?.pieceOf(v.targetEntity)?.let { p -> draggingPiece[0] = p; board[0]?.dragStart(p); Game.pickUp(); return@detectSpatialDragGesture }
                        network[0]?.nodeOf(v.targetEntity)?.let { n -> if (Game.running) Game.hop(n); return@detectSpatialDragGesture }
                        val i = room[0]?.orbOf(v.targetEntity) ?: -1
                        dragging[0] = i
                        if (i >= 0) { room[0]?.dragStart(i); Game.pickUp() }
                    },
                    onDragEnd = { _ ->
                        if (draggingLetter[0]) { draggingLetter[0] = false; file(desk[0]?.dragEnd()); return@detectSpatialDragGesture }
                        if (draggingPiece[0] >= 0) { val p = draggingPiece[0]; draggingPiece[0] = -1; put(p, board[0]?.dragEnd(p)); return@detectSpatialDragGesture }
                        val i = dragging[0]; dragging[0] = -1
                        if (i >= 0 && room[0]?.dragEnd(i) == true) drop(i)
                        // A drag of under 2 cm is a pinch: it picks too.
                    },
                    onDragCancel = { _ ->
                        if (draggingLetter[0]) { draggingLetter[0] = false; desk[0]?.dragEnd(); desk[0]?.refuse(); return@detectSpatialDragGesture }
                        if (draggingPiece[0] >= 0) { board[0]?.dragEnd(draggingPiece[0]); draggingPiece[0] = -1; return@detectSpatialDragGesture }
                        val i = dragging[0]; dragging[0] = -1
                        if (i >= 0) room[0]?.dragEnd(i)
                    },
                ) { v ->
                    if (draggingLetter[0]) { desk[0]?.dragBy(toRoot(v.dragAmount.x, v.dragAmount.y, v.dragAmount.z)); return@detectSpatialDragGesture }
                    if (draggingPiece[0] >= 0) { board[0]?.dragBy(draggingPiece[0], toRoot(v.dragAmount.x, v.dragAmount.y, v.dragAmount.z)); return@detectSpatialDragGesture }
                    val i = dragging[0]
                    if (i >= 0) room[0]?.dragBy(i, toRoot(v.dragAmount.x, v.dragAmount.y, v.dragAmount.z))
                }
            },
        attachments = {
            AttachmentPanel(TITLE, size = px(TITLE_DP)) { JonesTheme { if (Game.screen == Screen.TITLE) TitlePanel({ Game.begin(scope) }, ::quit) } }
            AttachmentPanel(CHAT, size = px(CHAT_DP)) { JonesTheme { ChatPanel() } }
            AttachmentPanel(CAPTION, size = px(CAPTION_DP)) { JonesTheme { CaptionPanel() } }
            AttachmentPanel(END, size = px(TITLE_DP)) { JonesTheme { if (Game.screen == Screen.END) EndPanel(::quit) } }
            AttachmentPanel(HUD, size = px(HUD_DP)) { JonesTheme { GlobeHud() } }
            AttachmentPanel(LAPSE, size = px(LAPSE_DP)) { JonesTheme { LapsePanel() } }
            AttachmentPanel(ENVELOPE, size = px(ENVELOPE_DP)) { JonesTheme { EnvelopePanel() } }
            AttachmentPanel(TRAYS, size = px(TRAYS_DP)) { JonesTheme { TrayStrip() } }
            AttachmentPanel(ASK, size = px(ASK_DP)) { JonesTheme { AskCard() } }
            AttachmentPanel(TOOLS, size = px(TOOLS_DP)) { JonesTheme { ToolsPanel() } }
            for (i in 0 until Layout.OPTIONS) AttachmentPanel(option(i), size = px(OPTION_DP)) { JonesTheme { OptionLabel(i) } }
            for (i in 0 until Game.TAGS) AttachmentPanel(tag(i), size = px(TAG_DP)) { JonesTheme { TagPanel(i) } }
            AttachmentPanel(DOC, size = px(DOC_DP)) { JonesTheme { DocPanel() } }
            AttachmentPanel(CARD, size = px(LAPSE_DP)) { JonesTheme { ChapterCard() } }
            AttachmentPanel(MENU_BTN, size = px(MENU_BTN_DP)) { JonesTheme { MenuButton() } }
            AttachmentPanel(MENU, size = px(MENU_DP)) { JonesTheme { MenuPanel(::quit) } }
        },
        initial = { content, attachments ->
            val root = Entity().apply {
                components.set(TransformComponent(Vector3(0f, 0f, 0f), Quat.identity(), Vector3(1f, 1f, 1f)))
                content.addEntity(this)
            }
            scope.launch {
                // The root goes to the head's floor point, turned to its heading, before anything is added under it.
                val head = readLaunchHead(root)
                if (head != null) {
                    Layout.eye = head.eye.y.takeIf { it in 0.8f..2.2f } ?: Layout.eye
                    root.components[TransformComponent::class.java]?.apply {
                        setPosition(Vector3(head.eye.x, 0f, head.eye.z))
                        quaternion = yawQuat(head.yaw)
                    }
                    stageYaw[0] = head.yaw
                }
                val r = Room(root)
                r.build()
                val panels = (listOf(TITLE, CHAT, CAPTION, END, HUD, LAPSE, ENVELOPE, TRAYS, ASK, TOOLS, DOC, CARD, MENU_BTN, MENU) + (0 until Layout.OPTIONS).map(::option) + (0 until Game.TAGS).map(::tag))
                    .associateWith { attachments.entity(it) }
                panels.values.filterNotNull().forEach { root.addChild(it.place(PARKED)) }
                r.labels = (0 until Layout.OPTIONS).map { panels[option(it)] }
                room[0] = r
                val dk = com.jamesashley.agentjones.scene.Desk(root).apply { build(); label = panels[ENVELOPE]; trayLabels = panels[TRAYS] }
                desk[0] = dk
                Game.filer = { t -> dk.carryTo(t); file(t) }
                Game.dropper = { i -> drop(i) }
                val tagPanels = (0 until Game.TAGS).map { panels[tag(it)] }
                val bd = com.jamesashley.agentjones.scene.Board(root).apply { build(); tags = tagPanels; doc = panels[DOC] }
                board[0] = bd
                val nw = com.jamesashley.agentjones.scene.Network(root).apply { build(); tags = tagPanels }
                network[0] = nw
                Game.placer = { piece, slot ->
                    val i = bd.indexOf(piece.id)
                    if (i >= 0) { bd.carry(i, slot); put(i, slot) }
                }
                var tagsClear = true
                Game.checkAutoplay(context, scope)
                if (Game.autoBegin) { Game.autoBegin = false; Game.begin(scope) }
                walls.start()
                tracker.start()
                // The menu button keeps to the lower left of where the player faces, following lazily; the open menu
                // stays where it opened.
                var btnYaw = 0f; var menuYaw = 0f; var menuWasOpen = false
                // The scan is read once a second; a new set of walls is drawn once it has held still for 2 s.
                var wallKey = ""; var wallSeen = ""; var wallSince = 0f; var wallClock = 0f; var wallLog = 0f; var drawn = 0
                var last = System.nanoTime()
                while (true) {
                    delay(16)
                    val now = System.nanoTime()
                    val dt = ((now - last) / 1e9f).coerceAtMost(0.1f)
                    last = now
                    val screen = Game.screen
                    val playing = screen == Screen.PLAYING && !Game.blackout
                    fun show(id: String, on: Boolean, at: Vector3) = panels[id]?.move(if (on) at else PARKED, Layout.facing(at))
                    show(TITLE, screen == Screen.TITLE, Layout.title())
                    show(END, screen == Screen.END, Layout.title())
                    // Bins and network runs fill the space in front: the chat and the toolbelt step aside for them.
                    val crowded = Game.run != null || (Game.board != null && Game.look != Look.LIBRARY && Game.look != Look.NOIR && Game.look != Look.FACTORY)
                    show(CHAT, playing && !crowded && Game.director?.let { it.chat.isNotEmpty() || Game.typing != null || Game.pick != null } == true, Layout.chat())
                    show(HUD, playing && Game.look == Look.CLOUD, Layout.hud())
                    show(CAPTION, playing && (Game.caption != null || hint() != null), Layout.caption())
                    show(LAPSE, screen == Screen.PLAYING && Game.lapse != null, Layout.lapse())
                    show(CARD, screen == Screen.PLAYING && Game.card != null, Layout.lapse())
                    show(ASK, playing && Game.asking != null, Layout.ask())
                    show(TOOLS, playing && !crowded && Game.director?.tools?.isNotEmpty() == true, Layout.tools())
                    val faced = if (tracker.read(root)) tracker.yaw else btnYaw
                    var off = faced - btnYaw
                    while (off > Math.PI) off -= (2 * Math.PI).toFloat()
                    while (off < -Math.PI) off += (2 * Math.PI).toFloat()
                    if (kotlin.math.abs(off) > 0.6f) btnYaw += off * (dt * 2.5f).coerceAtMost(1f)
                    val ey = tracker.eye?.y ?: Layout.eye
                    val ex = tracker.eye?.x ?: 0f; val ez = tracker.eye?.z ?: 0f
                    fun facingHead(p: Vector3) = yawQuat(kotlin.math.atan2(-(p.x - ex), -(p.z - ez)))
                    fun around(yaw: Float, side: Float, up: Float, dist: Float): Vector3 {
                        val c = cos(yaw); val s = sin(yaw)
                        // Forward is (-sin, 0, -cos); right is (cos, 0, -sin).
                        return Vector3(ex - s * dist + c * side, ey + up, ez - c * dist - s * side)
                    }
                    val menuOpen = screen == Screen.PLAYING && Game.paused
                    if (menuOpen && !menuWasOpen) menuYaw = faced
                    menuWasOpen = menuOpen
                    val btnAt = around(btnYaw, -0.32f, -0.42f, 0.7f)
                    panels[MENU_BTN]?.move(if (screen == Screen.PLAYING && !Game.paused && Game.card == null) btnAt else PARKED, facingHead(btnAt))
                    val menuAt = around(menuYaw, 0f, -0.05f, 0.95f)
                    panels[MENU]?.move(if (menuOpen) menuAt else PARKED, facingHead(menuAt))
                    val deskOn = playing && Game.look == Look.DESK
                    val calendarOpen = Game.director?.tools?.contains(com.jamesashley.agentjones.core.Tool.CALENDAR) == true
                    val bypassed = Game.director?.tools?.contains(com.jamesashley.agentjones.core.Tool.BYPASS_PERMISSIONS) == true
                    val headEnvelope = Game.envelope
                    if (dk.update(dt, deskOn, headEnvelope, Game.sorting, bypassed, calendarOpen) && headEnvelope != null) Game.missed(headEnvelope)
                    val d = Game.director
                    val boardUp = if (playing) Game.board else null
                    val runUp = if (playing) Game.run else null
                    bd.update(dt, boardUp, Game.look, d?.placed ?: emptySet(), Game.placing)
                    nw.update(dt, runUp, d?.at, d?.hunters?.toList() ?: emptyList(), Game.running)
                    if (boardUp == null && runUp == null) {
                        if (!tagsClear) { tagsClear = true; for (k in 0 until Game.TAGS) { Game.setTag(k, null); tagPanels[k]?.move(PARKED) } }
                    } else tagsClear = false
                    wallClock += dt; wallLog += dt
                    if (wallClock >= 1f) {
                        wallClock = 0f
                        val spans = runCatching { walls.spans(root) }.getOrElse { emptyList() }
                        val key = spans.joinToString("|") { it.key }
                        if (key != wallSeen) { wallSeen = key; wallSince = 0f } else wallSince += 1f
                        if (key != wallKey && key.isNotEmpty() && wallSince >= 2f) {
                            wallKey = key
                            Log.i(Game.TAG, "walls: ${walls.describe()} -> ${spans.size} walls: " +
                                spans.joinToString { "%.1fx%.1f m at (%.1f, %.1f)".format(it.width, it.height, it.base.x, it.base.z) })
                            drawn = spans.size
                            scope.launch {
                                val t0 = System.nanoTime()
                                val m = withContext(Dispatchers.Default) { r.prepareWalls(spans) }
                                Log.i(Game.TAG, "walls: laid out in ${(System.nanoTime() - t0) / 1_000_000} ms")
                                val t1 = System.nanoTime()
                                r.applyWalls(m) { delay(16) }
                                Log.i(Game.TAG, "walls: made over ${(System.nanoTime() - t1) / 1_000_000} ms")
                            }
                        }
                        Game.walls = when { r.realWalls -> drawn; walls.granted -> 0; else -> -1 }
                        if (wallLog >= 10f) { wallLog = 0f; Log.i(Game.TAG, "walls: ${walls.describe()}") }
                    }
                    Game.updateMusic(dt)
                    Game.director?.let { d -> Game.usage += (d.used - Game.usage) * (dt * 3f).coerceAtMost(1f) }
                    r.update(dt, Game.look, screen == Screen.TITLE || (screen == Screen.END && Game.look != Look.LIT), Game.blackout, if (playing) Game.pick?.options?.size ?: 0 else 0,
                        Game.harnessHere, Game.harnessLevel(), Game.maraHere, Game.level(Speaker.MARA))
                }
            }
        },
    )
}

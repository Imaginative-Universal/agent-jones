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
import com.jamesashley.agentjones.scene.Lighting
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
private const val NOTE = "note"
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
private val DOC_DP = 600 to 640
private val MENU_BTN_DP = 180 to 70
private val MENU_DP = 720 to 600
private val NOTE_DP = 460 to 400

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
    /** A letter let go over a tray, or a piece over a slot, while a line played: judged once the belt or board runs again. */
    val pendingTray = remember { arrayOfNulls<com.jamesashley.agentjones.core.Tray>(1) }
    val pendingPiece = remember { arrayOf<Pair<Int, String>?>(null) }
    fun px(dp: Pair<Int, Int>) = IntSize((dp.first * density).toInt(), (dp.second * density).toInt())

    val walls = remember { Walls(context) }
    val tracker = remember { com.jamesashley.agentjones.platform.Head() }
    val hands = remember { com.jamesashley.agentjones.platform.Hands(context) }
    val held = remember { arrayOf(HandHold(), HandHold()) }
    fun handBusy() = held.any { it.kind in 1..3 }
    DisposableEffect(Unit) { onDispose { Game.dropper = null; Game.filer = null; Game.placer = null; walls.stop(); tracker.stop(); hands.stop(); Game.stop() } }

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
        pendingTray[0] = null
        if (tray == null || e == null) { d.refuse(); return }
        // A line is playing over the belt: the letter waits over its tray and is judged when the belt runs again
        // (it used to be refused here, which read as a right tray turning a letter away).
        if (!Game.sorting) { pendingTray[0] = tray; d.hold(tray); Log.i(Game.TAG, "sort: ${e.id} -> $tray held until the belt runs"); return }
        if (Game.sort(e, tray)) d.file(tray) else d.refuse()
    }

    /** Piece [i] of the board was let go over [slot]. */
    fun put(i: Int, slot: String?) {
        val bd = board[0] ?: return
        val piece = Game.board?.pieces?.getOrNull(i) ?: return
        pendingPiece[0] = null
        if (slot == null) return
        if (!Game.placing) { pendingPiece[0] = i to slot; bd.hold(i); Log.i(Game.TAG, "place: ${piece.id} -> $slot held until the board runs"); return }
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
                        if (Game.paused || handBusy()) return@detectSpatialDragGesture
                        if (desk[0]?.isEnvelope(v.targetEntity) == true) { pendingTray[0] = null; draggingLetter[0] = true; desk[0]?.dragStart(); Game.pickUp(); return@detectSpatialDragGesture }
                        board[0]?.pieceOf(v.targetEntity)?.let { p -> if (pendingPiece[0]?.first == p) pendingPiece[0] = null; draggingPiece[0] = p; board[0]?.dragStart(p); Game.pickUp(); return@detectSpatialDragGesture }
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
            // Tags wrap their card (size null): a fixed panel larger than its card left a clear margin round it that cut
            // a hole in whatever card stood behind (the "black outline" a playtester saw on overlapping cards).
            for (i in 0 until Game.TAGS) AttachmentPanel(tag(i), size = null) { JonesTheme { TagPanel(i) } }
            AttachmentPanel(DOC, size = px(DOC_DP)) { JonesTheme { DocPanel() } }
            AttachmentPanel(CARD, size = px(LAPSE_DP)) { JonesTheme { ChapterCard() } }
            AttachmentPanel(MENU_BTN, size = px(MENU_BTN_DP)) { JonesTheme { MenuButton() } }
            AttachmentPanel(MENU, size = px(MENU_DP)) { JonesTheme { MenuPanel(::quit) } }
            AttachmentPanel(NOTE, size = px(NOTE_DP)) { JonesTheme { NotePanel() } }
        },
        initial = { content, attachments ->
            val root = Entity().apply {
                components.set(TransformComponent(Vector3(0f, 0f, 0f), Quat.identity(), Vector3(1f, 1f, 1f)))
                content.addEntity(this)
            }
            scope.launch {
                Layout.mPerDp = lengths.dpToLength(1000.dp, LengthUnit.Meters) / 1000f
                Log.i(Game.TAG, "panels: %.3f mm per dp".format(Layout.mPerDp * 1000f))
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
                val panels = (listOf(TITLE, CHAT, CAPTION, END, HUD, LAPSE, ENVELOPE, TRAYS, ASK, TOOLS, DOC, CARD, MENU_BTN, MENU, NOTE) + (0 until Layout.OPTIONS).map(::option) + (0 until Game.TAGS).map(::tag))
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
                scope.launch { Lighting.attach(root); bd.loadModels() }
                val nw = com.jamesashley.agentjones.scene.Network(root).apply { build(); tags = tagPanels }
                network[0] = nw
                Game.onCaught = { node -> nw.discharge(node) }
                val neck = com.jamesashley.agentjones.scene.Neck(root, context).apply { build(Game.neckFiles) }
                Game.neck = neck
                // Testing the static on the emulator (no hands): a make-believe fingertip that visits each node in turn.
                val fakeHand = context.getExternalFilesDir(null)?.resolve("fakehand")?.exists() == true
                var fakeT = 0f
                // The side of the room the player is being shown, and where the Harness (or a light) waits there.
                var turnSide: com.jamesashley.agentjones.core.Side? = null; var turnAt: Vector3? = null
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
                var menuYaw = 0f; var menuWasOpen = false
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
                    show(CHAT, playing && !crowded && Game.director?.let { it.chat.isNotEmpty() || Game.typing != null || Game.pick != null } == true, Layout.chat(Game.look))
                    show(HUD, playing && Game.look == Look.CLOUD, Layout.hud())
                    show(CAPTION, playing && (Game.caption != null || hint() != null), Layout.caption(Game.look))
                    show(NOTE, playing && Game.note != null && Game.board == null, Layout.note())
                    show(LAPSE, screen == Screen.PLAYING && Game.lapse != null, Layout.lapse())
                    show(CARD, screen == Screen.PLAYING && Game.card != null, Layout.lapse())
                    show(ASK, playing && Game.asking != null, Layout.ask())
                    show(TOOLS, playing && !crowded && Game.director?.tools?.isNotEmpty() == true, Layout.tools())
                    val tracked = tracker.read(root)
                    val faced = if (tracked) tracker.yaw else 0f
                    com.jamesashley.agentjones.scene.Gaze.eye = if (tracked) tracker.eye else null
                    com.jamesashley.agentjones.scene.Gaze.dir = if (tracked) tracker.look else null
                    com.jamesashley.agentjones.scene.Gaze.yaw = faced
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
                    // The menu button stays in one place in the room, low on the left (the owner did not like it following the head).
                    val btnAt = Layout.menuButton()
                    panels[MENU_BTN]?.move(if (screen == Screen.PLAYING && !Game.paused && Game.card == null) btnAt else PARKED, facingHead(btnAt))
                    val menuAt = around(menuYaw, 0f, -0.05f, 0.95f)
                    panels[MENU]?.move(if (menuOpen) menuAt else PARKED, facingHead(menuAt))
                    val deskOn = playing && Game.look == Look.DESK
                    val calendarOpen = Game.director?.tools?.contains(com.jamesashley.agentjones.core.Tool.CALENDAR) == true
                    val bypassed = Game.director?.tools?.contains(com.jamesashley.agentjones.core.Tool.BYPASS_PERMISSIONS) == true
                    // A drop made while a line played is judged once the belt or board takes drops again.
                    pendingTray[0]?.let { t -> if (Game.sorting && !draggingLetter[0]) file(t) else if (!deskOn || Game.envelope == null) { pendingTray[0] = null; dk.refuse() } }
                    pendingPiece[0]?.let { (i, slot) -> if (Game.placing) put(i, slot) else if (Game.board == null) pendingPiece[0] = null }
                    // The tour of the room: the Harness (or a light) waits at a side until the player faces it.
                    val side = if (playing) Game.turning else null
                    if (side != turnSide) {
                        turnSide = side
                        turnAt = side?.let { sd ->
                            val from = Vector3(ex, ey, ez)
                            val yaw = Math.toRadians(sd.degrees.toDouble()).toFloat()
                            val d = com.jamesashley.agentjones.scene.RoomFit.reach(from, yaw, 1.1f, 0.3f)
                            Vector3(ex - sin(yaw) * d, ey + 0.05f, ez - cos(yaw) * d)
                        }
                    }
                    turnAt?.let { at ->
                        val want = kotlin.math.atan2(-(at.x - ex), -(at.z - ez))
                        var diff = faced - want
                        while (diff > Math.PI) diff -= (2 * Math.PI).toFloat()
                        while (diff < -Math.PI) diff += (2 * Math.PI).toFloat()
                        if (!Game.turnFaced && tracked && kotlin.math.abs(diff) < Math.toRadians(35.0)) {
                            Game.turnFaced = true
                            Log.i(Game.TAG, "turn: $turnSide faced; ${com.jamesashley.agentjones.scene.RoomFit.walls.size} walls known, ${walls.describe()}")
                        }
                    }
                    r.perch = turnAt
                    val headEnvelope = Game.envelope
                    if (dk.update(dt, deskOn, headEnvelope, Game.sorting, bypassed, calendarOpen) && headEnvelope != null) Game.missed(headEnvelope)
                    val d = Game.director
                    val boardUp = if (playing) Game.board else null
                    val runUp = if (playing) Game.run else null
                    bd.update(dt, boardUp, Game.look, d?.placed ?: emptySet(), Game.placing)
                    if (Game.hoverSlot != bd.hover) Game.hoverSlot = bd.hover
                    // The direct grab: a pinch closed right at a card, letter, orb or node takes it.
                    val pinches = hands.read(root, dt)
                    val tips = if (fakeHand && runUp != null) {
                        fakeT += dt
                        // Each node in turn: the fingertip comes in from 30 cm, touches, and backs off (3 s a node).
                        val n = runUp.nodes[((fakeT / 3f).toInt()) % runUp.nodes.size]
                        val p = nw.nodeAt(n.id)
                        val k = (fakeT % 3f) / 3f
                        val off = 0.3f * kotlin.math.abs(1f - 2f * k)
                        // From the node's left, across the view, so the plasma can be seen side on in a capture.
                        val side = Vector3(-kotlin.math.cos(faced), 0.3f, kotlin.math.sin(faced))
                        val sl = kotlin.math.sqrt(side.x * side.x + side.y * side.y + side.z * side.z)
                        listOf(p?.let { it + side * (off / sl) }, null)
                    } else hands.tips.toList()
                    nw.update(dt, runUp, d?.at, d?.hunters?.toList() ?: emptyList(), Game.running, tips)
                    if (runUp != null) neck.follow(com.jamesashley.agentjones.scene.Gaze.eye, com.jamesashley.agentjones.scene.Gaze.yaw)

                    for (k in 0..1) {
                        val pin = pinches[k]; val h = held[k]
                        if (pin == null || !pin.closed) {
                            // A hand lost at the moment of letting go (common low over the trays) still drops what it
                            // held where it was last seen: refusing it there read as a right drop turned away.
                            when (h.kind) {
                                HandHold.PIECE -> { val i = h.index; val slot = bd.dragEnd(i); put(i, slot) }
                                HandHold.LETTER -> { val tray = dk.dragEnd(); file(tray) }
                                HandHold.ORB -> { val i = h.index; if (room[0]?.dragEnd(i) == true) drop(i) }
                            }
                            h.kind = HandHold.NONE; h.last = null
                            continue
                        }
                        val pt = pin.point
                        if (h.kind == HandHold.NONE) {
                            h.kind = HandHold.SPENT
                            val gestureBusy = draggingPiece[0] >= 0 || draggingLetter[0] || dragging[0] >= 0
                            if (!Game.paused && playing && !gestureBusy) {
                                val piece = bd.pieceNear(pt, 0.08f)
                                val orb = room[0]?.orbNear(pt, 0.07f)
                                val node = if (Game.running) nw.nodeNear(pt, 0.06f) else null
                                when {
                                    piece != null -> { if (pendingPiece[0]?.first == piece) pendingPiece[0] = null; h.kind = HandHold.PIECE; h.index = piece; bd.dragStart(piece); Game.pickUp() }
                                    dk.envelopeNear(pt, 0.1f) -> { pendingTray[0] = null; h.kind = HandHold.LETTER; dk.dragStart(); Game.pickUp() }
                                    orb != null -> { h.kind = HandHold.ORB; h.index = orb; room[0]?.dragStart(orb); Game.pickUp() }
                                    node != null -> Game.hop(node)
                                }
                                if (h.kind != HandHold.SPENT) Log.i(Game.TAG, "hands: grab ${h.kind} ${h.index}")
                            }
                        } else if (h.kind != HandHold.SPENT) {
                            // Only a firm pinch carries: as the fingers open, the pinch point drifts, and that drift
                            // must not tip a letter into the next tray.
                            if (!pin.firm) { h.last = pt; continue }
                            val last = h.last ?: pt
                            val delta = Vector3(pt.x - last.x, pt.y - last.y, pt.z - last.z)
                            when (h.kind) {
                                HandHold.PIECE -> bd.dragBy(h.index, delta)
                                HandHold.LETTER -> dk.dragBy(delta)
                                HandHold.ORB -> room[0]?.dragBy(h.index, delta)
                            }
                        }
                        h.last = pt
                    }
                    if (boardUp == null && runUp == null) {
                        if (!tagsClear) { tagsClear = true; for (k in 0 until Game.TAGS) { Game.setTag(k, null); tagPanels[k]?.move(PARKED) } }
                    } else tagsClear = false
                    wallClock += dt; wallLog += dt
                    if (wallClock >= 1f) {
                        wallClock = 0f
                        val spans = runCatching { walls.spans(root) }.getOrElse { emptyList() }
                        com.jamesashley.agentjones.scene.RoomFit.walls = spans
                        runCatching { walls.floor(root) }.getOrNull()?.let { Layout.floor = it }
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
                        // The desk goes on the real table, found once (moving it later would pull it from under a hand).
                        if (Layout.table == null) runCatching { walls.table(root) }.getOrNull()?.let {
                            Layout.table = it.y
                            Log.i(Game.TAG, "table: top %.2f m at (%.2f, %.2f); desk at %.2f".format(it.y, it.x, it.z, Layout.desk().y))
                        }
                        if (wallLog >= 10f) {
                            wallLog = 0f
                            Log.i(Game.TAG, "walls: ${walls.describe()}")
                            if (Layout.table == null) runCatching { walls.tables(root) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { t ->
                                Log.i(Game.TAG, "table: none in reach; tops at " + t.joinToString { "(%.2f, %.2f, %.2f)".format(it.x, it.y, it.z) })
                            }
                        }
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

/** What one hand holds through the direct grab. [SPENT]: the pinch closed on nothing (or on a node, a hop); it takes nothing until it opens. */
private class HandHold(var kind: Int = NONE, var index: Int = -1, var last: Vector3? = null) {
    companion object { const val NONE = 0; const val PIECE = 1; const val LETTER = 2; const val ORB = 3; const val SPENT = 4 }
}

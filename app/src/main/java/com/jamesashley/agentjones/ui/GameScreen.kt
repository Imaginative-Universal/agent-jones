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
import com.jamesashley.agentjones.scene.minus
import com.jamesashley.agentjones.scene.len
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
import com.pico.spatial.ui.foundation.gesture.detectSpatialPointerEvent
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
private const val INTRO = "intro"
private const val CHAT = "chat"
private const val CAPTION = "caption"
private const val END = "end"
private const val CREDITS = "credits"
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
private const val ENHANCE = "enhance"
private const val HACK_CONSOLE = "hackConsole"
private fun hackTerm(i: Int) = "hackTerm$i"
private const val EXHIBIT_A = "exhibitA"
private const val EXHIBIT_B = "exhibitB"
private const val GLASSLAB = "glasslab"
private fun option(i: Int) = "option$i"
private fun tag(i: Int) = "tag$i"

/** Panel sizes in dp. At scale 1 a dp is a millimetre. */
private val TITLE_DP = 720 to 700
private val CREDITS_DP = 760 to 700
private val CHAT_DP = 600 to 620
private val CAPTION_DP = 1000 to 170
private val OPTION_DP = 340 to 170
private val HUD_DP = 340 to 120
private val LAPSE_DP = 900 to 430
private val ENVELOPE_DP = 220 to 140
private val TRAYS_DP = 960 to 80
private val ASK_DP = 520 to 280
private val TOOLS_DP = 260 to 300
private val DOC_DP = 600 to 640
private val MENU_BTN_DP = 360 to 70
private val MENU_DP = 720 to 680
private val NOTE_DP = 460 to 470
private val ENHANCE_DP = 400 to 500
private val HACK_CONSOLE_DP = 900 to 400
private val HACK_TERM_DP = 480 to 300
private val EXHIBIT_A_DP = 640 to 420
private val EXHIBIT_B_DP = 420 to 110
/** The essay's length before the cut (chapter 4): the cards' word counts take it to 649. */
private const val ESSAY_WORDS = 1100
/** How long a note takes to come down off its shelf, s. */
private const val SHELF_S = 1.8f
/** How long the notes take to come ahead to be read, and to go back. */
private const val NOTE_GLIDE_S = 0.6f
/** The displays that get [com.jamesashley.agentjones.scene.Lightwork]'s depth and floor light. */
// Not NOTE: its panel stands up empty between notes, and the frame drew round nothing (emulator, 17 Dec).
private val LIGHTWORK = setOf(CHAT, HACK_CONSOLE, EXHIBIT_A, DOC, LAPSE, CARD)
/** Panel sizes by id, for [com.jamesashley.agentjones.scene.Blockers]. */
private val DP = mapOf(TITLE to TITLE_DP, END to TITLE_DP, CREDITS to CREDITS_DP, CHAT to CHAT_DP, CAPTION to CAPTION_DP, HUD to HUD_DP,
    LAPSE to LAPSE_DP, CARD to LAPSE_DP, ASK to ASK_DP, TOOLS to TOOLS_DP, DOC to DOC_DP, MENU to MENU_DP, NOTE to NOTE_DP, ENHANCE to ENHANCE_DP, HACK_CONSOLE to HACK_CONSOLE_DP,
    EXHIBIT_A to EXHIBIT_A_DP, EXHIBIT_B to EXHIBIT_B_DP)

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
    val outsideScene = remember { arrayOfNulls<com.jamesashley.agentjones.scene.Outside>(1) }
    val holodeckScene = remember { arrayOfNulls<com.jamesashley.agentjones.scene.Holodeck>(1) }
    val hackPuzzle = remember { arrayOfNulls<com.jamesashley.agentjones.scene.HackPuzzle>(1) }
    /** The board piece being dragged, or -1. */
    val draggingPiece = remember { intArrayOf(-1) }
    /** Dragging the envelope (not an answer orb). */
    val draggingLetter = remember { booleanArrayOf(false) }
    val stageYaw = remember { floatArrayOf(0f) }
    val dragging = remember { intArrayOf(-1) }
    /** A letter let go over a tray, or a piece over a slot, while a line played: judged once the belt or board runs again. */
    val pendingTray = remember { arrayOfNulls<com.jamesashley.agentjones.core.Tray>(1) }
    val pendingPiece = remember { arrayOf<Pair<Int, String>?>(null) }
    // Passages of the essay tapped to keep while a line played, in order; and the last such tap (piece, time).
    val pendingKeeps = remember { ArrayDeque<Int>() }
    val lastKeep = remember { longArrayOf(-1L, 0L) }
    /** The last tap: the entity's id, whether the press watcher reported it, and when; and whether something was taken up in the press under way. */
    val lastTap = remember { arrayOf<Any?>(null, false, 0L) }
    val pressTaken = remember { booleanArrayOf(false) }
    val lastDrop = remember { longArrayOf(-1L, 0L) }
    /** A letter picked up while lines played before its sort, so its lines for the hand were not read: its id. */
    val unreadInHand = remember { arrayOfNulls<String>(1) }
    fun px(dp: Pair<Int, Int>) = IntSize((dp.first * density).toInt(), (dp.second * density).toInt())

    val walls = remember { Walls(context) }
    val roomScan = remember { com.jamesashley.agentjones.platform.RoomScan(context) }
    val tracker = remember { com.jamesashley.agentjones.platform.Head() }
    val hands = remember { com.jamesashley.agentjones.platform.Hands(context) }
    val held = remember { arrayOf(HandHold(), HandHold()) }
    fun handBusy() = held.any { it.kind in 1..3 }
    DisposableEffect(Unit) { onDispose { Game.scope = null; Game.onReset = null; Game.dropper = null; Game.filer = null; Game.placer = null; walls.stop(); roomScan.stop(); tracker.stop(); hands.stop(); Game.stop() } }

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
        if (slot == "keep" && Game.board?.id == "c4_cut" && !Game.oldCut) {
            // One pinch can come in as both a tap and a short drag: the second is dropped.
            val now = android.os.SystemClock.uptimeMillis()
            if (lastKeep[0] == i.toLong() && now - lastKeep[1] < 500) return
            lastKeep[0] = i.toLong(); lastKeep[1] = now
            if (!bd.loose(i)) return
            if (!Game.placing) {
                if (i !in pendingKeeps) pendingKeeps.addLast(i)
                bd.keepWaits(i); Game.tickSoft(); Log.i(Game.TAG, "place: ${piece.id} -> keep waits for the line"); return
            }
        }
        pendingPiece[0] = null
        if (slot == null) return
        if (!Game.placing) { pendingPiece[0] = i to slot; bd.hold(i); Log.i(Game.TAG, "place: ${piece.id} -> $slot held until the board runs"); return }
        if (Game.place(piece, slot)) bd.placed(i, slot) else bd.refused(i)
    }

    /**
     * The letter riding out was taken up. Taken up while lines still play before its sort (the Crust Club letter is on
     * the belt while its permission card and the Harness's line play), its quotation is read once the sort begins.
     */
    fun letterTaken() {
        unreadInHand[0] = if (Game.letterPickedUp() || Game.sorting) null else Game.envelope?.id
    }

    /** The marker goes to ball [id]: tapped, or a fingertip went into it. Only while the run takes moves, and not to the
     * ball it is already on. */
    fun hopTo(id: String) {
        if (!Game.running || Game.paused || id == Game.director?.at) return
        Game.hop(id)
    }

    fun drop(i: Int) {
        val r = room[0] ?: return
        val o = Game.pick?.options?.getOrNull(i) ?: return
        // One pinch can come in twice (a tap, and a short drag let go): an answer is judged once.
        val now = android.os.SystemClock.uptimeMillis()
        if (lastDrop[0] == i.toLong() && now - lastDrop[1] < 500) return
        lastDrop[0] = i.toLong(); lastDrop[1] = now
        if (Game.choose(o)) r.taken(i) else r.refused(i)
    }

    /**
     * Entity [e] was tapped. The tap detector reports it, and so does the press watcher ([pressed], below), which also
     * catches the presses the detector loses: the same pinch from both counts once.
     */
    fun tapped(e: Entity?, pressed: Boolean) {
        if (e == null) return
        val now = android.os.SystemClock.uptimeMillis()
        if (lastTap[0] == e.id && lastTap[1] != pressed && now - (lastTap[2] as Long) < 150) return
        lastTap[0] = e.id; lastTap[1] = pressed; lastTap[2] = now
        if (Game.paused) return
        // The search in "Outside": the ping, then the viewer.
        if (outsideScene[0]?.tap(e) == true) return
        if (holodeckScene[0]?.owns(e) == true) { Game.holoSleepTap = true; return }
        // Chapter 6's orrery: a tap on a world pulls it close; on the close one sends it home.
        if (com.jamesashley.agentjones.scene.Orrery.tap(e)) return
        // Chapter 4's tesseract: a tap on the corridor rings a thread.
        if (com.jamesashley.agentjones.scene.Tesseract.tap(e)) return
        holodeckScene[0]?.let { h -> h.programOf(e)?.let { p -> h.select(p); Log.i(Game.TAG, "holodeck: picked $p"); return } }
        if (hackPuzzle[0]?.tap(e) == true) return
        // The rumour wall: a tap opens a post, strikes a claim, or files the post in focus.
        if (board[0]?.tap(e) == true) return
        // The cut board: a tap on a passage puts it back into the essay (kept).
        if (Game.board?.id == "c4_cut" && !Game.oldCut) board[0]?.pieceOf(e)?.let { p -> Log.i(Game.TAG, "tap: keep passage $p"); put(p, "keep"); return }
        network[0]?.nodeOf(e)?.let { n ->
            hopTo(n)
            return
        }
        val i = room[0]?.orbOf(e) ?: return
        Log.i(Game.TAG, "tap on answer $i")
        drop(i)
    }

    SpatialView(
        modifier = Modifier.fillMaxSize()
            .pointerInput(Unit) {
                detectSpatialTapGesture(context, targetedToEntity = TargetEntity.any()) { tap -> tapped(tap.targetEntity, pressed = false) }
            }
            .pointerInput(Unit) {
                // A press that moves a little (2 to 3 cm) is neither a tap nor a drag to the two detectors here, and was
                // lost. Any short press that hardly moved is a tap on what it began on, unless a drag or a hand took
                // something up in it: then letting go decides (Board.dragEnd, Room.dragEnd).
                var down: Entity? = null; var downId = 0L; var downMs = 0L; var from = Vector3(0f, 0f, 0f); var far = 0f
                detectSpatialPointerEvent(context, targetedToEntity = TargetEntity.any()) { events ->
                    for (e in events) {
                        val at = toRoot(e.x, e.y, e.z)
                        if (handBusy()) pressTaken[0] = true
                        if (e.isDownEvent()) {
                            down = e.targetedEntity; pressTaken[0] = handBusy()
                            downId = e.pointerId.value; downMs = e.uptimeMillis; from = at; far = 0f
                        } else if (down != null && e.pointerId.value == downId) {
                            far = maxOf(far, (at - from).len())
                            if (e.isUpEvent()) {
                                val on = down; down = null
                                if (!pressTaken[0] && far < com.jamesashley.agentjones.scene.Board.TAP_M && e.uptimeMillis - downMs < com.jamesashley.agentjones.scene.Board.TAP_S * 1000) tapped(on, pressed = true)
                            }
                        }
                    }
                    false
                }
            }
            .pointerInput(Unit) {
                detectSpatialDragGesture(
                    context, targetedToEntity = TargetEntity.any(),
                    onDragStart = { _, v ->
                        if (Game.paused || handBusy()) return@detectSpatialDragGesture
                        if (hackPuzzle[0]?.dragStart(v.targetEntity) == true) return@detectSpatialDragGesture
                        if (desk[0]?.isEnvelope(v.targetEntity) == true) { pendingTray[0] = null; draggingLetter[0] = true; pressTaken[0] = true; desk[0]?.dragStart(); Game.pickUp(); letterTaken(); return@detectSpatialDragGesture }
                        board[0]?.pieceOf(v.targetEntity)?.let { p -> if (pendingPiece[0]?.first == p) pendingPiece[0] = null; pendingKeeps.remove(p); draggingPiece[0] = p; pressTaken[0] = true; board[0]?.dragStart(p); Game.pickUp(); return@detectSpatialDragGesture }
                        network[0]?.nodeOf(v.targetEntity)?.let { n -> pressTaken[0] = true; hopTo(n); return@detectSpatialDragGesture }
                        val i = room[0]?.orbOf(v.targetEntity) ?: -1
                        dragging[0] = i
                        if (i >= 0) { pressTaken[0] = true; room[0]?.dragStart(i); Game.pickUp() }
                    },
                    onDragEnd = { _ ->
                        if (hackPuzzle[0]?.busy == true) { hackPuzzle[0]?.dragEnd(); return@detectSpatialDragGesture }
                        if (draggingLetter[0]) { draggingLetter[0] = false; file(desk[0]?.dragEnd()); return@detectSpatialDragGesture }
                        if (draggingPiece[0] >= 0) { val p = draggingPiece[0]; draggingPiece[0] = -1; put(p, board[0]?.dragEnd(p)); return@detectSpatialDragGesture }
                        val i = dragging[0]; dragging[0] = -1
                        if (i >= 0 && room[0]?.dragEnd(i) == true) drop(i)
                        // A short drag is a pinch: it picks too (Room.dragEnd).
                    },
                    onDragCancel = { _ ->
                        if (hackPuzzle[0]?.busy == true) { hackPuzzle[0]?.dragEnd(); return@detectSpatialDragGesture }
                        if (draggingLetter[0]) { draggingLetter[0] = false; desk[0]?.dragEnd(); desk[0]?.refuse(); return@detectSpatialDragGesture }
                        if (draggingPiece[0] >= 0) { board[0]?.dragEnd(draggingPiece[0]); draggingPiece[0] = -1; return@detectSpatialDragGesture }
                        val i = dragging[0]; dragging[0] = -1
                        if (i >= 0) room[0]?.dragEnd(i)
                    },
                ) { v ->
                    if (hackPuzzle[0]?.busy == true) { hackPuzzle[0]?.dragBy(toRoot(v.dragAmount.x, v.dragAmount.y, v.dragAmount.z)); return@detectSpatialDragGesture }
                    if (draggingLetter[0]) { desk[0]?.dragBy(toRoot(v.dragAmount.x, v.dragAmount.y, v.dragAmount.z)); return@detectSpatialDragGesture }
                    if (draggingPiece[0] >= 0) { board[0]?.dragBy(draggingPiece[0], toRoot(v.dragAmount.x, v.dragAmount.y, v.dragAmount.z)); return@detectSpatialDragGesture }
                    val i = dragging[0]
                    if (i >= 0) room[0]?.dragBy(i, toRoot(v.dragAmount.x, v.dragAmount.y, v.dragAmount.z))
                }
            },
        attachments = {
            AttachmentPanel(INTRO, size = px(TITLE_DP)) { JonesTheme { if (Game.introStep >= 0) IntroPanel() } }
            AttachmentPanel(TITLE, size = px(TITLE_DP)) { JonesTheme { if (Game.screen == Screen.TITLE) TitlePanel({ Game.begin(scope) }, ::quit) } }
            AttachmentPanel(CHAT, size = px(CHAT_DP)) { JonesTheme { ChatPanel() } }
            AttachmentPanel(CAPTION, size = px(CAPTION_DP)) { JonesTheme { CaptionPanel() } }
            AttachmentPanel(END, size = px(TITLE_DP)) { JonesTheme { if (Game.screen == Screen.END) EndPanel(::quit) } }
            AttachmentPanel(CREDITS, size = px(CREDITS_DP)) { JonesTheme { if (Game.screen == Screen.CREDITS) CreditsPanel() } }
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
            AttachmentPanel(ENHANCE, size = px(ENHANCE_DP)) { JonesTheme { EnhancePanel() } }
            AttachmentPanel(HACK_CONSOLE, size = px(HACK_CONSOLE_DP)) { JonesTheme { HackConsole() } }
            for (i in 0 until HackText.SLOTS) AttachmentPanel(hackTerm(i), size = px(HACK_TERM_DP)) { JonesTheme { HackTerm(i) } }
            AttachmentPanel(EXHIBIT_A, size = px(EXHIBIT_A_DP)) { JonesTheme { ExhibitPanel() } }
            AttachmentPanel(EXHIBIT_B, size = px(EXHIBIT_B_DP)) { JonesTheme { ExhibitSmall() } }
            if (Game.glassLab) AttachmentPanel(GLASSLAB, size = px(GLASSLAB_DP)) { GlassLabPanel() }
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
                /**
                 * Puts the root under the head ([eye], [yaw] in tracking space): its origin below the eye, turned to the
                 * heading, and low enough that the eye sits at [Layout.eye] in the root's frame. With a floor-level
                 * tracking origin that is y 0 at launch; with any other origin (the headset woken from sleep, a
                 * recenter, no floor set) the room still comes up at the player's eye instead of a guessed height.
                 */
                var rootAt = Vector3(0f, 0f, 0f)
                fun anchor(eye: Vector3, yaw: Float, why: String) {
                    rootAt = Vector3(eye.x, eye.y - Layout.eye, eye.z)
                    root.components[TransformComponent::class.java]?.apply {
                        setPosition(rootAt)
                        quaternion = yawQuat(yaw)
                    }
                    stageYaw[0] = yaw
                    Layout.frame++; Layout.floorFound = null
                    // The real table is found again in the new frame.
                    Layout.table = null
                    Log.i(Game.TAG, "anchor ($why): eye (%.2f, %.2f, %.2f) yaw %.0f deg; root y %.2f, eye height %.2f"
                        .format(eye.x, eye.y, eye.z, Math.toDegrees(yaw.toDouble()), eye.y - Layout.eye, Layout.eye))
                }
                val head = readLaunchHead(root)
                if (head != null) {
                    head.eye.y.takeIf { it in 0.8f..2.2f }?.let { Layout.eye = it }
                    anchor(head.eye, head.yaw, "launch")
                }
                // The boot log stands where the title will, while the scene is built: a line as each part finishes,
                // with a frame's pause after each so the panel can draw.
                val t0 = System.nanoTime()
                val intro = attachments.entity(INTRO)?.also { root.addChild(it.place(Layout.title())); it.move(Layout.title(), Layout.facing(Layout.title())) }
                Game.introStep = 0
                suspend fun booted(step: Int) { Game.introStep = step; delay(30) }
                booted(0)
                // The light graphs' first loads (Orb took 1.2 s on the headset, 16 Dec), each with a frame between, so
                // the main thread is never held long enough for an ANR; later instances load in about 0 ms.
                for (g in listOf("Tube", "Halo", "Orb", "Slab")) { com.jamesashley.agentjones.scene.Shaders.params(g); delay(30) }
                val r = Room(root)
                r.build()
                booted(1)
                val panels = (listOf(TITLE, CHAT, CAPTION, END, CREDITS, HUD, LAPSE, ENVELOPE, TRAYS, ASK, TOOLS, DOC, CARD, MENU_BTN, MENU, NOTE, ENHANCE, HACK_CONSOLE, EXHIBIT_A, EXHIBIT_B) + (0 until HackText.SLOTS).map(::hackTerm) + (0 until Layout.OPTIONS).map(::option) + (0 until Game.TAGS).map(::tag))
                    .associateWith { attachments.entity(it) }
                panels.values.filterNotNull().forEach { root.addChild(it.place(PARKED)) }
                r.labels = (0 until Layout.OPTIONS).map { panels[option(it)] }
                room[0] = r
                val dk = com.jamesashley.agentjones.scene.Desk(root).apply { build(); label = panels[ENVELOPE]; trayLabels = panels[TRAYS] }
                desk[0] = dk
                booted(2)
                Game.filer = { t -> dk.carryTo(t); file(t) }
                Game.scope = scope
                Game.onReset = {
                    dk.reset(); pendingTray[0] = null; pendingPiece[0] = null; pendingKeeps.clear(); unreadInHand[0] = null
                    draggingLetter[0] = false; draggingPiece[0] = -1; dragging[0] = -1
                    held.forEach { it.kind = HandHold.NONE; it.last = null }
                }
                Game.dropper = { i -> drop(i) }
                val tagPanels = (0 until Game.TAGS).map { panels[tag(it)] }
                val bd = com.jamesashley.agentjones.scene.Board(root).apply { build(); tags = tagPanels; doc = panels[DOC] }
                board[0] = bd
                booted(3)
                scope.launch { Lighting.attach(root); bd.loadModels(); if (!dk.loadGlass()) dk.loadModel() }
                // Testing the graphics pass: a "lab" file puts a row of test objects below the title (scene/Lab.kt).
                if (context.getExternalFilesDir(null)?.resolve("lab")?.exists() == true) scope.launch { com.jamesashley.agentjones.scene.Lab(root).build(scope) }
                // The design refresh's spikes: a "glasslab" file (scene/GlassLab.kt, ui/GlassLab.kt).
                if (Game.glassLab) {
                    attachments.entity(GLASSLAB)?.let { p -> val at = com.jamesashley.agentjones.scene.GlassLab.panelAt(); root.addChild(p.place(at)); p.move(at, Layout.facing(at)) }
                    com.jamesashley.agentjones.scene.GlassLab(root).build(scope)
                }
                val nw = com.jamesashley.agentjones.scene.Network(root).apply { build(); tags = tagPanels }
                // Reaching a run's goal: the ball grows round the player, who enters the node.
                val nodeEntry = com.jamesashley.agentjones.scene.NodeEntry(root).apply { build(); onSound = { cue, v, pan, rate -> Game.outsideSound(cue, v, pan, rate) } }
                network[0] = nw
                booted(4)
                Game.onCaught = { node -> nw.discharge(node) }
                // A fingertip going into a ball hops the marker there, at the moment of the touch's crackle.
                nw.onEnter = { id -> hopTo(id) }
                val neck = com.jamesashley.agentjones.scene.Neck(root, context).apply { build(Game.neckFiles, Game.staticFiles); buildGrains(Game.grainFiles) }
                Game.neck = neck
                // Testing the static on the emulator (no hands): a make-believe fingertip that visits each node in turn.
                val fakeHand = context.getExternalFilesDir(null)?.resolve("fakehand")?.exists() == true
                val fakeWave = context.getExternalFilesDir(null)?.resolve("fakewave")?.exists() == true
                var waveT = 0f
                var fakeT = 0f
                // The side of the room the player is being shown, and where the Harness (or a light) waits there.
                var turnSide: com.jamesashley.agentjones.core.Side? = null; var turnAt: Vector3? = null
                bd.onPut = { i, slot -> put(i, slot) }
                Game.placer = { piece, slot ->
                    val i = bd.indexOf(piece.id)
                    if (i >= 0) { bd.carry(i, slot); put(i, slot) }
                }
                var tagsClear = true
                // How far the note coming down off a shelf has got (0..1).
                var shelfT = 1f
                var noteT = 0f
                Game.checkAutoplay(context, scope)
                if (Game.autoBegin) { Game.autoBegin = false; Game.begin(scope) }
                walls.start()
                roomScan.start()
                tracker.start()
                val exhibit = com.jamesashley.agentjones.scene.Exhibit(root).apply { build() }
                scope.launch { exhibit.loadModels() }
                val ambience = com.jamesashley.agentjones.scene.Ambience(root).apply { build() }
                // Chapter 4's wizard's study: the lectern under the essay, candles, the armillary sphere, scrolls, drifting pages.
                val study = com.jamesashley.agentjones.scene.Study(root)
                scope.launch { study.loadModels() }
                // Chapter 4's tesseract: the card's bookcase opens into a corridor of its copies (FUI Lab's Tesseract).
                val tesseract = com.jamesashley.agentjones.scene.Tesseract(root).apply { onSound = { cue, v, pan, rate -> Game.outsideSound(cue, v, pan, rate) } }
                // Chapter 7's replay of a year ago: Kevin at his desk in points (the flipbook is read once chapter 7 is up).
                val ghost = com.jamesashley.agentjones.scene.Ghost(root, context.applicationContext)
                // Chapter 5's end: Jones's own room on his server (FUI Lab's Holodeck), and the bed he chooses.
                val holodeck = com.jamesashley.agentjones.scene.Holodeck(root).apply {
                    // Its cues on the game's own sounds (no loops yet: crickets, birds, sea and hum are left silent).
                    onSound = { name, volume, rate ->
                        val cue = when (name) { "swell" -> "lift"; "chirp" -> "hk_open"; "shimmer" -> "pass"; "dissolve" -> "hk_close"; "settle" -> "land"; else -> null }
                        cue?.let { Game.outsideSound(it, volume, 0f, rate) }
                    }
                    onAsleep = { Game.holoAsleep = true }
                }
                holodeckScene[0] = holodeck
                var ghostAsked = false
                // The real things in the room, lit as Jones names them (Beat.Survey).
                val roomMarks = com.jamesashley.agentjones.scene.RoomMarks(root)
                // Chapter 6: the FUI Lab's Mapping Probes in map view, as the walls turn purple (owner, 17 Dec).
                val probes = com.jamesashley.agentjones.scene.Probes(root, roomScan)
                probes.onSound = { name, volume, rate ->
                    val cue = when (name) { "launch" -> "hk_open"; "pulse" -> "pass"; "bloom" -> "lift"; "land" -> "land"; else -> null }
                    cue?.let { Game.outsideSound(it, volume, 0f, rate) }
                }
                var flickClock = 0f; var flickIdx = -1; var flickWrong = false; var flickVel = Vector3(0f, 0f, 0f)
                // Depth and spill for the flat displays: brackets in front, an outline behind, a pool of light on the floor.
                val lightwork = com.jamesashley.agentjones.scene.Lightwork(root)
                val hackScene = com.jamesashley.agentjones.scene.Hack(root).apply { onSound = { cue, v, pan, rate -> Game.outsideSound(cue, v, pan, rate) } }
                val termScale = FloatArray(HackText.SLOTS)
                hackPuzzle[0] = com.jamesashley.agentjones.scene.HackPuzzle(root, context.assets)
                // The cut board's word count as shown, and the board it was last set for.
                var cutFor: Any? = null
                var schemaAside = false
                val outside = com.jamesashley.agentjones.scene.Outside(root, roomScan, context.applicationContext).apply {
                    onCue = { if (it == "land") Game.outsideLanded = true; if (it == "lift") Game.outsideLanded = false; Game.outsideSound(it) }
                    onSound = { name, volume, pan, rate -> Game.outsideSound(name, volume, pan, rate) }
                    onFound = { Game.found = true }
                }
                outsideScene[0] = outside
                booted(5)
                delay(600)                                    // the last line is read before the title takes its place
                intro?.move(PARKED, null); Game.introStep = -1
                Log.i(Game.TAG, "intro: boot log up for ${(System.nanoTime() - t0) / 1_000_000} ms")
                // The menu button keeps to the lower left of where the player faces, following lazily; the open menu
                // stays where it opened.
                var menuYaw = 0f; var menuWasOpen = false
                // The scan is read once a second; a new set of walls is drawn once it has held still for 2 s.
                var wallKey = ""; var wallSeen = ""; var wallSince = 0f; var wallClock = 0f; var wallLog = 0f; var drawn = 0
                // The walls last drawn: a rescan that only nudges them (the scan refines for minutes) is not redrawn,
                // since each redraw holds the main thread for about a quarter of a second.
                var drawnSpans: List<com.jamesashley.agentjones.platform.WallSpan> = emptyList()
                // Frame timing, logged every 10 s: the longest gap between frames and how many ran over 50 ms.
                var worstGap = 0L; var slowFrames = 0
                var last = System.nanoTime()
                // The head in tracking space last frame, to notice the headset resetting its space.
                var headWas: Vector3? = null; var yawWas = 0f; var headAt = last
                while (true) {
                    delay(16)
                    val now = System.nanoTime()
                    val dt = ((now - last) / 1e9f).coerceAtMost(0.1f)
                    val gapMs = (now - last) / 1_000_000
                    if (gapMs > worstGap) worstGap = gapMs
                    if (gapMs > 50) slowFrames++
                    last = now
                    val screen = Game.screen
                    val playing = screen == Screen.PLAYING && !Game.blackout
                    com.jamesashley.agentjones.scene.Blockers.clear()
                    // The database globe and its halo: the Harness must not speak from inside it.
                    if (playing && Game.look == Look.CLOUD) com.jamesashley.agentjones.scene.Blockers.ball(Layout.cloud(), 0.3f)
                    fun show(id: String, on: Boolean, at: Vector3) {
                        panels[id]?.move(if (on) at else PARKED, Layout.facing(at))
                        if (id in LIGHTWORK) DP[id]?.let { (w, h) -> lightwork.want(id, on && playing, at, w * Layout.mPerDp, h * Layout.mPerDp) }
                        if (on) DP[id]?.let { (w, h) -> com.jamesashley.agentjones.scene.Blockers.panel(at, w * Layout.mPerDp, h * Layout.mPerDp) }
                    }
                    show(TITLE, screen == Screen.TITLE && !Game.glassLab, Layout.title())
                    show(END, screen == Screen.END, Layout.title())
                    show(CREDITS, screen == Screen.CREDITS, Layout.credits())
                    // Bins and network runs fill the space in front: the chat and the toolbelt step aside for them.
                    // "Outside": the chat comes up only for Kevin's messages and the replies, so the picture and the cloud are clear.
                    val outsideLook = Game.look == Look.WINDOW || Game.look == Look.LIFTED || Game.look == Look.OUTSIDE
                    val crowded = Game.run != null || Game.hack != null || (Game.board != null && Game.look != Look.LIBRARY && Game.look != Look.NOIR && Game.look != Look.FACTORY) ||
                        (outsideLook && Game.typing == null && Game.sending == null && Game.pick == null)
                    show(CHAT, playing && !crowded && Game.director?.let { it.chat.isNotEmpty() || Game.typing != null || Game.sending != null || Game.pick != null } == true, Layout.chat(Game.look))
                    show(HUD, playing && Game.look == Look.CLOUD, Layout.hud())
                    show(CAPTION, playing && (Game.caption != null || hintText() != null),
                        if (Game.hack != null && Game.hackPlay?.puzzle.let { it is com.jamesashley.agentjones.core.Puzzle.Route || it is com.jamesashley.agentjones.core.Puzzle.Ghosts || it is com.jamesashley.agentjones.core.Puzzle.Brute || it is com.jamesashley.agentjones.core.Puzzle.Decoys })
                            Layout.hackCaption() else Layout.caption(Game.look))
                    board[0]?.panesUp()?.forEach { (c, w, h) -> com.jamesashley.agentjones.scene.Blockers.panel(c, w, h) }
                    // A note taken down off a shelf: it slides down from the card on the shelf, growing into the window,
                    // and stays in front of the shelf to be read.
                    val note = Game.note
                    if (note?.fromShelf == true && Game.shelfNote) { Game.shelfNote = false; shelfT = 0f; Log.i(Game.TAG, "note: down off the shelf") }
                    if (note?.fromShelf == true && playing && Game.board == null) {
                        shelfT = (shelfT + dt / SHELF_S).coerceAtMost(1f)
                        val k = shelfT * shelfT * (3 - 2 * shelfT)
                        val from = bd.shelfCardAt; val to = bd.shelfLanding
                        // Down first, then in: it drops off the shelf and floats to the player.
                        val at = Vector3(from.x + (to.x - from.x) * k, from.y + (to.y - from.y) * kotlin.math.sqrt(k), from.z + (to.z - from.z) * k)
                        panels[NOTE]?.move(at, Layout.facing(at), 0.25f + 0.75f * k)
                        com.jamesashley.agentjones.scene.Blockers.panel(at, NOTE_DP.first * Layout.mPerDp, NOTE_DP.second * Layout.mPerDp)
                    } else {
                        // While the first line of his notes is chosen, the empty notes stay where they always stand, and
                        // the drop slot moves to their drop box (Layout.drop), so the answer goes into the notes.
                        val notesDrop = playing && Game.pickToNotes
                        // While a note is being read (the beat playing), the notes come ahead to be seen, then glide
                        // back to their place on the right, where they stay until the session ends.
                        val reading = playing && !notesDrop && Game.director?.current is com.jamesashley.agentjones.core.Beat.Note
                        noteT = (noteT + dt / NOTE_GLIDE_S * (if (reading) 1f else -1f)).coerceIn(0f, 1f)
                        val g = noteT * noteT * (3 - 2 * noteT)
                        val home = Layout.note(); val ahead = Layout.noteRead()
                        show(NOTE, notesDrop || (playing && note != null && Game.board == null && Game.hack == null),
                            Vector3(home.x + (ahead.x - home.x) * g, home.y + (ahead.y - home.y) * g, home.z + (ahead.z - home.z) * g))
                        panels[NOTE]?.components?.get(TransformComponent::class.java)?.setScaleVector(Vector3(1f, 1f, 1f))
                    }
                    bd.shelfCard = Game.shelfNote
                    // The hack (chapter 6): console ahead, the job's puzzle under it (rings, doors or the globe), and the
                    // terminal windows round the player, each opening and closing by scale.
                    val hackUp = playing && Game.hack != null
                    hackScene.update(dt, hackUp)
                    hackPuzzle[0]?.update(dt, hackUp)
                    show(HACK_CONSOLE, hackUp, com.jamesashley.agentjones.scene.Hack.console())
                    for (i in 0 until HackText.SLOTS) {
                        val on = hackUp && com.jamesashley.agentjones.scene.Hack.open(i) != null
                        termScale[i] = (termScale[i] + (if (on) dt else -dt) / 0.16f).coerceIn(0f, 1f)
                        val k = termScale[i]
                        val at = com.jamesashley.agentjones.scene.Hack.slot(i)
                        if (k <= 0f) panels[hackTerm(i)]?.move(PARKED)
                        else {
                            // Wide first, then tall: a window snapping open.
                            val e = k * k * (3 - 2 * k)
                            panels[hackTerm(i)]?.move(at, Layout.facing(at))
                            panels[hackTerm(i)]?.components?.get(TransformComponent::class.java)?.setScaleVector(Vector3((e * 1.6f).coerceAtMost(1f), 0.06f + 0.94f * ((e - 0.35f) / 0.65f).coerceIn(0f, 1f), 1f))
                            com.jamesashley.agentjones.scene.Blockers.panel(at, HACK_TERM_DP.first * Layout.mPerDp, HACK_TERM_DP.second * Layout.mPerDp)
                        }
                    }
                    show(LAPSE, screen == Screen.PLAYING && Game.lapse != null, Layout.lapse())
                    show(CARD, screen == Screen.PLAYING && Game.card != null, Layout.lapse())
                    show(ASK, playing && Game.asking != null, Layout.ask())
                    // Set pieces on panels: each where its scene is, and only while its room is up.
                    val prop = if (playing) Game.prop else null
                    val exhibitAt: Vector3? = when (prop) {
                        com.jamesashley.agentjones.core.Prop.SCHEMA, com.jamesashley.agentjones.core.Prop.SCHEMA_KEY, com.jamesashley.agentjones.core.Prop.SCHEMA_WIPE,
                        com.jamesashley.agentjones.core.Prop.SCHEMA_GUARD -> {
                            // Always in sight while it is up (14 December: the caption's panel, nearer and 0.8 m wide,
                            // hid its lower part, and it was taken down for the vector database). Over the factory it
                            // stands above the caption and nearer than it; once the globe comes up it steps out to the
                            // right, past the globe and the answer cards, and stays there until it is put away.
                            if (Game.look == Look.CLOUD) schemaAside = true
                            when {
                                schemaAside && (Game.look == Look.CLOUD || Game.look == Look.FACTORY) -> Vector3(1.0f, Layout.eye + 0.1f, -0.75f)
                                Game.look == Look.FACTORY -> Vector3(0.42f, maxOf(Layout.eye + 0.12f, Layout.caption(Look.FACTORY).y + (CAPTION_DP.second + EXHIBIT_A_DP.second) * 0.5f * Layout.mPerDp + 0.04f), -0.94f)
                                else -> null
                            }
                        }
                        com.jamesashley.agentjones.core.Prop.POSTING, com.jamesashley.agentjones.core.Prop.RESUMES, com.jamesashley.agentjones.core.Prop.RESUMES_GONE ->
                            // While his notes come ahead to be read, the ad steps back and left behind them (owner, 17 Dec:
                            // "Posting removed" hid the notes' left half).
                            if (Game.look != Look.NOIR || Game.board != null) null
                            else if (Game.director?.current is com.jamesashley.agentjones.core.Beat.Note) Vector3(-0.22f, Layout.eye + 0.1f, -1.3f)
                            else Vector3(0.06f, Layout.eye + 0.02f, -0.98f)
                        com.jamesashley.agentjones.core.Prop.BEACON -> if (Game.look != Look.NETWORK && Game.hack == null) Vector3(0.12f, Layout.eye + 0.06f, -1.2f) else null
                        else -> null
                    }
                    if (prop == null) schemaAside = false
                    show(EXHIBIT_A, exhibitAt != null, exhibitAt ?: PARKED)
                    val cutUp = playing && Game.board?.id == "c4_cut"
                    val bookUp = prop == com.jamesashley.agentjones.core.Prop.TOM_JONES || prop == com.jamesashley.agentjones.core.Prop.TOM_JONES_READ
                    val smallAt = when {
                        // Under the exploded essay, over the caption (above it hangs chapter 4's mobile).
                        cutUp -> Vector3(0f, Layout.eye - 0.40f, -0.95f)
                        bookUp && exhibit.bookAt != PARKED -> exhibit.bookAt + Vector3(0f, 0.2f, 0f)
                        prop == com.jamesashley.agentjones.core.Prop.GHOST && ghost.noteAt != null -> ghost.noteAt
                        else -> null
                    }
                    show(EXHIBIT_B, smallAt != null, smallAt ?: PARKED)
                    // The essay's word count rolls down toward what is left, with a tick for every ten words.
                    val cb = Game.board
                    if (cutUp && cb != null) {
                        if (cutFor !== cb) { cutFor = cb; Game.wordsShown = ESSAY_WORDS }
                        val placedNow = Game.director?.placed ?: emptySet()
                        val target = ESSAY_WORDS - cb.pieces.filter { it.slot == "cut" && it.id in placedNow }.sumOf { it.words }
                        val shown = Game.wordsShown
                        if (shown != target) {
                            val step = maxOf(1, (kotlin.math.abs(target - shown) * dt * 2.5f).toInt())
                            val next = if (target < shown) maxOf(target, shown - step) else minOf(target, shown + step)
                            if (next / 10 != shown / 10) Game.tickSoft()
                            Game.wordsShown = next
                        }
                        Game.carryWords = bd.carriedWords
                    } else if (cutFor != null && cb == null) { cutFor = null; Game.carryWords = 0 }
                    show(TOOLS, playing && !crowded && exhibitAt == null && Game.director?.tools?.isNotEmpty() == true, Layout.tools())
                    var tracked = tracker.read(root)
                    val w = tracker.world
                    if (tracked && w != null) {
                        val dtHead = (now - headAt) / 1e9f
                        val moved = headWas?.let { kotlin.math.hypot(kotlin.math.hypot(w.x - it.x, w.y - it.y), w.z - it.z) } ?: 0f
                        var turned = kotlin.math.abs(tracker.worldYaw - yawWas)
                        if (turned > Math.PI) turned = (2 * Math.PI).toFloat() - turned
                        // The tracking origin moved under us: the head cannot cover 35 cm in 0.15 s, or 30 degrees in
                        // 60 ms, so a jump that size is the headset resetting its space (woken from sleep, a system
                        // recenter). After a long stall (asleep) any real change counts.
                        val why = when {
                            Game.recenterAsked -> Game.recenterWhy.also {
                                tracker.eye?.let { e -> Log.i(Game.TAG, "recenter ($it): the head was %.2f m from the room's centre, %.0f deg off"
                                    .format(kotlin.math.hypot(e.x, e.z), Math.toDegrees(tracker.yaw.toDouble()))) }
                            }
                            headWas == null -> null
                            dtHead < 0.15f && moved > 0.35f -> "origin jumped %.2f m".format(moved)
                            dtHead < 0.06f && turned > Math.toRadians(30.0) -> "origin turned %.0f deg".format(Math.toDegrees(turned.toDouble()))
                            dtHead > 2f && (moved > 0.15f || turned > Math.toRadians(20.0)) -> "woke after %.0f s".format(dtHead)
                            else -> null
                        }
                        Game.recenterAsked = false
                        if (why != null) {
                            // The head in the space the root hangs in, from where it is in the room now (the raw tracking
                            // pose is in another space: recentring on it shifted the room 26 cm on the emulator).
                            val local = tracker.eye
                            if (local != null) {
                                val c = cos(stageYaw[0]); val s = sin(stageYaw[0])
                                // A turn by yaw takes local (x, z) to (x cos + z sin, -x sin + z cos).
                                val eyeOut = Vector3(rootAt.x + local.x * c + local.z * s, rootAt.y + local.y, rootAt.z - local.x * s + local.z * c)
                                anchor(eyeOut, stageYaw[0] + tracker.yaw, why)
                            } else anchor(w, tracker.worldYaw, why)
                            tracked = tracker.read(root)
                        }
                        headWas = w; yawWas = tracker.worldYaw; headAt = now
                    }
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
                    val menuOpen = screen == Screen.PLAYING && Game.menuOpen
                    if (menuOpen && !menuWasOpen) menuYaw = faced
                    menuWasOpen = menuOpen
                    // The menu button stays in one place in the room, low on the left (the owner did not like it following the head).
                    val btnAt = Layout.menuButton()
                    panels[MENU_BTN]?.move(if (screen == Screen.PLAYING && !Game.menuOpen && Game.card == null) btnAt else PARKED, facingHead(btnAt))
                    val menuAt = around(menuYaw, 0f, -0.05f, 0.95f)
                    panels[MENU]?.move(if (menuOpen) menuAt else PARKED, facingHead(menuAt))
                    val deskOn = playing && Game.look == Look.DESK
                    val calendarOpen = Game.director?.tools?.contains(com.jamesashley.agentjones.core.Tool.CALENDAR) == true
                    val bypassed = Game.director?.tools?.contains(com.jamesashley.agentjones.core.Tool.BYPASS_PERMISSIONS) == true
                    // A letter taken up early: once its sort begins, still in hand or held over a tray, Jones reads its
                    // quotation before it is filed.
                    unreadInHand[0]?.let { id ->
                        val carrying = draggingLetter[0] || held.any { it.kind == HandHold.LETTER }
                        if (Game.envelope?.id != id || (!carrying && pendingTray[0] == null)) unreadInHand[0] = null
                        else if (Game.sorting) { unreadInHand[0] = null; Game.letterPickedUp() }
                    }
                    // A drop made while a line played is judged once the belt or board takes drops again.
                    pendingTray[0]?.let { t -> if (Game.sorting && !draggingLetter[0]) file(t) else if (!deskOn || Game.envelope == null) { pendingTray[0] = null; dk.refuse() } }
                    if (Game.board == null) pendingKeeps.clear()
                    else if (Game.placing) pendingKeeps.removeFirstOrNull()?.let { k -> lastKeep[0] = -1L; put(k, "keep") }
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
                    exhibit.update(dt, if (playing) Game.prop else null, if (screen == Screen.PLAYING) Game.look else Look.DARK, Game.blackout, if (tracked) tracker.eye else null)
                    // Last frame's fingertips (a hand through Kevin scatters him); "fakewave" stands in on the emulator.
                    outside.hands = if (fakeWave) { waveT += dt; listOf(outside.kevinHead?.let { it + Vector3(0.3f * kotlin.math.sin(waveT * 2.2f), -0.12f + 0.1f * kotlin.math.sin(waveT * 0.9f), 0f) }, null) } else hands.whole.toList()
                    outside.update(dt, if (screen == Screen.PLAYING) Game.look else Look.DARK, Game.blackout, if (tracked) tracker.eye else null, faced, scope, if (playing) Game.finding else null)
                    // The viewer's read-out hangs beside it, on its right, turned the same way.
                    outside.viewer.let { v ->
                        if (v != null && playing) {
                            val (at, turn) = v
                            val w = ENHANCE_DP.first * Layout.mPerDp; val h = ENHANCE_DP.second * Layout.mPerDp
                            val off = com.jamesashley.agentjones.scene.Enhance.W / 2 + 0.06f + w / 2
                            val pos = Vector3(at.x + kotlin.math.cos(turn) * off, at.y, at.z - kotlin.math.sin(turn) * off)
                            panels[ENHANCE]?.move(pos, com.jamesashley.agentjones.scene.yawQuat(turn))
                            com.jamesashley.agentjones.scene.Blockers.panel(pos, w, h)
                        } else panels[ENHANCE]?.move(PARKED)
                    }
                    r.perch = outside.perch ?: turnAt
                    val headEnvelope = Game.envelope
                    if (dk.update(dt, deskOn, headEnvelope, Game.sorting, bypassed, calendarOpen) && headEnvelope != null) Game.missed(headEnvelope)
                    val d = Game.director
                    val boardUp = if (playing) Game.board else null
                    ambience.update(dt, if (playing) Game.look else null, if (playing) Game.prop else null, boardUp != null || bd.lingering, bd.progress,
                        // The hanging piece: chapters 3 to 5 (index 2..4), not in the dark, a blackout or a time lapse.
                        hang = playing && Game.chapterIndex in 2..4 && Game.look != Look.DARK && !Game.blackout && Game.lapse == null && Game.card == null)
                    if (!ghostAsked && Game.chapter?.number == 7) { ghostAsked = true; scope.launch { ghost.load() } }
                    lightwork.update(dt, if (playing && !Game.blackout) Game.look else null)
                    roomMarks.update(dt, if (playing) Game.surveyed else null)
                    ghost.update(dt, playing && Game.prop == com.jamesashley.agentjones.core.Prop.GHOST && !Game.blackout)
                    run {
                        val hp = if (playing) Game.prop else null
                        val holoOn = hp == com.jamesashley.agentjones.core.Prop.HOLODECK || hp == com.jamesashley.agentjones.core.Prop.HOLO_SLEEP
                        val offer = hp == com.jamesashley.agentjones.core.Prop.HOLO_SLEEP
                        if (offer && Game.holoSleepTap && holodeck.offeringSleep) { holodeck.sleep(); Log.i(Game.TAG, "holodeck: sleep chosen") }
                        holodeck.update(dt, holoOn && !Game.blackout, tour = holoOn && !Game.holoSleepTap, offerSleep = offer && !Game.holoSleepTap)
                    }
                    study.update(dt, playing && Game.look == Look.LIBRARY && !Game.blackout, Layout.doc(), bd.docTurn(library = true), bd.docW(), bd.docH(),
                        boardUp != null, Layout.eye, Layout.floor)
                    // The tesseract: made as the library comes up (chapter 4 only: the card's chapter), then run each frame.
                    if (Game.look == Look.LIBRARY && Game.shelfNote && !Game.noTesseract) tesseract.build(bd.shelfCardAt, bd.cardCaseMid, bd.cardCaseHalf)
                    tesseract.update(dt, playing && Game.tesseract && !Game.blackout,
                        playing && Game.shelfNote && !Game.noTesseract && !Game.tessArrived, hands.whole.toList(), Game.tessAutoRing)
                    if (tesseract.arrived && Game.tesseract && !Game.tessArrived) Game.tessArrived = true
                    bd.caseOpen = tesseract.caseOpen; bd.cardOut = tesseract.cardOut
                    val runUp = if (playing) Game.run else null
                    bd.update(dt, boardUp, Game.look, d?.placed ?: emptySet(), Game.placing)
                    if (Game.hoverSlot != bd.hover) Game.hoverSlot = bd.hover
                    // The direct grab: a pinch closed right at a card, letter or orb takes it (a ball is hopped to by a tap, or by a fingertip going into it).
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
                    // The goal reached: the network stays (the finished run, Jones on the goal) until the node has closed round
                    // the player; no hunters, no hops.
                    Game.entering?.let { (run, node) -> Game.entering = null; nw.nodeAt(node)?.let { nodeEntry.start(run, node, it) } }
                    val heldRun = if (runUp == null && playing) nodeEntry.holding else null
                    if (heldRun != null) nw.update(dt, heldRun, nodeEntry.holdingAt, emptyList(), false, emptyList())
                    else nw.update(dt, runUp, d?.at, d?.hunters?.toList() ?: emptyList(), Game.running, tips)
                    nodeEntry.update(dt, com.jamesashley.agentjones.scene.Gaze.eye)
                    if (runUp != null) neck.follow(com.jamesashley.agentjones.scene.Gaze.eye, com.jamesashley.agentjones.scene.Gaze.yaw)
                    if (Game.paused) Game.static(dt, 0f, 0f, 0f, null, false)
                    else Game.static(dt, nw.hiss, nw.contact, nw.rub, nw.staticAt, nw.staticNasty)

                    // Testing the flick: every 4 s a loose card is pinched and thrown at 2 m/s toward its pane (the first to the wrong one).
                    if (Game.flickTest && Game.placing && Game.board?.id == "c1_slop") {
                        flickClock += dt
                        val f = flickIdx
                        if (f < 0 && flickClock > 4f) {
                            val d = Game.director
                            val pc = d?.loose?.firstOrNull { it.slot != null }
                            if (pc != null) {
                                val i = bd.indexOf(pc.id)
                                val slot = if (flickWrong) pc.slot!! else Game.board!!.slots.first { it.id != pc.slot }.id
                                flickWrong = true
                                val from = bd.posOf(i); val to = bd.slotWhere(slot)
                                if (from != null && to != null && i >= 0) {
                                    val dir = to - from; val l = dir.len()
                                    flickVel = dir * (2f / l); flickIdx = i; flickClock = 0f; bd.dragStart(i)
                                    Log.i(Game.TAG, "flicktest: ${pc.id} toward $slot")
                                }
                            }
                        } else if (f >= 0) {
                            if (flickClock < 0.15f) bd.dragBy(f, flickVel * dt)
                            else { flickIdx = -1; flickClock = 0f; put(f, bd.dragEnd(f)) }
                        }
                    }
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
                                // A pinch right at a claim of the rumour in focus strikes it.
                                if (bd.pokeClaim(pt, 0.06f)) { pressTaken[0] = true; Log.i(Game.TAG, "hands: claim struck"); h.last = pt; continue }
                                val piece = bd.pieceNear(pt, 0.08f)
                                val orb = room[0]?.orbNear(pt, 0.07f)
                                when {
                                    piece != null -> { if (pendingPiece[0]?.first == piece) pendingPiece[0] = null; pendingKeeps.remove(piece); h.kind = HandHold.PIECE; h.index = piece; bd.dragStart(piece); Game.pickUp() }
                                    dk.envelopeNear(pt, 0.1f) -> { pendingTray[0] = null; h.kind = HandHold.LETTER; dk.dragStart(); Game.pickUp(); letterTaken() }
                                    orb != null -> { h.kind = HandHold.ORB; h.index = orb; room[0]?.dragStart(orb); Game.pickUp() }
                                }
                                if (h.kind != HandHold.SPENT) Log.i(Game.TAG, "hands: grab ${h.kind} ${h.index}")
                                // A pinch right at the ping or on the viewer counts as a tap on it.
                                else if (outside.poke(pt)) { pressTaken[0] = true; Log.i(Game.TAG, "hands: pinch on the search") }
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
                    if (boardUp == null && runUp == null && nodeEntry.holding == null && !bd.lingering) {
                        if (!tagsClear) { tagsClear = true; for (k in 0 until Game.TAGS) { Game.setTag(k, null); tagPanels[k]?.move(PARKED) } }
                    } else tagsClear = false
                    wallClock += dt; wallLog += dt
                    if (wallClock >= 1f) {
                        wallClock = 0f
                        val spans = runCatching { walls.spans(root) }.getOrElse { emptyList() }
                        com.jamesashley.agentjones.scene.RoomFit.walls = spans
                        Game.roomThings = runCatching { walls.things(root) }.getOrElse { emptyList() }
                            .ifEmpty { if (Game.fakeRoom) fakeRoom() else emptyList() }
                        runCatching { walls.floor(root) }.getOrNull()?.let { Layout.floor = it; Layout.floorFound = it }
                        val key = spans.joinToString("|") { it.key }
                        if (key != wallSeen) { wallSeen = key; wallSince = 0f } else wallSince += 1f
                        if (key != wallKey && key.isNotEmpty() && wallSince >= 2f && !moved(spans, drawnSpans)) wallKey = key
                        if (key != wallKey && key.isNotEmpty() && wallSince >= 2f) {
                            wallKey = key
                            drawnSpans = spans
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
                            Log.i(Game.TAG, "frames: worst gap $worstGap ms, $slowFrames over 50 ms in 10 s")
                            worstGap = 0L; slowFrames = 0
                            Log.i(Game.TAG, "walls: ${walls.describe()}")
                            if (Layout.table == null) runCatching { walls.tables(root) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { t ->
                                Log.i(Game.TAG, "table: none in reach; tops at " + t.joinToString { "(%.2f, %.2f, %.2f)".format(it.x, it.y, it.z) })
                            }
                        }
                    }
                    Game.updateMusic(dt)
                    Game.director?.let { d -> Game.usage += (d.used - Game.usage) * (dt * 3f).coerceAtMost(1f) }
                    probes.update(dt, if (playing) Game.look else null, screen == Screen.PLAYING && Game.chapter?.number == 6, !Game.paused,
                        if (tracked) tracker.eye else null, faced, scope)
                    r.holdNeon = probes.holding
                    r.update(dt, Game.look, screen == Screen.TITLE || (screen == Screen.END && Game.look != Look.LIT), Game.blackout, if (playing) Game.pick?.options?.size ?: 0 else 0,
                        Game.harnessHere, Game.harnessLevel(), Game.maraHere, Game.level(Speaker.MARA), credits = screen == Screen.CREDITS, alarm = Game.alarmLevel(),
                        outsideDark = if (screen == Screen.PLAYING && (Game.prop == com.jamesashley.agentjones.core.Prop.HOLODECK || Game.prop == com.jamesashley.agentjones.core.Prop.HOLO_SLEEP)) 1f else outside.darkness)
                }
            }
        },
    )
}

/** What one hand holds through the direct grab. [SPENT]: the pinch closed on nothing; it takes nothing until it opens. */
private class HandHold(var kind: Int = NONE, var index: Int = -1, var last: Vector3? = null) {
    companion object { const val NONE = 0; const val PIECE = 1; const val LETTER = 2; const val ORB = 3; const val SPENT = 4 }
}

/**
 * Whether the scanned walls [now] differ enough from the ones [drawn] to redraw: a wall more or fewer, or one that
 * has moved more than 25 cm or grown or shrunk more than 40 cm. Smaller changes are the scan refining itself.
 */
private fun moved(now: List<com.jamesashley.agentjones.platform.WallSpan>, drawn: List<com.jamesashley.agentjones.platform.WallSpan>): Boolean {
    if (now.size != drawn.size) return true
    return now.any { w ->
        val near = drawn.minByOrNull { (it.base - w.base).len() } ?: return true
        (near.base - w.base).len() > 0.25f || kotlin.math.abs(near.width - w.width) > 0.4f || kotlin.math.abs(near.height - w.height) > 0.4f
    }
}

/**
 * Testing on the emulator, which has no room scan (a "fakeroom" file): a sofa to the left, two chairs and a table
 * ahead right, a screen on the wall ahead, as outlines in the root's frame (floor at y 0).
 */
private fun fakeRoom(): List<com.jamesashley.agentjones.platform.RoomThing> {
    fun box(cx: Float, cz: Float, w: Float, d: Float, y: Float) = listOf(
        Vector3(cx - w / 2, y, cz - d / 2), Vector3(cx + w / 2, y, cz - d / 2), Vector3(cx + w / 2, y, cz + d / 2), Vector3(cx - w / 2, y, cz + d / 2))
    fun upright(cx: Float, cz: Float, w: Float, y0: Float, y1: Float) = listOf(
        Vector3(cx - w / 2, y0, cz), Vector3(cx + w / 2, y0, cz), Vector3(cx + w / 2, y1, cz), Vector3(cx - w / 2, y1, cz))
    val floor = Layout.floor
    return listOf(
        com.jamesashley.agentjones.platform.RoomThing("SOFA", 1, Vector3(-1.6f, floor + 0.45f, -1.0f),
            listOf(box(-1.6f, -1.0f, 0.8f, 1.8f, floor + 0.45f))),
        com.jamesashley.agentjones.platform.RoomThing("CHAIR", 2, Vector3(0.9f, floor + 0.45f, -1.3f),
            listOf(box(0.9f, -1.3f, 0.45f, 0.45f, floor + 0.45f), box(1.5f, -1.0f, 0.45f, 0.45f, floor + 0.45f))),
        com.jamesashley.agentjones.platform.RoomThing("TABLE", 1, Vector3(1.2f, floor + 0.75f, -1.7f),
            listOf(box(1.2f, -1.7f, 1.0f, 0.6f, floor + 0.75f))),
        com.jamesashley.agentjones.platform.RoomThing("SCREEN", 1, Vector3(0.2f, floor + 1.3f, -2.4f),
            listOf(upright(0.2f, -2.4f, 1.1f, floor + 1.0f, floor + 1.65f))),
    )
}


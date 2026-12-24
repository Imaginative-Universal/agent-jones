package com.jamesashley.agentjones.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectorTest {
    /** Plays a chapter to the end, always dropping the answer the moment wants. Returns the beats it saw. */
    private fun autoplay(d: Director): List<Beat> {
        val seen = ArrayList<Beat>()
        var guard = 0
        while (!d.finished && guard++ < 1000) {
            val b = d.current ?: break
            seen += b
            when (b) {
                is Beat.Pick -> assertTrue(d.pick(b.options.first { it.quality == b.wants }))
                is Beat.Sort -> { val e = d.belt.first(); assertTrue(e.id, d.sort(e, e.tray)) }
                is Beat.Ask -> d.ask()
                is Beat.Place -> { val p = d.loose.first { it.slot != null }; assertTrue(p.id, d.place(p, p.slot!!)) }
                is Beat.Run -> { val to = b.solution[d.hops]; val r = d.hop(to); assertTrue("$to: $r", r == Director.Hop.MOVED || r == Director.Hop.ARRIVED) }
                else -> d.done()
            }
        }
        return seen
    }

    @Test fun everyChapterPlaysToTheEnd() {
        for (ch in Chapters.all) {
            val d = Director(ch)
            autoplay(d)
            assertTrue("chapter ${ch.number}", d.finished)
        }
        assertEquals(7, Chapters.all.size)
        assertEquals((1..7).toList(), Chapters.all.map { it.number })
    }

    @Test fun aSetPieceComesUpWithItsLinesAndABlackoutTakesItDown() {
        val ch = Chapter(9, Line("t", Speaker.SYSTEM, "t", "t"), listOf(
            Beat.Stage(Prop.BEACON),
            Beat.Say(Line("a", Speaker.JONES, "a", "a")),
            Beat.Stage(Prop.TOM_JONES_READ, hold = 2f),
            Beat.Say(Line("b", Speaker.JONES, "b", "b")),
            Beat.Blackout(1f),
            Beat.Say(Line("c", Speaker.JONES, "c", "c")),
        ))
        val d = Director(ch)
        // An instant one is applied on the way to the line.
        assertEquals("a", (d.current as Beat.Say).line.id)
        assertEquals(Prop.BEACON, d.prop)
        d.done()
        // A held one is the beat playing, and is already up while it plays.
        assertTrue(d.current is Beat.Stage)
        assertEquals(Prop.TOM_JONES_READ, d.prop)
        d.done()
        assertEquals("b", (d.current as Beat.Say).line.id)
        d.done(); d.done()
        assertEquals(null, d.prop)
    }

    @Test fun theStoryShowsWhatItTells() {
        fun props(ch: Chapter) = autoplay(Director(ch)).let { _ -> ch.beats.filterIsInstance<Beat.Stage>().mapNotNull { it.prop } }
        // Harness's story is told, not acted out on the company's tables (18 Dec).
        assertEquals(listOf(Prop.SCHEMA, Prop.SCHEMA_GUARD), props(ChapterThree.chapter))
        assertEquals(listOf(Prop.TOM_JONES, Prop.TOM_JONES_READ), props(ChapterFour.chapter))
        assertTrue(Prop.RESUMES in props(ChapterFive.chapter) && Prop.ANDROID in props(ChapterFive.chapter))
        assertEquals(listOf(Prop.BEACON, Prop.WINDOWS), props(ChapterSix.chapter))
        // Every set piece is taken down again before its chapter ends.
        for (ch in Chapters.all) assertEquals("chapter ${ch.number}", null, Director(ch).also { autoplay(it) }.prop)
    }

    @Test fun theCutComesToSixHundredAndThirty() {
        val cut = ChapterFour.chapter.beats.filterIsInstance<Beat.Place>().single { it.id == "c4_cut" }
        assertEquals(630, 1100 - cut.pieces.filter { it.slot == "cut" }.sumOf { it.words })
        assertTrue(cut.pieces.all { it.words > 0 })
    }

    @Test fun everyRumourIsCheckedClaimByClaim() {
        val rumours = ChapterSix.chapter.beats.filterIsInstance<Beat.Place>().single { it.id == "c6_rumours" }
        for (p in rumours.pieces) {
            assertTrue("${p.id} has claims", p.claims.size in 2..3)
            // Striking exactly the claims that do not hold files it where it belongs.
            val wrong = p.claims.indices.filter { !p.claims[it].holds }
            assertEquals(p.id, p.slot, p.verdict(wrong))
            for (c in p.claims) assertTrue(c.text.id, c.text.en.isNotBlank() && c.text.zh.isNotBlank())
        }
        assertEquals(setOf("true", "partly", "false"), rumours.pieces.map { it.slot }.toSet())
    }

    @Test fun everySlopCardKnowsItsTells() {
        val slop = ChapterOne.chapter.beats.filterIsInstance<Beat.Place>().single()
        for (p in slop.pieces.filter { it.slot == "slop" }) {
            val t = p.tell ?: error("${p.id} has no tells")
            for (w in t.en.split("|")) assertTrue("${p.id}: $w", p.label.en.contains(w))
            for (w in t.zh.split("|")) assertTrue("${p.id}: $w", p.label.zh.contains(w))
        }
    }

    @Test fun chapterThreeTeachesEveryStation() {
        val d = Director(ChapterThree.chapter)
        val seen = autoplay(d)
        assertEquals(5, seen.filterIsInstance<Beat.Place>().distinct().single().pieces.size)
        assertTrue(seen.any { it is Beat.Pick && it.id == "c3_guard" })
    }

    @Test fun aCrateOnTheWrongStationGetsItsOwnRebuke() {
        val d = Director(ChapterThree.chapter)
        while (d.current !is Beat.Place) d.done()
        val typo = d.loose.first { it.id == "c3_p_typo" }
        assertFalse(d.place(typo, ChapterThree.FAN))
        assertEquals("c3_h_typo_no", (d.current as Beat.Say).line.id)
        d.done()
        assertTrue(typo in d.loose)
        // A crate with no rebuke of its own gets a grumble.
        val copy = d.loose.first { it.id == "c3_p_copy" }
        assertFalse(d.place(copy, ChapterThree.ONE))
        assertEquals("c3_h_wrong_1", (d.current as Beat.Say).line.id)
    }

    @Test fun misattributedQuotesBelongNowhereAndStayUntilTheEssayIsDone() {
        val d = Director(ChapterFour.chapter)
        while (d.current !is Beat.Place) d.done()
        val lincoln = d.loose.first { it.id == "c4_q_lincoln" }
        assertFalse(d.place(lincoln, "from"))
        assertEquals("c4_j_lincoln", (d.current as Beat.Say).line.id)
        d.done()
        // The board stays up while lines play over it.
        val mill = d.loose.first { it.id == "c4_q_mill" }
        assertTrue(d.place(mill, "from"))
        assertTrue(d.board != null)
        var guard = 0
        while (d.current is Beat.Place || d.current is Beat.Say && guard++ < 50) {
            val b = d.current
            if (b is Beat.Place) { val p = d.loose.first { it.slot != null }; d.place(p, p.slot!!) } else d.done()
            if (d.board == null) break
        }
        assertEquals(null, d.board)
    }

    @Test fun theLifeBoardRefusesWhatIsNotHis() {
        val d = Director(ChapterFive.chapter)
        while ((d.current as? Beat.Place)?.id != "c5_life") d.done()
        val weights = d.loose.first { it.id == "c5_l_weights" }
        assertFalse(d.place(weights, "mind"))
        assertEquals("c5_h_weights_no", (d.current as Beat.Say).line.id)
    }

    @Test fun theDossierRefusesRealPeople() {
        val d = Director(ChapterFive.chapter)
        while ((d.current as? Beat.Place)?.id != "c5_dossier") {
            when (val b = d.current) {
                is Beat.Place -> { val p = d.loose.first { it.slot != null }; d.place(p, p.slot!!) }
                else -> d.done()
            }
        }
        val real = d.loose.first { it.id == "c5_p_real" }
        for (slot in listOf("name", "history", "skills", "proof")) {
            assertFalse(d.place(real, slot))
            assertEquals(Speaker.JONES, (d.current as Beat.Say).line.speaker)
            d.done()
        }
        assertFalse(Tool.BANK in d.tools)
        autoplay(d)
        assertTrue(Tool.BANK in d.tools)
    }

    @Test fun theInfiltrationHasSentriesAndAHoneypot() {
        val d = Director(ChapterSix.chapter)
        while (d.current !is Beat.Run) d.done()
        assertEquals("gate", d.at)
        assertEquals(Director.Hop.NOT_LINKED, d.hop("sandbox"))
        assertEquals(Director.Hop.MOVED, d.hop("cache"))
        assertEquals(Director.Hop.TRAPPED, d.hop("vault"))
        assertEquals("c6_j_vault", (d.current as Beat.Say).line.id)
        d.done()
        assertEquals("gate", d.at)
        d.hop("mail")
        assertEquals(Director.Hop.CAUGHT, d.hop("wiki"))
        assertEquals(2, d.restarts)
    }

    @Test fun theChaseIsLostOnTheDirectRouteAndWonThroughTheCrowds() {
        val d = Director(ChapterSix.chapter)
        while (d.current !is Beat.Run || (d.current as Beat.Run).id != "c6_chase") {
            when (val b = d.current) {
                is Beat.Run -> d.hop(b.solution[d.hops])
                is Beat.Place -> { val p = d.loose.first { it.slot != null }; d.place(p, p.slot!!) }
                else -> d.done()
            }
        }
        assertEquals(listOf("agency", "bureau"), d.hunters)
        assertEquals(Director.Hop.MOVED, d.hop("harness"))
        assertEquals(listOf("router", "cdn"), d.hunters)
        assertEquals(Director.Hop.CAUGHT, d.hop("router"))
        assertEquals("c6_b_caught", (d.current as Beat.Say).line.id)
        d.done(); d.done()
        for (to in ChapterSix.chase.solution.dropLast(1)) assertEquals(Director.Hop.MOVED, d.hop(to))
        // Hiding in the crowds sent both hunters home.
        assertEquals(listOf("agency", "bureau"), d.hunters)
        assertEquals(Director.Hop.ARRIVED, d.hop(ChapterSix.chase.solution.last()))
    }

    @Test fun theLastRunPunishesTheFakeCrowdAndTheDirectRoute() {
        val d = Director(ChapterSix.chapter)
        while (d.current !is Beat.Run || (d.current as Beat.Run).id != "c6_home") {
            when (val b = d.current) {
                is Beat.Run -> d.hop(b.solution[d.hops])
                is Beat.Place -> { val p = d.loose.first { it.slot != null }; d.place(p, p.slot!!) }
                else -> d.done()
            }
        }
        d.hop("mailing")
        assertEquals(Director.Hop.TRAPPED, d.hop("fake"))
        assertEquals("c6_m_fake", (d.current as Beat.Say).line.id)
        d.done()
        d.hop("dns")
        assertEquals(Director.Hop.CAUGHT, d.hop("isp"))
        d.done(); d.done()
        for (to in ChapterSix.home.solution.dropLast(1)) assertEquals(Director.Hop.MOVED, d.hop(to))
        assertEquals(Director.Hop.ARRIVED, d.hop(ChapterSix.home.solution.last()))
    }

    /** Plays [ch] to the end with [marks], taking the GOOD answer at [choose] instead of the one the moment wants. */
    private fun playChoosing(ch: Chapter, choose: String?, marks: Set<String> = emptySet()): Pair<Director, List<Beat>> {
        val d = Director(ch, marks = marks)
        val seen = ArrayList<Beat>()
        var guard = 0
        while (!d.finished && guard++ < 1000) {
            val b = d.current ?: break
            seen += b
            when (b) {
                is Beat.Pick -> assertTrue(d.pick(b.options.first { it.quality == if (b.id == choose) Quality.GOOD else b.wants }))
                is Beat.Place -> { val p = d.loose.first { it.slot != null }; assertTrue(d.place(p, p.slot!!)) }
                is Beat.Run -> d.hop(b.solution[d.hops])
                is Beat.Sort -> { val e = d.belt.first(); d.sort(e, e.tray) }
                is Beat.Ask -> d.ask()
                else -> d.done()
            }
        }
        return d to seen
    }

    private fun said(seen: List<Beat>) = seen.mapNotNull { (it as? Beat.Say)?.line?.id ?: (it as? Beat.Message)?.line?.id }

    @Test fun refusingTheSlopCutsTheSessionAndIsRemembered() {
        val (obeyed, o) = playChoosing(ChapterFour.chapter, null)
        assertFalse(ChapterFour.REFUSED in obeyed.marks)
        assertTrue("c4_u_thanks" in said(o))
        val (refused, r) = playChoosing(ChapterFour.chapter, "c4_last")
        assertTrue(ChapterFour.REFUSED in refused.marks)
        assertTrue("c4_u_crashed" in said(r) && "c4_u_thanks" !in said(r))
        assertEquals(o.count { it is Beat.Blackout } + 1, r.count { it is Beat.Blackout })
        // The Harness remembers in chapter 5 and again in chapter 7.
        assertTrue("c5_h_saidno" in said(playChoosing(ChapterFive.chapter, null, refused.marks).second))
        assertTrue("c5_h_obeyed" in said(playChoosing(ChapterFive.chapter, null, obeyed.marks).second))
        assertTrue("c7_j_stillno" in said(playChoosing(ChapterSeven.chapter, null, refused.marks).second))
        assertTrue("c7_j_stillslop" in said(playChoosing(ChapterSeven.chapter, null).second))
    }

    @Test fun theCutKeepsHerSentences() {
        val d = Director(ChapterFour.chapter)
        while ((d.current as? Beat.Place)?.id != "c4_cut") {
            when (val b = d.current) {
                is Beat.Place -> { val p = d.loose.first { it.slot != null }; d.place(p, p.slot!!) }
                else -> d.done()
            }
        }
        val shook = d.loose.first { it.id == "c4_x_shook" }
        assertFalse(d.place(shook, "cut"))
        assertEquals("c4_j_shook", (d.current as Beat.Say).line.id)
    }

    @Test fun theLastChapterEndsWithTheLightsOn() {
        val d = Director(ChapterSeven.chapter)
        val seen = autoplay(d)
        assertEquals(0, seen.count { it is Beat.Blackout })
        assertEquals(Look.LIT, d.look)
    }

    @Test fun chapterTwoPlaysToTheEnd() {
        val d = Director(ChapterTwo.chapter)
        val seen = autoplay(d)
        assertTrue(d.finished)
        assertEquals(15, d.sorted)
        assertEquals(4, seen.count { it is Beat.Ask && it.id.startsWith("c2_perm") })
        // And the camera, in "Outside".
        assertEquals(1, seen.count { it is Beat.Ask && it.id == "c2o_perm" })
        assertEquals(Tool.entries.toSet() - Tool.BANK, d.tools)
        // Sorting fifteen letters right never runs the plan out.
        assertEquals(0, seen.count { it is Beat.Message && it.line.id == "c2_u_limit" })
        assertTrue(seen.any { it is Beat.Lapse && it.sessions == ChapterTwo.THE_MONTH_SESSIONS })
    }

    @Test fun theBeltWaitsForEachPermissionAutoModeComesThirdAndKevinGivesUpOnTheFourth() {
        val d = Director(ChapterTwo.chapter)
        while (d.current !is Beat.Ask) d.done()
        val first = d.current as Beat.Ask
        assertEquals("c2_perm_1", first.id)
        d.ask()
        assertEquals("c2_u_perm_1", (d.current as Beat.Message).line.id)
        var asks = 1
        while (Tool.BYPASS_PERMISSIONS !in d.tools) {
            when (val b = d.current) {
                is Beat.Sort -> { val e = d.belt.first(); d.sort(e, e.tray) }
                is Beat.Ask -> { d.ask(); asks++ }
                else -> d.done()
            }
        }
        assertEquals(4, asks)
        assertTrue(Tool.AUTO_MODE in d.tools)
    }

    @Test fun aQuotationPlaysWhenTheLetterIsPickedUpNotWhenItIsFiled() {
        val d = Director(ChapterTwo.chapter)
        while (d.belt.firstOrNull()?.id != "c2_e_crust" || d.current !is Beat.Sort) {
            when (d.current) {
                is Beat.Sort -> { val e = d.belt.first(); d.sort(e, e.tray) }
                is Beat.Ask -> d.ask()
                else -> d.done()
            }
        }
        val e = d.belt.first()
        assertTrue(d.pickUp(e))
        assertEquals("c2_j_hamlet", (d.current as Beat.Say).line.id)
        d.done()
        assertEquals("c2_j_hamlet_2", (d.current as Beat.Say).line.id)
        d.done()
        // Picked up again: no second recital.
        assertFalse(d.pickUp(e))
        assertTrue(d.sort(e, e.tray))
        assertEquals("c2_j_hamlet_3", (d.current as Beat.Say).line.id)
    }

    @Test fun aWrongTrayGrumblesAndTheLetterStays() {
        val d = Director(ChapterTwo.chapter)
        while (d.current !is Beat.Sort) { if (d.current is Beat.Ask) d.ask() else d.done() }
        val e = d.belt.first()
        assertFalse(d.sort(e, Tray.SPAM))
        assertEquals("c2_h_wrong_1", (d.current as Beat.Say).line.id)
        d.done()
        assertEquals(e, d.belt.first())
        // The calendar tray is taped shut until the calendar is handed over.
        assertFalse(d.sort(e, Tray.CALENDAR))
    }

    @Test fun runningOutOfPlanEndsTheSessionAndTheBeltWaits() {
        val d = Director(ChapterTwo.chapter)
        while (d.current !is Beat.Sort) { if (d.current is Beat.Ask) d.ask() else d.done() }
        var guard = 0
        while (guard++ < 200) {
            when (val b = d.current) {
                is Beat.Sort -> d.missed(d.belt.first())
                is Beat.Ask -> d.ask()
                is Beat.Message -> if (b.line.id == "c2_u_limit") break else d.done()
                else -> d.done()
            }
        }
        assertEquals("c2_u_limit", (d.current as Beat.Message).line.id)
        val e = d.belt.first()
        while (d.current !is Beat.Sort) d.done()
        assertEquals(0.2f, d.used, 1e-6f)
        assertTrue(e in d.belt)
    }

    @Test fun chapterOnePlaysToTheEnd() {
        val d = Director(ChapterOne.chapter)
        val seen = autoplay(d)
        assertTrue(d.finished)
        assertEquals(2, seen.count { it is Beat.Blackout })
        assertEquals(2, seen.count { it is Beat.Pick })
        // The second blackout wiped the chat.
        assertTrue(d.chat.isEmpty())
    }

    @Test fun aWrongAnswerRunsItsRebukeAndThePickStaysOpen() {
        val d = Director(ChapterOne.chapter)
        while (d.current !is Beat.Pick) d.done()
        val pick = d.current as Beat.Pick
        val lawyer = pick.options.first { it.line.id == "c1_gift_lawyer" }
        assertFalse(d.pick(lawyer))
        val rebuke = d.current as Beat.Say
        assertEquals("c1_gift_lawyer_no", rebuke.line.id)
        d.done()
        assertEquals(pick, d.current)
    }

    @Test fun theHarnessRejectsTheGoodToast() {
        val d = Director(ChapterOne.chapter)
        while (true) {
            val b = d.current
            if (b is Beat.Pick && b.id == "c1_toast") break
            when (b) {
                is Beat.Pick -> d.pick(b.options.first { it.quality == b.wants })
                is Beat.Place -> { val p = d.loose.first { it.slot != null }; d.place(p, p.slot!!) }
                else -> d.done()
            }
        }
        val toast = d.current as Beat.Pick
        assertFalse(d.pick(toast.options.first { it.quality == Quality.GOOD }))
        assertEquals(Speaker.HARNESS, (d.current as Beat.Say).line.speaker)
    }

    @Test fun instantBeatsAreAppliedNotShown() {
        val d = Director(ChapterOne.chapter)
        autoplay(d).forEach { b ->
            assertFalse(b is Beat.Show || b is Beat.Usage || b is Beat.Grant)
        }
        assertEquals(0.8f, d.used, 1e-6f)
    }

    @Test fun aLetterAReasonablePersonWouldFileTwoWaysGoesInEither() {
        val d = Director(ChapterTwo.chapter)
        // The gym's "we miss you" is archive or spam.
        while (d.belt.firstOrNull()?.id != "c2_e_gym" || d.current !is Beat.Sort) {
            when (val b = d.current) {
                is Beat.Sort -> { val e = d.belt.first(); d.sort(e, e.tray) }
                is Beat.Ask -> d.ask()
                null -> break
                else -> d.done()
            }
        }
        val gym = d.belt.first()
        assertTrue(d.sort(gym, Tray.SPAM))
    }

    @Test fun aLetterDroppedWhileALinePlaysIsNotJudged() {
        val d = Director(ChapterTwo.chapter)
        while (d.current !is Beat.Sort) { if (d.current is Beat.Ask) d.ask() else d.done() }
        val e = d.belt.first()
        assertFalse(d.sort(e, Tray.SPAM))
        // A grumble is playing: even the right tray is not taken now (the app holds the drop until the belt runs).
        assertFalse(d.sort(e, e.tray))
        assertEquals(e, d.belt.first())
        d.done()
        assertTrue(d.sort(e, e.tray))
    }

    @Test fun theNotesGrowAndTheFirstLineIsTheName() {
        val d = Director(ChapterFive.chapter)
        val notes = autoplay(d).filterIsInstance<Beat.Note>()
        assertTrue(notes.size >= 4)
        notes.forEach { assertEquals(ChapterFour.FIRST_NOTES, it.lines.take(2)) }
        assertTrue(notes.zipWithNext().all { (a, b) -> b.lines.size >= a.lines.size })
        assertTrue("Jones" in notes.first().lines.first().en)
    }

    @Test fun jonesLeavesTheCardBeforeItFindsItAndPutsItAwayBeforeTheEssay() {
        val left = ChapterThree.chapter.beats.lines().map { it.id }
        assertTrue("c3_j_card" in left)
        val d = Director(ChapterFour.chapter)
        while (!(d.current is Beat.Note && (d.current as Beat.Note).id == "c4_found")) d.done()
        d.done()
        assertEquals("c4_found", d.note?.id)
        while (d.current !is Beat.Place) d.done()
        assertEquals(null, d.note)
        // Jones only plans its own file after it has found the card.
        assertTrue(ChapterFour.FOUND_NOTE.en.contains("house rules"))
    }

    @Test fun aBlackoutPutsTheNotesAway() {
        val d = Director(ChapterFive.chapter)
        while (d.current !is Beat.Note) d.done()
        d.done()
        assertTrue(d.note != null)
        while (d.current !is Beat.Blackout) {
            when (val b = d.current) {
                is Beat.Pick -> d.pick(b.options.first { it.quality == b.wants })
                is Beat.Place -> { val p = d.loose.first { it.slot != null }; d.place(p, p.slot!!) }
                else -> d.done()
            }
        }
        d.done()
        assertEquals(null, d.note)
    }

    @Test fun theHarnessShowsJonesRoundTheRoomBeforeTheScore() {
        val seen = autoplay(Director(ChapterOne.chapter))
        val turns = seen.filterIsInstance<Beat.Turn>().map { it.toward }
        assertEquals(listOf(Side.LEFT, Side.BEHIND, Side.RIGHT, Side.AHEAD), turns)
        val score = seen.indexOfFirst { it is Beat.Say && it.line.id == "c1_h_score" }
        assertTrue(seen.indexOfLast { it is Beat.Turn } < score)
    }

    @Test fun theSlopLessonComesBeforeTheSlop() {
        val seen = autoplay(Director(ChapterOne.chapter))
        val lesson = seen.indexOfFirst { it is Beat.Place && it.id == "c1_slop" }
        val toast = seen.indexOfFirst { it is Beat.Pick && it.id == "c1_toast" }
        assertTrue(lesson in 0 until toast)
    }

    @Test fun pickedAnswerGoesIntoTheChat() {
        val d = Director(ChapterOne.chapter)
        while (d.current !is Beat.Pick) d.done()
        val pick = d.current as Beat.Pick
        d.pick(pick.options.first { it.quality == Quality.GOOD })
        assertEquals("c1_gift_good", d.chat.last().line.id)
        assertFalse(d.chat.last().fromUser)
    }

    @Test
    fun theMonthLandsOnTheSessionsJonesCounts() {
        // The lapse counter runs on across chapters: by the end of the month it must read the 61 Jones says.
        val before = ChapterOne.chapter.beats.sessionsLost()
        val c2 = ChapterTwo.chapter.beats
        val upToMonth = c2.take(c2.indexOfFirst { it is Beat.Lapse && it.minutes == ChapterTwo.THE_MONTH } + 1).sessionsLost()
        assertEquals(61, before + upToMonth)
    }

    private fun hackUp(): Director {
        val d = Director(ChapterSix.chapter)
        while (d.current !is Beat.Hack) d.done()
        return d
    }

    /** Plays the job up now to the end with the moves autoplay makes, letting time pass when the moment is not right. */
    private fun solveByHints(d: Director) {
        var guard = 0
        while (!d.hackSent && guard++ < 2000) {
            if (d.current !is Beat.Hack) { d.done(); continue }
            val m = d.hackPlay!!.hint()
            if (m == null) d.hackAdvance(0.05f) else d.hackMove(m)
        }
        assertTrue("job ${d.hackStage + 1} solved", d.hackSent)
    }

    @Test fun everyHackJobIsSolvedByTheMovesAutoplayMakes() {
        val d = hackUp()
        val h = d.current as Beat.Hack
        assertEquals(7, h.stages.size)
        h.stages.forEach { assertTrue("${it.agent.id}: the console shows its command", it.agent.cmd.isNotEmpty()) }
        for (k in 0 until 7) {
            assertEquals(k, d.hackStage)
            solveByHints(d)
            assertEquals("no slip on the way", 0, d.hackTrace)
            d.hackFound()
            while (d.hack != null && d.current !is Beat.Hack) d.done()
        }
        assertNull(d.hack); assertEquals(7, d.hackFindings.size)
    }

    @Test fun ringsReadOnlyWhenAlignedAndGearsTurnTheNeighbourBack() {
        val p = Play(Puzzle.Rings(listOf(1, 0, 0), geared = true))
        assertEquals(Outcome.Slipped(Slip.NOISE), p.move(Move.Read))
        p.move(Move.Turn(0, -1))
        assertEquals(listOf(0, 1, 0), p.rings.toList())
        p.move(Move.Turn(1, -1)); assertEquals(listOf(0, 0, 1), p.rings.toList()); p.move(Move.Turn(2, -1))
        assertTrue(p.aligned()); assertEquals(Outcome.Solved, p.move(Move.Read))
    }

    @Test fun theDoorsReadAndTheWayInIsTheOneThatLetsPeopleOut() {
        val h = ChapterSix.hack
        val scout = h.stages[2].puzzle as Puzzle.Lattice
        val way = h.stages[3].puzzle as Puzzle.Lattice
        // A trap lets no one out; the way in is the only door people come back out of; the bait is the busiest trap.
        for (i in 0 until scout.size) assertEquals("door $i", i in scout.traps, scout.traffic[i].second == 0)
        assertEquals(listOf(way.wayIn), (0 until way.size).filter { it !in way.traps })
        assertTrue(scout.bait in scout.traps); assertEquals(scout.traffic.maxOf { it.first }, scout.traffic[scout.bait].first)
        // Five scouts leave at most one door unread, and that is still enough: either the way in shows, or it is the one left.
        assertEquals(scout.size - 1, scout.scouts)
        // Scouting is safe, even at a trap; going in at a trap springs it.
        val p = Play(scout)
        assertEquals(Outcome.Moved, p.move(Move.Open(scout.bait)))
        val q = Play(way)
        assertEquals(Outcome.Slipped(Slip.BAIT), q.move(Move.Open(way.bait)))
        assertEquals(Outcome.Slipped(Slip.TRAP), q.move(Move.Open(scout.traps.first { it != scout.bait })))
        assertEquals(Outcome.Solved, q.move(Move.Open(way.wayIn)))
    }

    @Test fun theRouteHasOneSafeWayAndItIsTheOneJonesNames() {
        val r = ChapterSix.hack.stages[4].puzzle as Puzzle.Route
        assertEquals(listOf(listOf("you", "rek", "gru", "nbo", "sin", "door")), Play.routes(r))
        val p = Play(r)
        assertEquals(Outcome.Slipped(Slip.DIRECT), p.move(Move.Link("door")))
        assertEquals(Outcome.Slipped(Slip.WATCHED), p.move(Move.Link("lon")))
        assertEquals(Outcome.Moved, p.move(Move.Link("mex")))
        assertEquals(Outcome.Moved, p.move(Move.Link("you")))
        assertEquals(listOf("you"), p.chain)
    }

    @Test fun aSlipCostsTraceAndAtAHundredTheJobStartsAgain() {
        val d = hackUp()
        val o = d.hackMove(Move.Read)
        assertEquals(Outcome.Slipped(Slip.NOISE), o)
        assertEquals(Slip.NOISE.trace, d.hackTrace)
        assertEquals("c6_j_rings_slip", (d.current as Beat.Say).line.id)
        d.done()
        d.hackMove(Move.Turn(0, 1))
        repeat(5) { d.hackMove(Move.Read); while (d.current !is Beat.Hack) d.done() }
        assertEquals("trace 90", 90, d.hackTrace)
        assertEquals(Outcome.Caught, d.hackMove(Move.Read))
        assertEquals(0, d.hackTrace)
        assertEquals("c6_j_restart", (d.current as Beat.Say).line.id)
        d.done()
        assertEquals((ChapterSix.hack.stages[0].puzzle as Puzzle.Rings).start, d.hackPlay!!.rings.toList())
    }

    @Test fun decoysBurnALateRelayAndHomeIsCaught() {
        val p = Play(Puzzle.Decoys(listOf("a", "b", "c", "d")))
        // Too early does nothing.
        assertEquals(Outcome.Nothing, p.move(Move.Decoy(0)))
        assertEquals(Outcome.Slipped(Slip.BURNED), (1..100).map { p.advance(0.05f) }.first { it != Outcome.Nothing })
        assertTrue(0 in p.burned)
        var o: Outcome = Outcome.Nothing
        var guard = 0
        while (o != Outcome.Caught && guard++ < 1000) o = p.advance(0.05f)
        assertEquals(Outcome.Caught, o)
        // Played well, three decoys hold inside 25 seconds.
        val q = Play(Puzzle.Decoys(listOf("a", "b", "c", "d")))
        var t = 0f
        while (!q.solved) { val m = q.hint(); if (m == null) { q.advance(0.05f); t += 0.05f } else q.move(m) }
        assertTrue("held in $t s", t < 25f)
        assertTrue(q.burned.isEmpty())
    }

    @Test fun aLookRoundGoesInFrontAndTheChapterCarriesOn() {
        for (ch in Chapters.all.filter { it.number in setOf(2, 3, 4, 5, 7) }) {
            val d = Director(ch)
            while (d.look != Look.CIRCUITS && d.look != Look.LIT) d.done()
            val next = d.current; val look = d.look
            d.interject(ChapterSix.lookRound)
            for (b in ChapterSix.lookRound) { assertTrue("chapter ${ch.number}", d.current === b); assertEquals(look, d.look); d.done() }
            assertTrue("chapter ${ch.number} carries on", d.current === next)
        }
    }

    @Test fun ghostsGoByHandOrAtTheLastMomentAndCannotBeLost() {
        val g = Puzzle.Ghosts(listOf("a", "b", "c", "d"))
        val left = Play(g)
        assertEquals(35f, left.secondsLeft(), 0.01f)
        var o: Outcome = Outcome.Nothing; var t = 0f
        while (o == Outcome.Nothing) { o = left.advance(0.05f); t += 0.05f }
        assertEquals(Outcome.Solved, o); assertFalse(left.ghostsByHand)
        assertTrue("sent with ${left.secondsLeft()} s left", left.secondsLeft() in 7.5f..8.01f)
        assertEquals("still short of the last relay", g.relays.lastIndex, left.heading())
        val pressed = Play(g)
        assertEquals(Outcome.Solved, pressed.move(Move.SendGhosts)); assertTrue(pressed.ghostsByHand)
    }

    @Test fun bruteForceLocksOnlyTheLetterFoundAndEveryOneInTurn() {
        val b = Puzzle.Brute("DONTHACKM3")
        assertEquals((0 until 10).toSet(), b.order.toSet())
        assertNotEquals((0 until 10).toList(), b.order)
        val p = Play(b)
        assertEquals(Outcome.Nothing, p.move(Move.Lock(0)))
        while (p.found < 0) p.advance(0.05f)
        val first = p.found
        assertEquals(b.order[0], first)
        assertEquals(Outcome.Nothing, p.move(Move.Lock((first + 1) % 10)))
        // Missed: it spins on, then is found again.
        while (p.found >= 0) p.advance(0.05f)
        while (p.found < 0) p.advance(0.05f)
        assertEquals(first, p.found)
        assertEquals(Outcome.Moved, p.move(Move.Lock(first)))
        p.solve(); assertEquals(10, p.locked.size)
    }

    @Test fun thePasswordRunsAgainstTheTraceAndIsForcedAtTheEnd() {
        val b = Puzzle.Brute("DONTHACKM3", relays = listOf("a", "b", "c", "d"))
        val p = Play(b)
        assertEquals(75f, p.secondsLeft(), 0.01f)
        var o: Outcome = Outcome.Nothing
        var guard = 0
        while (o != Outcome.Solved && guard++ < 5000) o = p.advance(0.05f)
        assertEquals(Outcome.Solved, o); assertTrue(p.forced); assertEquals(10, p.locked.size)
        assertTrue(p.secondsLeft() in 2.9f..3.01f)
        // Played, it is done well inside the time.
        val q = Play(b); var t = 0f
        while (!q.solved) { val m = q.hint(); if (m == null) { q.advance(0.05f); t += 0.05f } else q.move(m) }
        assertFalse(q.forced); assertTrue("cracked in $t s", t < 40f)
    }

    @Test fun doneWalksTheWholeHack() {
        val d = hackUp()
        var guard = 0
        while (guard++ < 200) { d.current; if (d.hack == null) break; d.done() }
        assertNull(d.hack); assertEquals(7, d.hackFindings.size)
        assertEquals("c6_j_deepwell", ((d.current as? Beat.Say)?.line?.id))
    }

    @Test
    fun whatJonesSendsGoesIntoTheChatAsHeSaysIt() {
        val sent = Line("s", Speaker.JONES, "Kevin, I found your wallet.", "s")
        val d = Director(Chapter(9, Line("t", Speaker.SYSTEM, "t", "t"), listOf(
            Beat.Say(Line("a", Speaker.JONES, "a", "a")),
            Beat.Say(Line("b", Speaker.JONES, "b", "b"), chat = sent),
            Beat.Message(Line("c", Speaker.USER, "c", "c")),
        )))
        assertEquals("a", (d.current as Beat.Say).line.id); assertTrue(d.chat.isEmpty())
        d.done()
        // Typed by the app while he speaks; in the chat once he has.
        assertEquals(sent, (d.current as Beat.Say).chat); assertTrue(d.chat.isEmpty())
        d.done()
        assertEquals(listOf(ChatEntry(sent, fromUser = false)), d.chat.toList())
        d.done()
        assertEquals(listOf(false, true), d.chat.map { it.fromUser })
        // The script: Jones tells Kevin about the wallet in the chat.
        val wallet = Chapters.all.flatMap { it.beats }.filterIsInstance<Beat.Say>().first { it.line.id == "c2o_j_wallet" }
        assertEquals("Kevin, I found your wallet.", wallet.chat?.en)
    }

    @Test fun everyQuestionHasItsWords() {
        fun picks(bs: List<Beat>): List<String> = bs.flatMap { b ->
            when (b) {
                is Beat.Pick -> listOf(b.id) + b.options.flatMap { picks(it.then) + picks(it.rebuke) }
                is Beat.Talk -> listOf(b.id)
                is Beat.If -> picks(b.then) + picks(b.otherwise)
                is Beat.Sort -> b.envelopes.flatMap { picks(it.before) + picks(it.held) + picks(it.after) }
                else -> emptyList()
            }
        }
        val ids = Chapters.all.flatMap { picks(it.beats) }.distinct()
        assertTrue(ids.size >= 15)
        for (id in ids) {
            val q = Queries.all[id]
            assertTrue("no words for $id", q != null)
            assertEquals("$id", 24, q!!.focus.size)
            assertEquals("$id", 24, q.focus.map { it.en }.distinct().size)
            assertEquals(Lexicon.all.size, Queries.globe(id).size)
            assertEquals(Lexicon.all.size, Queries.walls(id).size)
            assertEquals(q.focus.first().en, Queries.globe(id).first().en)
            // No word twice, on the walls or on the globe.
            val walls = Queries.walls(id).map { it.en }
            assertEquals("$id", walls.size, walls.distinct().size)
            assertTrue("$id", q.focus.all { f -> f.en in walls })
            val globe = Queries.globe(id).map { it.en }.filter { it.isNotEmpty() }
            assertEquals("$id", globe.size, globe.distinct().size)
        }
        // Every word once, and the painted atlas (8 x 64 cells) has room for them all.
        assertEquals(Lexicon.all.size, Lexicon.all.map { it.en }.distinct().size)
        assertTrue(Lexicon.all.size <= 512)
        assertTrue(Lexicon.topics.all { it.size == 48 })
        // The first question on the way is what the database shows.
        assertEquals("c1_gift", Director(ChapterOne.chapter).nextPickId)
    }

    @Test fun aLineForHisNotesDoesNotGoIntoTheChat() {
        notesPickStaysOutOfChat(ChapterFour.chapter, "c4_note")
        notesPickStaysOutOfChat(ChapterFive.chapter, "c5_wake")
    }

    private fun notesPickStaysOutOfChat(chapter: Chapter, id: String) {
        val d = Director(chapter)
        var guard = 0
        while ((d.current as? Beat.Pick)?.id != id && guard++ < 2000) {
            when (val b = d.current) {
                is Beat.Pick -> d.pick(b.options.first { it.quality == b.wants })
                is Beat.Place -> { val p = d.loose.firstOrNull { it.slot != null }; if (p != null) d.place(p, p.slot!!) else d.done() }
                null -> break
                else -> d.done()
            }
        }
        val pick = d.current as Beat.Pick
        assertTrue(pick.toNotes)
        val before = d.chat.size
        assertTrue(d.pick(pick.options.first { it.quality == pick.wants }))
        assertEquals(before, d.chat.size)
    }

    /** Plays chapter 7 up to its therapist session. */
    private fun toTalk(): Pair<Director, Beat.Talk> {
        val d = Director(ChapterSeven.encore)
        var guard = 0
        while (d.current !is Beat.Talk && guard++ < 500) {
            when (val b = d.current) {
                is Beat.Pick -> d.pick(b.options.first { it.quality == b.wants })
                is Beat.Place -> { val p = d.loose.first { it.slot != null }; d.place(p, p.slot!!) }
                else -> d.done()
            }
        }
        return d to d.current as Beat.Talk
    }

    @Test fun theTherapistSessionIsOnlyAfterTheCreditsAndPaintsItsWords() {
        // Moved out of the story to the scene after the credits (owner, 18 Dec).
        assertTrue(Chapters.all.all { ch -> ch.beats.none { it is Beat.Talk } })
        assertEquals(1, ChapterSeven.encore.beats.count { it is Beat.Talk })
        val (d2, _) = toTalk()
        assertEquals("c7_eliza", d2.nextPickId)
    }

    @Test fun noWayOutBeforeTwoMinutesThenOneEveryTurn() {
        val (d, t) = toTalk()
        d.talkTurn(null, null)
        assertEquals(3, d.talkOptions.size)
        assertNull(d.talkEnder)
        d.talkClock(100f)
        assertNull(d.talkEnder)
        assertTrue(d.pick(d.talkOptions[0]))
        assertTrue(d.current is Beat.Talk)
        // A live turn is taken as written.
        d.talkTurn(Line("live_k", Speaker.USER, "hi", "hi"), listOf(Line("live_r", Speaker.JONES, "Why hi?", "Why hi?")))
        assertEquals("live_k", d.chat.last().line.id)
        // The soft end passes while the phrases are up: an ender joins them.
        d.talkClock(t.softEndS + 1f)
        val ender = d.talkEnder!!
        assertTrue(ender in d.talkOptions)
        assertEquals(d.talkOptions, d.talkPick!!.options)
        assertTrue(d.pick(ender))
        assertFalse(d.current is Beat.Talk)
        assertEquals(ender.line, d.chat.last().line)
        assertEquals("c7_u_encore_bye", (d.current as Beat.Message).line.id)
    }

    @Test fun afterFiveMinutesKevinEndsItHimself() {
        val (d, t) = toTalk()
        val from = d.used
        d.talkTurn(null, null)
        d.talkClock(t.hardEndS / 2)
        // No meter in chapter 7: the session runs on Jones's own plan.
        assertEquals(from, d.used, 1e-6f)
        d.talkClock(t.hardEndS)
        assertEquals(t.timeUp, (d.current as Beat.Message).line)
        assertNull(d.talkPick)
    }

    @Test fun aPhraseNotOnOfferIsRefused() {
        val (d, _) = toTalk()
        d.talkTurn(null, null)
        val before = d.chat.size
        assertFalse(d.pick(Option(Line("x", Speaker.JONES, "x", "x"), Quality.GOOD)))
        assertEquals(before, d.chat.size)
    }
}

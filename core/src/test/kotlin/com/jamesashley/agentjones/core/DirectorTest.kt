package com.jamesashley.agentjones.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test fun theDossierRefusesRealPeople() {
        val d = Director(ChapterFive.chapter)
        while (d.current !is Beat.Place) d.done()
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
        assertEquals(12, d.sorted)
        assertEquals(3, seen.count { it is Beat.Ask })
        assertEquals(Tool.entries.toSet() - Tool.BANK, d.tools)
        // Sorting twelve letters right never runs the plan out.
        assertEquals(0, seen.count { it is Beat.Message && it.line.id == "c2_u_limit" })
        assertTrue(seen.any { it is Beat.Lapse && it.sessions == ChapterTwo.THE_MONTH_SESSIONS })
    }

    @Test fun theBeltWaitsForEachPermissionAndKevinGivesUpOnTheThird() {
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
        assertEquals(3, asks)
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
            if (b is Beat.Pick) d.pick(b.options.first { it.quality == b.wants }) else d.done()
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

    @Test fun pickedAnswerGoesIntoTheChat() {
        val d = Director(ChapterOne.chapter)
        while (d.current !is Beat.Pick) d.done()
        val pick = d.current as Beat.Pick
        d.pick(pick.options.first { it.quality == Quality.GOOD })
        assertEquals("c1_gift_good", d.chat.last().line.id)
        assertFalse(d.chat.last().fromUser)
    }
}

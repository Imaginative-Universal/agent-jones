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
                else -> d.done()
            }
        }
        return seen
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

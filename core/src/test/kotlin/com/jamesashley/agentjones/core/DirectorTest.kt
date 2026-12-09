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
            if (b is Beat.Pick) assertTrue(d.pick(b.options.first { it.quality == b.wants })) else d.done()
        }
        return seen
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

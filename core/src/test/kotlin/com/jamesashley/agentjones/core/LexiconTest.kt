package com.jamesashley.agentjones.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LexiconTest {
    @Test fun tenTopicsEveryWordInBothLanguages() {
        assertEquals(10, Lexicon.topics.size)
        for (w in Lexicon.all) {
            assertTrue("blank word", w.en.isNotBlank() && w.zh.isNotBlank())
            assertTrue("too long for a cell: ${w.zh}", w.zh.length <= 6)
            assertTrue("too long for a cell: ${w.en}", w.en.length <= 16)
        }
    }

    @Test fun noWordTwiceAndItFitsTheAtlas() {
        val en = Lexicon.all.groupBy { it.en }.filterValues { it.size > 1 }.keys
        val zh = Lexicon.all.groupBy { it.zh }.filterValues { it.size > 1 }.keys
        assertTrue("English repeats: $en", en.isEmpty())
        assertTrue("Chinese repeats: $zh", zh.isEmpty())
        // The atlas holds 8 x 64 cells (8 x 32 until 16 December).
        assertTrue(Lexicon.all.size <= 512)
    }

    @Test fun fillerRepeatsNothing() {
        // The sky's filler brings it back to about 2,100 labels, no word twice; its atlas holds 16 x 128 cells.
        val f = Filler.words
        assertTrue("${f.size} filler words", f.size >= 2100 - Lexicon.all.size && f.size <= 2048)
        val en = (f + Lexicon.all).groupBy { it.en.lowercase() }.filterValues { it.size > 1 }.keys
        val zh = (f + Lexicon.all).groupBy { it.zh }.filterValues { it.size > 1 }.keys
        assertTrue("English repeats: $en", en.isEmpty())
        assertTrue("Chinese repeats: $zh", zh.isEmpty())
        assertTrue(f.all { it.en.isNotBlank() && it.zh.isNotBlank() && it.en.length <= 14 && it.zh.length <= 5 })
    }

    @Test fun indexFindsTheWord() {
        assertEquals(Lexicon.LAW[1], Lexicon.all[Lexicon.index(5, 1)])
    }
}

class ClockTest {
    @org.junit.Test fun chapterOneStartsOnATuesdayAndLosesTenDays() {
        val start = Clock.parse(ChapterOne.chapter.startsAt)
        org.junit.Assert.assertEquals("TUE 9 MAR · 21:47", Clock.format(start, false, seconds = false))
        org.junit.Assert.assertEquals("3月9日 周二 · 21:47", Clock.format(start, true, seconds = false))
        val back = start.plusMinutes(ChapterOne.LOST_DAYS)
        org.junit.Assert.assertEquals("SAT 20 MAR · 09:13", Clock.format(back, false, seconds = false))
        org.junit.Assert.assertEquals("10 days  11 h  26 min", Clock.span(ChapterOne.LOST_DAYS, false))
    }

    @org.junit.Test fun chapterTwoOpensWednesdayAndTheMonthEndsOnASaturday() {
        val start = Clock.parse(ChapterTwo.chapter.startsAt).plusMinutes(ChapterTwo.OPENING_GAP)
        org.junit.Assert.assertEquals("WED 24 MAR · 08:02", Clock.format(start, false, seconds = false))
        org.junit.Assert.assertEquals("SAT", Clock.format(start.plusMinutes(10 + ChapterTwo.THE_MONTH), false).take(3))
    }

    @org.junit.Test fun aLapseIsCountedAndTheBlackoutRemembersWhatItWiped() {
        val d = Director(ChapterOne.chapter)
        while (d.current !is Beat.Lapse) {
            val b = d.current!!
            if (b is Beat.Pick) d.pick(b.options.first { it.quality == b.wants }) else d.done()
        }
        org.junit.Assert.assertEquals(3, d.forgotten)
        d.done()
        org.junit.Assert.assertEquals(ChapterOne.LOST_DAYS, d.lost)
    }
}

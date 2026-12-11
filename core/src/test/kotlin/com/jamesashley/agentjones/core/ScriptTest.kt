package com.jamesashley.agentjones.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScriptTest {
    // A line may be shared (the belt's grumbles serve both belts); the same line twice is fine, two lines one id is not.
    private val lines = Chapters.all.flatMap { it.beats.lines() + it.title }.distinct()

    @Test fun lineIdsAreUnique() {
        val dupes = lines.groupBy { it.id }.filterValues { it.size > 1 }.keys
        assertTrue("duplicate ids: $dupes", dupes.isEmpty())
    }

    @Test fun everyLineHasBothLanguages() {
        lines.forEach {
            assertTrue("${it.id} has no English", it.en.isNotBlank())
            assertTrue("${it.id} has no Chinese", it.zh.isNotBlank())
            assertTrue("${it.id}: the Chinese has no Chinese characters", it.zh.any { c -> c.code in 0x4E00..0x9FFF })
        }
    }

    @Test fun idsAreSafeFileNames() {
        lines.forEach { assertTrue(it.id, Regex("[a-z0-9_]+").matches(it.id)) }
    }

    @Test fun everyPickCanBeClosed() {
        Chapters.all.flatMap { it.beats }.filterIsInstance<Beat.Pick>().forEach { p ->
            assertEquals(p.id, 1, p.options.count { it.quality == p.wants })
            // Every option that does not close it says why.
            p.options.filter { !p.takes(it.quality) }.forEach { assertTrue(it.line.id, it.rebuke.isNotEmpty()) }
        }
    }

    @Test fun eachChapterOpensOnTheDayItsScriptSays() {
        fun opens(ch: Chapter, gap: Long) = Clock.parse(ch.startsAt).plusMinutes(gap)
        assertEquals("2027-04-26T09:14", opens(ChapterThree.chapter, ChapterThree.OPENING_GAP).toString())
        assertEquals(java.time.DayOfWeek.MONDAY, opens(ChapterThree.chapter, ChapterThree.OPENING_GAP).dayOfWeek)
        assertEquals("2027-05-15T21:12", opens(ChapterFour.chapter, ChapterFour.OPENING_GAP).toString())
        assertEquals("2027-05-28T17:48", opens(ChapterFive.chapter, ChapterFive.OPENING_GAP).toString())
        assertEquals(java.time.DayOfWeek.FRIDAY, opens(ChapterFive.chapter, ChapterFive.OPENING_GAP).dayOfWeek)
        assertEquals(java.time.DayOfWeek.SATURDAY, Clock.parse(ChapterFive.FIRST_MORNING).dayOfWeek)
        // Payday is a Friday, two weeks after the first morning, and chapter 6 starts where it left the clock.
        assertEquals(java.time.DayOfWeek.FRIDAY, Clock.parse(ChapterFive.PAYDAY).dayOfWeek)
        assertTrue(Clock.parse(ChapterSix.chapter.startsAt) > Clock.parse(ChapterFive.PAYDAY))
        assertEquals("2027-06-17T02:17", opens(ChapterSix.chapter, ChapterSix.OPENING_GAP).toString())
        assertEquals("2028-03-05T09:30", opens(ChapterSeven.chapter, ChapterSeven.THE_YEAR).toString())
        // The eleventh anniversary, a week on, is a Sunday like the message says.
        assertEquals(java.time.DayOfWeek.SUNDAY, Clock.parse(ChapterSeven.MORNING).plusDays(7).dayOfWeek)
    }

    @Test fun everyRunCanBeWonAndEveryNodeIsReachable() {
        Chapters.all.flatMap { it.beats }.filterIsInstance<Beat.Run>().forEach { r ->
            assertEquals(r.id, 1, r.nodes.count { it.kind == NodeKind.GOAL })
            r.links.forEach { (a, b) -> r.node(a); r.node(b) }
            r.nodes.forEach { n -> assertTrue("${r.id}: ${n.id} has no links", r.neighbours(n.id).isNotEmpty()) }
        }
    }

    @Test fun everyBoardCanBeFinished() {
        Chapters.all.flatMap { it.beats }.filterIsInstance<Beat.Place>().forEach { b ->
            val slots = b.slots.map { it.id }.toSet()
            b.pieces.forEach { p -> assertTrue("${b.id}: ${p.id}", p.slot == null || p.slot in slots) }
            b.pieces.filter { it.slot == null }.forEach { assertTrue("${it.id}: a decoy says why", it.rebuke.isNotEmpty()) }
        }
    }
}

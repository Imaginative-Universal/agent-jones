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
            p.options.filter { it.quality != p.wants }.forEach { assertTrue(it.line.id, it.rebuke.isNotEmpty()) }
        }
    }
}

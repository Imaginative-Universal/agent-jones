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
        // The atlas holds 8 x 32 cells.
        assertTrue(Lexicon.all.size <= 256)
    }

    @Test fun indexFindsTheWord() {
        assertEquals(Lexicon.LAW[1], Lexicon.all[Lexicon.index(5, 1)])
    }
}

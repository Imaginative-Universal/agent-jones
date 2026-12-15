package com.jamesashley.agentjones.core

/**
 * The English that Jones's second voice (b) still speaks. When a voiced line's English changes, voice a is re-recorded
 * first and the owner hears it before b is; until then b plays its old file, and its caption shows these old words so
 * the caption and the voice agree. Remove an entry once its `_en_b` file has been re-recorded.
 */
object Legacy {
    // Empty since 14 December: voice b was re-recorded for every changed line.
    val oldEn: Map<String, String> = emptyMap()

    /** [line] as voice [voiceId] speaks it in English: the old words while that voice has not been re-recorded. */
    fun asSpoken(line: Line, voiceId: String): Line =
        if (line.speaker == Speaker.JONES && voiceId == "b") oldEn[line.id]?.let { line.copy(en = it) } ?: line else line
}

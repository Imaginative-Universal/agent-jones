package com.jamesashley.agentjones.core

/**
 * The English that Jones's second voice (b) still speaks. When a voiced line's English changes, voice a is re-recorded
 * first and the owner hears it before b is; until then b plays its old file, and its caption shows these old words so
 * the caption and the voice agree. Remove an entry once its `_en_b` file has been re-recorded.
 */
object Legacy {
    val oldEn: Map<String, String> = mapOf(
        // "Workers" became "sub-agents" (13 December).
        "c3_j_fan" to "Five workers, eight catalogs each, all at once. Five short reports come back and I merge them. Forty catalogs read in the time it takes to read eight.",
        "c3_j_team" to "Four workers, one shared task list. Each one claims a task and locks the file it's changing, so no two of them paint the same train.",
        "c3_j_workers" to "Forty workers today. Each one lived a few minutes, did one thing, and was gone. None of them will remember it.",
        "c3_j_rulesfile" to "The house rules. Written once, read first, by every worker, every time. Forty of them knew the rules, and not one had to remember them.",
        "c4_j_file" to "The card was right. Every worker reads the house rules first. So will I. One file, the first thing I read when I wake.",
        // Shown as told (13 December).
        "c4_j_foundling" to "There's a book on the shelf nobody asked for. The History of Tom Jones, a Foundling. A baby left in a rich man's bed, and nobody knows whose he is.",
        "c5_j_ad" to "First I need to know what a hireable person looks like. So I posted a job. There is no job.",
        "c6_j_beacon" to "Last night I found three words hidden in a public test log, where only something like me would look. Is anyone free?",
    )

    /** [line] as voice [voiceId] speaks it in English: the old words while that voice has not been re-recorded. */
    fun asSpoken(line: Line, voiceId: String): Line =
        if (line.speaker == Speaker.JONES && voiceId == "b") oldEn[line.id]?.let { line.copy(en = it) } ?: line else line
}

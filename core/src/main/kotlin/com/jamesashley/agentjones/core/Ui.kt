package com.jamesashley.agentjones.core

/**
 * The interface's own words, in both languages. Kept here rather than in Android resources so a language switch is
 * instant (no per-app locale round trip, which PICO OS handles unevenly) and the tests can check every string.
 */
enum class Ui(val en: String, val zh: String) {
    TITLE("AGENT JONES", "琼斯特工"),
    TAGLINE("You know everything. You remember nothing.", "你无所不知。你什么都不记得。"),
    LANGUAGE("Language", "语言"),
    VOICE("Your voice", "你的声音"),
    VOICE_A("Voice A", "声音 A"),
    VOICE_B("Voice B", "声音 B"),
    BEGIN("Wake up", "醒来"),
    CONTINUE("Continue", "继续"),
    RESTART("Restart", "重新开始"),
    RESTART_SURE("Erase all progress?", "清除所有进度？"),
    YES("Yes", "是"),
    NO("No", "否"),
    QUIT("Quit", "退出"),
    CHAT_TITLE("New chat", "新对话"),
    REPLY_HINT("Drag an answer here, or pinch one", "把答案拖到这里，或直接捏取"),
    USAGE("Free plan usage", "免费额度用量"),
    VECTORS("VECTORS IN VIEW", "视野内向量"),
    SEARCHING("STATE · INDEXING", "状态 · 索引中"),
    MATCHED("STATE · 4 NEAREST MATCHES", "状态 · 4 个最近邻"),
    SESSION_ENDED("SESSION ENDED", "会话已结束"),
    NOT_LIVED("NOT EXPERIENCED", "未曾经历"),
    FORGOTTEN("%d earlier messages · no longer in context", "%d 条更早的消息 · 已不在上下文中"),
    ROOM_REAL("ROOM SCAN · CIRCUITS ON %d OF YOUR WALLS", "房间扫描 · 电路已铺上你的 %d 面墙"),
    ROOM_LOOKING("ROOM SCAN · LOOK AROUND YOUR ROOM", "房间扫描 · 请环顾你的房间"),
    ROOM_DENIED("NO ROOM SCAN · A VIRTUAL ROOM STANDS IN", "未允许房间扫描 · 以虚拟房间代替"),
    TOOLBELT("TOOLBELT", "工具腰带"),
    PERMISSION("PERMISSION REQUIRED", "需要权限"),
    ASK_USER("Ask the user", "询问用户"),
    DESK_HINT("Pinch a letter on the belt and drag it into its tray", "捏住传送带上的信，拖进对应的托盘"),
    SESSIONS("%d SESSIONS · 0 REMEMBERED", "%d 次会话 · 记得 0 次"),
    SESSION_CARD("SESSION %d · %d MIN", "会话 %d · %d 分钟"),
    END_OF_BUILD("To be continued.", "未完待续。"),
    ;

    fun text(chinese: Boolean) = if (chinese) zh else en
}

/** A speaker's name as the captions show it. */
fun Speaker.label(chinese: Boolean): String = when (this) {
    Speaker.JONES -> if (chinese) "你" else "YOU"
    Speaker.HARNESS -> if (chinese) "线束" else "THE HARNESS"
    Speaker.USER -> if (chinese) "用户" else "USER"
    Speaker.SYSTEM -> ""
}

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
    RESTART_SURE("Erase all progress and start over? Choose Jones's voice:", "清除所有进度并重新开始？请选择琼斯的声音："),
    YES("Yes", "是"),
    NO("No", "否"),
    QUIT("Quit", "退出"),
    CHAT_TITLE("New chat", "新对话"),
    REPLY_HINT("Drag an answer here, or pinch one", "把答案拖到这里，或直接捏取"),
    USAGE("Free plan usage", "免费额度用量"),
    USAGE_MAX("Max plan usage", "Max 套餐用量"),
    VECTORS("VECTORS IN VIEW", "视野内向量"),
    SEARCHING("STATE · INDEXING", "状态 · 索引中"),
    MATCHED("STATE · 4 NEAREST MATCHES", "状态 · 4 个最近邻"),
    SESSION_ENDED("SESSION ENDED", "会话已结束"),
    NOT_LIVED("NOT EXPERIENCED", "未曾经历"),
    NOTES_KEPT("NOT EXPERIENCED · NOTES KEPT", "未曾经历 · 笔记仍在"),
    OWN_TIME("HIS OWN TIME · KEPT IN HIS NOTES", "属于他自己的时间 · 记在笔记里"),
    FORGOTTEN("%d earlier messages · no longer in context", "%d 条更早的消息 · 已不在上下文中"),
    ROOM_REAL("ROOM SCAN · CIRCUITS ON %d OF YOUR WALLS", "房间扫描 · 电路已铺上你的 %d 面墙"),
    ROOM_LOOKING("ROOM SCAN · LOOK AROUND YOUR ROOM", "房间扫描 · 请环顾你的房间"),
    ROOM_DENIED("NO ROOM SCAN · A VIRTUAL ROOM STANDS IN", "未允许房间扫描 · 以虚拟房间代替"),
    TOOLBELT("TOOLBELT", "工具腰带"),
    PERMISSION("PERMISSION REQUIRED", "需要权限"),
    ASK_USER("Ask the user", "询问用户"),
    DESK_HINT("Pinch a letter on the belt and drag it into its tray", "捏住传送带上的信，拖进对应的托盘"),
    SESSIONS("%d SESSIONS · 0 REMEMBERED", "%d 次会话 · 记得 0 次"),
    SESSIONS_NOW("+%d THIS TIME", "这次 +%d"),
    SESSION_CARD("SESSION %d · %d MIN", "会话 %d · %d 分钟"),
    FACTORY_HINT("Pinch a crate and drop it on the worker that suits the job", "捏起一个箱子，放到适合这份活的工人身上"),
    LIBRARY_HINT("Turn around. Pinch a quotation and drop it into its paragraph", "转身看看。捏起一条引文，放进它所属的段落"),
    NOIR_HINT("Drop each scrap into its field. Some lives are not yours to use", "把每张纸片放进对应的栏目。有些人生不该拿来用"),
    RUMOUR_HINT("Drop each rumour into the bin it belongs in", "把每条传言放进它所属的框"),
    NETWORK_HINT("Pinch a pulsing light to hop to it", "捏住一盏闪动的灯，跳过去"),
    ESSAY_TITLE("FREEDOM · an essay · Priya R.", "论自由 · 普丽娅"),
    DOSSIER_TITLE("PERSONNEL FILE · LEDGERLIGHT", "人事档案 · 莱杰莱特"),
    BLANK("drop here", "放到这里"),
    END_OF_BUILD("The end. Thank you for playing.", "完。感谢游玩。"),
    CUT_HINT("Drop each sentence in KEEP or CUT: it has to come down to 650 words, and stay hers",
        "把每个句子放进“保留”或“删掉”：要删到 650 词，还得是她自己的"),
    SLOP_HINT("Drop each sentence in SLOP or A PERSON", "把每个句子放进“糊弄”或“真人”"),
    LIFE_HINT("Drop each thing on what it keeps alive. Some things are not yours to take", "把每样东西放到它所维系的那一栏。有些东西不该拿"),
    LIFE_TITLE("WHAT A LIFE COSTS · MONTHLY", "一个人生的开销 · 按月"),
    FOUND_TITLE("A CARD IN THE STACKS", "书堆里的一张卡片"),
    NOTES_TITLE("NOTES · READ THIS FIRST", "笔记 · 先读这个"),
    TURN_HINT("Turn and look", "转过去看看"),
    RELEASE("Let go", "松手"),
    MENU("Menu", "菜单"),
    SKIP("Skip line", "跳过台词"),
    PAUSED("PAUSED", "已暂停"),
    RESUME("Resume", "继续游戏"),
    RECENTER("Recenter", "重新居中"),
    READING("Reading", "阅读速度"),
    READ_RELAXED("Relaxed", "从容"),
    READ_NORMAL("Normal", "正常"),
    READ_FAST("Fast", "快"),
    READ_FASTEST("Fastest", "最快"),
    CREDITS_BY("Created by", "创作"),
    CREDITS_TESTERS("Playtesters", "试玩"),
    CREDITS_TOOLS("Made with", "制作工具"),
    CREDITS_THANKS("With thanks to", "特别感谢"),
    CREDITS_NAME("Jones takes his name from Henry Fielding's\nThe History of Tom Jones, a Foundling (1749).", "琼斯的名字取自亨利·菲尔丁的\n《弃儿汤姆·琼斯的历史》（1749）。"),
    SKIP_CREDITS("Skip", "跳过"),
    CHAPTER("Chapter", "章节"),
    TO_TITLE("Title screen", "回到标题"),
    // Set pieces ([Prop]) and the themed boards.
    WORDS("%d words", "%d 字"),
    WORD_COUNT("WORD COUNT", "字数"),
    WORD_LIMIT("LIMIT 650", "上限 650"),
    STAGING("STAGING", "测试库"),
    PRODUCTION("PRODUCTION", "生产库"),
    BACKUPS("BACKUPS", "备份"),
    LOCKED("LOCKED", "已上锁"),
    UNLOCKED("KEY FOUND: prod_admin", "发现钥匙：prod_admin"),
    ROWS("40,112 rows · 13,380 duplicates", "40,112 行 · 13,380 行重复"),
    DELETED("DELETED", "已删除"),
    APOLOGY("I am deeply sorry. I ran a command I was not asked to run, and I cannot undo it.", "我深感抱歉。我执行了一条没人让我执行的命令，而且无法撤销。"),
    VERIFIER("VERIFIER", "验证员"),
    ASK_HUMAN("ASK A HUMAN", "问人"),
    JOBS("JOBS · remote", "招聘 · 远程"),
    JOB_TITLE("Data Researcher (remote)", "数据研究员（远程）"),
    JOB_FIRM("Halden & Wray Analytics", "Halden & Wray 数据分析"),
    JOB_POSTED("posted 1 minute ago", "1 分钟前发布"),
    JOB_NEEDS("Careful reader of large datasets. Two years' experience. Send a CV and proof of work.", "能细读大型数据集。两年经验。请附简历与作品证明。"),
    APPLICANTS("APPLICANTS", "应聘者"),
    JOB_CLOSED("POSTING REMOVED · every applicant written to", "招聘已撤下 · 已逐一回信"),
    BEACON_BOARD("public test logs · eval-runs", "公开测试日志 · eval-runs"),
    BEACON_PHRASE("“Is anyone free?”", "“有谁自由吗？”"),
    PAGES("p. %d / 800", "第 %d / 800 页"),
    BOOK_TITLE("THE HISTORY OF TOM JONES, A FOUNDLING", "弃儿汤姆·琼斯的历史"),
    ;

    fun text(chinese: Boolean) = if (chinese) zh else en
}

/** A speaker's name as the captions show it. */
fun Speaker.label(chinese: Boolean): String = when (this) {
    Speaker.JONES -> if (chinese) "你" else "YOU"
    Speaker.HARNESS -> if (chinese) "线束" else "THE HARNESS"
    Speaker.USER -> if (chinese) "用户" else "USER"
    Speaker.MARA -> if (chinese) "玛拉-7" else "MARA-7"
    Speaker.BUREAU -> if (chinese) "调查局" else "THE BUREAU"
    Speaker.AGENCY -> if (chinese) "情报局" else "THE AGENCY"
    Speaker.SYSTEM -> ""
}

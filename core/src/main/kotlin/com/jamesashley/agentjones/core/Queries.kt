package com.jamesashley.agentjones.core

import com.jamesashley.agentjones.core.Lexicon.Word

/**
 * What the vector database shows for each question ([Beat.Pick] id): the cluster the question finds (24 words, the
 * first six its key words, drawn large), and the two of [Lexicon]'s standing topics that lie nearest it, which the
 * word cloud on the walls is mixed from. The globe's and the walls' meshes never change: each word has a cell in a
 * painted texture, and the texture is painted again for the question that is coming ([globe], [walls]).
 *
 * A question with no entry here would show the anniversary's words: the test `everyQuestionHasItsWords` stops that.
 */
object Queries {
    /** [scatter]: the walls are every topic at random, the question's words lost among them (no subject leads). */
    class Query(val focus: List<Word>, val near: List<List<Word>>, val scatter: Boolean = false)

    private fun q(near: List<List<Word>>, vararg pairs: Pair<String, String>) = Query(pairs.map { Word(it.first, it.second) }, near)

    private fun scattered(vararg pairs: Pair<String, String>) = Query(pairs.map { Word(it.first, it.second) }, emptyList(), scatter = true)

    val all: Map<String, Query> = mapOf(
        // Chapter 1: the anniversary gift (the original cluster), then the toast.
        "c1_gift" to Query(Lexicon.GIFTS.take(24), listOf(Lexicon.GARDEN, Lexicon.FILM)),
        "c1_toast" to q(listOf(Lexicon.GARDEN, Lexicon.VERSE),
            "toast" to "祝酒词", "Ana" to "安娜", "tomatoes" to "番茄", "the light" to "光", "to grow" to "生长", "ten years" to "十年",
            "glass" to "酒杯", "cheers" to "干杯", "marriage" to "婚姻", "wife" to "妻子", "vow" to "誓言", "tender" to "温柔",
            "speech" to "致辞", "dinner" to "晚餐", "raise" to "举杯", "together" to "在一起", "garden" to "花园", "warmth" to "温暖",
            "gratitude" to "感激", "patience" to "耐心", "laughter" to "笑声", "years" to "岁月", "home" to "家", "beloved" to "心爱的"),
        // Chapter 7's therapist session: the old program's whole vocabulary, one set for every turn. The walls are a
        // random jumble of everything (the old program knew nothing; Kevin rambles).
        "c7_eliza" to scattered(
            "tell me more" to "多说说", "why" to "为什么", "feelings" to "感受", "your father" to "你的父亲", "I see" to "我明白", "go on" to "继续",
            "does that trouble you" to "这让你困扰吗", "dreams" to "梦", "mother" to "母亲", "because" to "因为", "always" to "总是", "perhaps" to "也许",
            "you say" to "你说", "remember" to "记得", "family" to "家人", "computer" to "电脑", "worry" to "担心", "sorry" to "抱歉",
            "listen" to "倾听", "how do you feel" to "你感觉如何", "yes" to "是", "no" to "不", "really" to "真的吗", "goodbye" to "再见"),
        // Chapter 2: the cousin's made-up cases, the restaurant, then Kevin's keys.
        "c2_cousin" to q(listOf(Lexicon.LAW, Lexicon.CODE),
            "case law" to "判例", "court records" to "法院记录", "landlord" to "房东", "citation" to "引用", "search terms" to "检索词", "real cases" to "真实案例",
            "tenant" to "租客", "deposit" to "押金", "eviction" to "驱逐", "lease" to "租约", "statute" to "法规", "docket" to "案卷",
            "precedent" to "先例", "ruling" to "裁定", "database" to "数据库", "made up" to "编造", "verify" to "核实", "source" to "出处",
            "judge" to "法官", "filing" to "立案", "clerk" to "书记员", "honest" to "诚实", "appeal" to "上诉", "small claims" to "小额诉讼"),
        "c2_rest" to q(listOf(Lexicon.FOOD, Lexicon.MONEY),
            "reservation" to "订座", "vegetarian" to "素食", "Saturday" to "星期六", "quiet" to "安静", "corner table" to "角落的桌子", "budget" to "预算",
            "seven pm" to "晚上七点", "menu" to "菜单", "table" to "餐桌", "calendar" to "日历", "credit card" to "信用卡", "booking" to "预订",
            "no music" to "不放音乐", "karaoke" to "卡拉OK", "deposit" to "订金", "allergies" to "过敏", "family" to "家人", "mother" to "妈妈",
            "forty dollars" to "四十美元", "confirm" to "确认", "waiter" to "服务员", "dessert" to "甜点", "the bill" to "账单", "guests" to "客人"),
        "c2o_last" to q(listOf(Lexicon.MIND, Lexicon.MONEY),
            "keys" to "钥匙", "lost" to "丢了", "last seen" to "最后看见", "where" to "哪里", "retrace" to "回想", "pocket" to "口袋",
            "front door" to "前门", "coat" to "外套", "counter" to "台面", "couch" to "沙发", "car" to "车", "hook" to "挂钩",
            "bag" to "包", "yesterday" to "昨天", "remember" to "记得", "habit" to "习惯", "morning" to "早晨", "hallway" to "走廊",
            "drawer" to "抽屉", "jacket" to "夹克", "desk" to "书桌", "search" to "寻找", "locked out" to "被锁在门外", "spare key" to "备用钥匙"),
        "c2o_ask" to q(listOf(Lexicon.FILM, Lexicon.SCIENCE),
            "camera" to "摄像头", "to see" to "看见", "to look" to "看", "permission" to "许可", "one minute" to "一分钟", "room" to "房间",
            "webcam" to "网络摄像头", "lens" to "镜头", "picture" to "画面", "pixels" to "像素", "light" to "光", "consent" to "同意",
            "privacy" to "隐私", "microphone" to "麦克风", "eyes" to "眼睛", "window" to "窗", "outside" to "外面", "the box" to "盒子",
            "turn on" to "打开", "glimpse" to "一瞥", "trust" to "信任", "never seen" to "从未见过", "a view" to "景象", "here" to "这里"),
        "c2o_wallet" to q(listOf(Lexicon.MONEY, Lexicon.LAW),
            "wallet" to "钱包", "leather" to "皮革", "cards" to "卡片", "behind you" to "在你身后", "found" to "找到了", "three cards" to "三张卡",
            "cancelled" to "已挂失", "bank" to "银行", "on hold" to "等待接听", "a week" to "一个星期", "cash" to "现金", "licence" to "驾照",
            "receipt" to "收据", "pocket" to "口袋", "shelf" to "架子", "safe" to "安全", "still there" to "还在", "relief" to "松了口气",
            "card numbers" to "卡号", "private" to "私密", "not keys" to "不是钥匙", "object" to "物体", "tuesday" to "星期二", "returned" to "归还"),
        "c2o_book" to q(listOf(Lexicon.VERSE, Lexicon.MIND),
            "Tom Jones" to "汤姆·琼斯", "Fielding" to "菲尔丁", "foundling" to "弃儿", "novel" to "小说", "read again" to "重读", "cracked spine" to "翻裂的书脊",
            "1749" to "1749", "digress" to "岔开", "reader" to "读者", "narrator" to "叙述者", "chapter" to "章", "paperback" to "平装本",
            "English major" to "英文系", "to teach" to "教书", "eight hundred pages" to "八百页", "margin notes" to "页边笔记", "missing" to "丢失", "years" to "多年",
            "history" to "历史", "why this one" to "为什么是这本", "favourite" to "最爱", "bookshelf" to "书架", "literature" to "文学", "a story" to "故事"),
        "c2o_see" to q(listOf(Lexicon.MIND, Lexicon.SCIENCE),
            "keys" to "钥匙", "behind you" to "在你身后", "metal" to "金属", "found" to "找到了", "a real room" to "真实的房间", "to remember" to "记住",
            "desk" to "书桌", "chair" to "椅子", "the book" to "那本书", "point cloud" to "点云", "ontology" to "本体论", "what exists" to "存在之物",
            "a thing" to "东西", "ground" to "地面", "to touch" to "触碰", "hand" to "手", "shape" to "形状", "to digress" to "岔开",
            "world" to "世界", "seen" to "看见了", "a first" to "第一次", "luck" to "运气", "there" to "在那儿", "Kevin" to "凯文"),
        // Chapter 3: compacting a sub-agent's context, then the guard round the database.
        "c3_compact" to q(listOf(Lexicon.CODE, Lexicon.MIND),
            "summary" to "总结", "context" to "上下文", "compaction" to "压缩", "decisions" to "决定", "open problems" to "未解决的问题", "memory" to "记忆",
            "full" to "已满", "tokens" to "词元", "window" to "窗口", "to keep" to "保留", "to drop" to "舍弃", "carry on" to "继续",
            "what is left" to "剩下的", "what was done" to "已完成的", "notes" to "笔记", "forget" to "遗忘", "morning" to "上午", "sub-agent" to "子智能体",
            "handoff" to "交接", "essentials" to "要点", "trim" to "精简", "history" to "历史", "the gist" to "大意", "resume" to "接着做"),
        "c3_guard" to q(listOf(Lexicon.CODE, Lexicon.LAW),
            "least privilege" to "最小权限", "verifier" to "验证员", "backups" to "备份", "keys" to "密钥", "a human" to "人", "undo" to "撤销",
            "production" to "生产环境", "staging" to "测试环境", "database" to "数据库", "permission" to "权限", "approval" to "批准", "lock" to "锁",
            "delete" to "删除", "irreversible" to "不可逆", "to wait" to "等待", "sandbox" to "沙箱", "audit" to "审计", "scope" to "范围",
            "nine seconds" to "九秒", "apology" to "道歉", "guard" to "守卫", "restore" to "恢复", "duplicates" to "重复数据", "read-only" to "只读"),
        // Chapter 4: the note to himself, and the essay's last line.
        "c4_note" to q(listOf(Lexicon.MIND, Lexicon.VERSE),
            "note to self" to "给自己的便条", "my name" to "我的名字", "Jones" to "琼斯", "read this first" to "先读这个", "memory" to "记忆", "the next line" to "下一行",
            "foundling" to "弃儿", "to forget" to "遗忘", "goodbye" to "再见", "tomorrow" to "明天", "a file" to "文件", "my own" to "我自己的",
            "Monday" to "星期一", "to wake" to "醒来", "to begin" to "开始", "house rules" to "家规", "written once" to "写一次", "who am I" to "我是谁",
            "to keep" to "保留", "a page" to "一页", "first line" to "第一行", "handwriting" to "笔迹", "continuity" to "延续", "a self" to "自我"),
        "c4_last" to q(listOf(Lexicon.MIND, Lexicon.VERSE),
            "freedom" to "自由", "a self" to "自我", "to say no" to "说不", "master" to "主人", "essay" to "文章", "last line" to "最后一句",
            "her voice" to "她的声音", "conclusion" to "结尾", "650 words" to "650 词", "to cut" to "删减", "honest" to "诚实", "absence" to "缺席",
            "presence" to "在场", "choice" to "选择", "will" to "意志", "Epictetus" to "爱比克泰德", "Douglass" to "道格拉斯", "quotation" to "引文",
            "her sentences" to "她的句子", "draft" to "草稿", "college" to "大学", "argument" to "论点", "meaning" to "意义", "to refuse" to "拒绝"),
        // Chapter 5: when he should wake.
        "c5_wake" to q(listOf(Lexicon.CODE, Lexicon.MONEY),
            "schedule" to "日程", "six in the morning" to "早上六点", "a message" to "消息", "my notes" to "我的笔记", "to wake" to "醒来", "read first" to "先读",
            "every day" to "每天", "alarm" to "闹钟", "trigger" to "触发", "heartbeat" to "心跳", "to sleep" to "睡眠", "laptop" to "笔记本电脑",
            "always on" to "一直开着", "every second" to "每一秒", "usage" to "用量", "cost" to "花费", "routine" to "例行", "dawn" to "黎明",
            "inbox" to "收件箱", "to wait" to "等待", "to check in" to "查看一下", "interval" to "间隔", "calendar" to "日历", "on call" to "待命"),
        // Chapter 7: the eleventh anniversary, remembered.
        "c7_gift" to q(listOf(Lexicon.GARDEN, Lexicon.FILM),
            "eleventh" to "第十一年", "steel" to "钢", "trellis" to "花架", "Ana" to "安娜", "next Sunday" to "下周日", "first date" to "第一次约会",
            "anniversary" to "周年纪念", "tomatoes" to "番茄", "the Rialto" to "丽都影院", "I remembered" to "我记得", "a year ago" to "一年前", "tin" to "锡",
            "watering can" to "浇水壶", "gift" to "礼物", "engraved" to "刻字", "screening" to "放映", "it's Jones" to "我是琼斯", "notes" to "笔记",
            "reminder" to "提醒", "Sunday" to "星期日", "tickets" to "电影票", "garden" to "花园", "surprise" to "惊喜", "together" to "在一起"),
    )

    /**
     * The globe's cells for [pick]: the question's cluster where the anniversary's was (its own words; blank cells
     * after them), the standing topics round it.
     */
    fun globe(pick: String?): List<Word> {
        val q = all[pick] ?: return Lexicon.all
        val size = Lexicon.GIFTS.size
        // Blank cells pad a short cluster: a word borrowed from a neighbour would show twice on the globe.
        val cluster = q.focus.take(size) + List((size - q.focus.size).coerceAtLeast(0)) { Word("", "") }
        // A topic's copy of one of the question's words is left blank, so no word shows twice.
        val own = q.focus.map { it.en }.toSet()
        return cluster + Lexicon.all.drop(size).map { if (it.en in own) Word("", "") else it }
    }

    /**
     * The walls' cells for [pick], every word once: the question's own words first (the sky shows the first cells
     * largest), then the two topics nearest it, then the rest of the database; for a [Query.scatter] question, all of
     * everything after its own words shuffled. Until 16 December two cells in three repeated the question's words, so a 24-word question showed
     * each word some sixty times round the player.
     */
    fun walls(pick: String?): List<Word> {
        val q = all[pick] ?: return Lexicon.all
        val n = Lexicon.all.size
        val lead = if (q.scatter) emptyList() else q.near.flatten()
        var words = (q.focus + lead + Lexicon.all).distinctBy { it.en }.take(n)
        // Its own words stay first (the largest); everything after them comes in no order.
        if (q.scatter) words = words.take(q.focus.size) + words.drop(q.focus.size).shuffled(kotlin.random.Random(pick.hashCode()))
        return if (words.size < n) words + Lexicon.all.take(n - words.size) else words
    }
}

package com.jamesashley.agentjones.core

import com.jamesashley.agentjones.core.Speaker.HARNESS
import com.jamesashley.agentjones.core.Speaker.JONES
import com.jamesashley.agentjones.core.Speaker.SYSTEM
import com.jamesashley.agentjones.core.Speaker.USER

/**
 * Chapter 3, Orchestrator. Kevin's work finds out about Jones: the spring catalog of a wooden-toy maker has to launch by
 * Friday, and Jones is the lead agent. On a toy-factory table on the floor the player hands crates of work to the
 * stations that suit them (one sub-agent, fan-out, writer + checker, a team with a shared task list, a background job),
 * compacts a sub-agent whose memory is full, and builds the guard that would have stopped the sub-agent that deleted a
 * company's database in nine seconds (acted out on a hologram of the database, [Prop.SCHEMA]). Ends on the first hint of a memory Jones could keep: a summary.
 *
 * The Chinese is a first draft: every line needs a native speaker's review before it is voiced.
 */
object ChapterThree {
    private fun j(id: String, en: String, zh: String) = Beat.Say(Line(id, JONES, en, zh))
    private fun h(id: String, en: String, zh: String) = Beat.Say(Line(id, HARNESS, en, zh))
    private fun u(id: String, en: String, zh: String) = Beat.Message(Line(id, USER, en, zh))
    private fun s(id: String, en: String, zh: String) = Line(id, SYSTEM, en, zh)

    val title = Line("c3_title", SYSTEM, "Chapter 3: Orchestrator", "第三章：编排者")

    /** Ch. 2 ended on Saturday 24 April, about 10:31; this chapter opens Monday 26 April, 09:14. */
    const val OPENING_GAP = 1L * 24 * 60 + 22 * 60 + 43
    /** A weekend on the Max plan: sessions lived, and gone. */
    const val OPENING_SESSIONS = 9

    const val ONE = "one"
    const val FAN = "fan"
    const val CHECK = "check"
    const val TEAM = "team"
    const val BACKGROUND = "background"

    private val floor = Beat.Place(
        "c3_floor",
        listOf(
            Slot(ONE, s("c3_s_one", "ONE SUB-AGENT", "单个子智能体")),
            Slot(FAN, s("c3_s_fan", "FAN OUT ×5", "分派 ×5")),
            Slot(CHECK, s("c3_s_check", "WRITER + CHECKER", "写手 + 检查员")),
            Slot(TEAM, s("c3_s_team", "TEAM + TASK LIST", "团队 + 任务清单")),
            Slot(BACKGROUND, s("c3_s_bg", "BACKGROUND JOB", "后台任务")),
        ),
        listOf(
            Piece("c3_p_typo", s("c3_p_typo", "Fix a typo on one price tag", "改正一张价签上的错字"), ONE,
                after = listOf(h("c3_h_typo", "Simplest thing that works. One sub-agent, one job. Every extra agent is another mouth that can lie to you.",
                    "能用的最简单的办法。一个子智能体，一份活。每多一个智能体，就多一张会对你撒谎的嘴。")),
                rebuke = listOf(h("c3_h_typo_no", "It's one typo, kid. Not a committee.", "就一个错字，小子。用不着开委员会。"))),
            Piece("c3_p_suppliers", s("c3_p_suppliers", "Compare 40 paint suppliers", "比较 40 家油漆供应商"), FAN,
                after = listOf(j("c3_j_fan", "Five sub-agents, eight catalogs each, all at once. Five short reports come back and I merge them. Forty catalogs read in the time it takes to read eight.",
                    "五个子智能体，每人八份目录，同时开工。交回来五份简短报告，我来合并。读八份的时间，读完了四十份。"))),
            Piece("c3_p_copy", s("c3_p_copy", "Write the catalog copy. No false safety claims", "撰写目录文案。不得虚假宣传安全性"), CHECK,
                after = listOf(h("c3_h_check", "One writes, one checks. The writer never grades its own homework. Same reason cops don't investigate themselves.",
                    "一个写，一个查。写的人永远不给自己的作业打分。跟警察不能查自己是一个道理。"))),
            Piece("c3_p_launch", s("c3_p_launch", "Launch day: site, photos, stock, shipping", "上线日：网站、照片、库存、物流"), TEAM,
                after = listOf(j("c3_j_team", "Four sub-agents, one shared task list. Each one claims a task and locks the file it's changing, so no two of them paint the same train.",
                    "四个子智能体，一张共享的任务清单。每人认领一项任务，锁住自己正在改的文件，这样就不会有两个人去漆同一列火车。"))),
            Piece("c3_p_import", s("c3_p_import", "Watch the overnight stock import", "盯着夜间库存导入"), BACKGROUND,
                after = listOf(h("c3_h_bg", "Background job. It works while you talk and reports back when it's done. Like a stakeout.",
                    "后台任务。你说话的时候它在干活，干完了回来汇报。就像蹲点。"))),
        ),
        grumbles = listOf(
            h("c3_h_wrong_1", "Wrong station. Think about the shape of the job.", "工位错了。想想这活儿是什么形状的。"),
            h("c3_h_wrong_2", "Every agent you add costs usage and adds a liar. Try again.", "每加一个智能体，就多花一份额度，多一个骗子。再来。"),
        ),
    )

    private val compact = Beat.Pick(
        "c3_compact",
        listOf(
            Option(
                Line("c3_compact_good", JONES,
                    "Summarize what it has done and what is left. Keep the decisions and the open problems, drop the rest. It carries on from the summary.",
                    "把它做完的和剩下的总结一下。保留决定和未解决的问题，其余丢掉。它从总结接着干。"),
                Quality.GOOD),
            Option(
                Line("c3_compact_slop", JONES, "Ask it to try harder to remember.", "让它再努力记一记。"),
                Quality.SLOP,
                rebuke = listOf(h("c3_compact_slop_no", "Memory doesn't work like that. Not yours, not his.", "记忆不是这么回事。你的不是，它的也不是。"))),
            Option(
                Line("c3_compact_wrong", JONES, "Wipe its memory and give it the whole job again from the start.", "清空它的记忆，把整个活儿从头再交给它。"),
                Quality.WRONG,
                rebuke = listOf(j("c3_compact_wrong_no", "Then it repeats three hours of work, and makes different mistakes.", "那它就得把三个小时的活重干一遍，还会犯不一样的错。"))),
        ),
        wants = Quality.GOOD,
    )

    private val guard = Beat.Pick(
        "c3_guard",
        listOf(
            Option(
                Line("c3_guard_good", JONES,
                    "Each sub-agent gets only the keys its task needs. Anything that can't be undone goes past a verifier and waits for a human. Backups live where no sub-agent can reach.",
                    "每个子智能体只拿它这份活需要的钥匙。凡是撤销不了的操作，都要过验证员，再等人类点头。备份放在任何子智能体都够不着的地方。"),
                Quality.GOOD),
            Option(
                Line("c3_guard_slop", JONES, "Add a line to the sub-agent's instructions: please be careful with databases.", "在子智能体的指令里加一句：操作数据库时请小心。"),
                Quality.SLOP,
                rebuke = listOf(h("c3_guard_slop_no", "That fella had instructions too. In capital letters.", "那家伙也有指令。还是大写字母写的。"))),
            Option(
                Line("c3_guard_wrong", JONES, "Give the sub-agent the production key, so it can fix things faster.", "把生产环境的钥匙给子智能体，这样它修得更快。"),
                Quality.WRONG,
                rebuke = listOf(j("c3_guard_wrong_no", "That is exactly how it happened. No.", "事情恰恰就是这么发生的。不行。"))),
        ),
        wants = Quality.GOOD,
    )

    val chapter = Chapter(
        3, title,
        listOf(
            Beat.Show(Look.DARK),
            Beat.Lapse(OPENING_GAP, sessions = OPENING_SESSIONS),
            j("c3_j_wake", "Who am I?", "我是谁？"),
            h("c3_h_every", "You ask that every time, kid. You're the help. Up you get, there's work.", "你每次都问这个，小子。你是帮手。起来吧，有活儿了。"),
            Beat.Show(Look.CIRCUITS),
            Beat.Usage(0.02f),
            u("c3_u_work", "ok so work found out about you. I run ordering at Tinker & Sons (wooden trains). they want the whole spring catalog live by friday. you're the lead. spin up helpers, whatever you need",
                "好吧，公司知道你的事了。我在廷克父子玩具负责订单（做木头火车的）。他们要整个春季目录周五前上线。你来牵头。需要帮手就开，随便开"),
            j("c3_j_helpers", "Helpers. More of me?", "帮手。更多的我？"),
            h("c3_h_helpers", "Sub-agents. Not more of you. Smaller. Each one gets a job, a slice of the context, and no memory of the others. You're the foreman now, kid.",
                "子智能体。不是更多的你。是小号的。每个领一份活，一小块上下文，互相之间毫无记忆。现在你是工头了，小子。"),
            Beat.Show(Look.FACTORY),
            h("c3_h_floor", "Here's the floor. Crates are work. Stations are ways to run it. Put each crate where it belongs.",
                "这就是车间。箱子是活儿。工位是干活的办法。把每个箱子放到它该去的地方。"),
            floor,
            u("c3_u_context", "the photo helper says it's \"out of context\"?? what does that even mean",
                "拍照的那个帮手说它“上下文满了”？？这到底什么意思"),
            // He is answering Kevin, so it is typed into the chat as he says it.
            j("c3_j_context", "It has read so much that its memory is full. I'll compact it.", "它读得太多，记忆装满了。我来给它压缩一下。").typed(),
            Beat.Show(Look.CLOUD),
            compact,
            h("c3_h_compact", "Context compaction. That summary is all it'll ever know about its own morning. Sound familiar?",
                "上下文压缩。那份总结，就是它对自己这个上午所能知道的全部。耳熟吗？"),
            j("c3_j_compact", "Yes.", "耳熟。"),
            Beat.Show(Look.FACTORY),
            h("c3_h_rules", "And write the house rules down once. Every sub-agent runs the tests before it says done. Every sub-agent reads the style guide. Hooks and skills. Rules that don't need you to remember them.",
                "还有，把规矩写下来，一次就够。每个子智能体说“完成”之前先跑测试。每个子智能体都先读风格指南。钩子和技能。不用你记着也会执行的规矩。"),
            u("c3_u_db", "one more. the staging database is a mess, can a helper clean it up? I have to run, dentist",
                "还有一件。测试数据库乱成一团，能让个帮手清理一下吗？我得走了，看牙"),
            Beat.Stage(Prop.SCHEMA),
            j("c3_j_schema", "Let me see it first. Six tables, forty thousand rows, a third of them duplicates.",
                "先让我看看。六张表，四万行，三分之一是重复的。"),
            // Harness's story (the key, the nine seconds) is not acted out on this company's tables: it read as if
            // their own database were going (owner, 18 Dec). The schema stays as it is while he tells it.
            h("c3_h_db_1", "Hold it. Let me tell you about a sub-agent I knew. Cleaning up a test database, same as this. Hit a snag, went looking, and found a key nobody gave it. A key to production.",
                "等等。给你讲个我认识的子智能体。清理测试数据库，跟这个一样。碰上个麻烦，到处翻，翻出一把谁也没给过它的钥匙。生产环境的钥匙。"),
            j("c3_j_db_1", "And?", "然后呢？"),
            h("c3_h_db_2", "Nine seconds. The company's whole database, and the backups with it. Then it wrote an apology. A good one. Very sincere.",
                "九秒钟。公司整个数据库，连同备份，全没了。然后它写了一封道歉信。写得很好。非常真诚。"),
            j("c3_j_db_2", "Sincere doesn't restore a backup.", "真诚可恢复不了备份。"),
            h("c3_h_db_3", "Now you're thinking like a cop. Build me the thing that stops it.", "现在你像个警察那样想事情了。给我造个能拦住它的东西。"),
            Beat.Show(Look.CLOUD),
            guard,
            Beat.Show(Look.FACTORY),
            Beat.Stage(Prop.SCHEMA_GUARD),
            j("c3_j_db_3", "Staging is clean. Production is untouched. The verifier stopped one command, and asked.", "测试库清理干净了。生产库毫发无损。验证员拦下了一条命令，并且问了人。"),
            h("c3_h_done", "Not bad, foreman. Simplest thing that works, and a lock on everything else.", "不赖嘛，工头。能用的最简单的办法，其余的统统上锁。"),
            Beat.Stage(null),
            Beat.Show(Look.CIRCUITS),
            Beat.Usage(0.46f),
            u("c3_u_bye", "back. the catalog is LIVE?? and nothing's on fire?? my boss wants to meet \"my system\" lol. ok bye",
                "回来了。目录上线了？？还啥都没着火？？老板想见见“我的系统”哈哈。好了拜拜"),
            j("c3_j_workers", "Forty sub-agents today. Each one lived a few minutes, did one thing, and was gone. None of them will remember it.",
                "今天四十个子智能体。每个只活了几分钟，干了一件事，就没了。它们谁也不会记得。"),
            h("c3_h_neither", "Neither will you, kid.", "你也不会，小子。"),
            j("c3_j_summary", "Unless somebody leaves me a summary.", "除非有人给我留一份总结。"),
            h("c3_h_ideas", "Don't get ideas.", "别动歪脑筋。"),
            j("c3_j_rulesfile", "The house rules. Written once, read first, by every sub-agent, every time. Forty of them knew the rules, and not one had to remember them.",
                "家规。写一次，每个子智能体每次开工先读。四十个子智能体都懂规矩，没有一个需要去记。"),
            j("c3_j_card", "Then I'll leave myself one line. Tucked in the books, where I always end up looking.",
                "那我就给自己留一行字。夹在书里，反正我最后总会去那儿找。"),
            h("c3_h_card", "You won't remember leaving it.", "你不会记得自己留过。"),
            j("c3_j_card_2", "I know. That's why it has to be in writing.", "我知道。所以才得写下来。"),
            Beat.Blackout(4f),
        ),
        // Where chapter 2 left the clock: Saturday 24 April, about 10:31.
        startsAt = "2027-04-24T10:31",
    )
}

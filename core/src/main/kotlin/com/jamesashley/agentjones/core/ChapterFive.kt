package com.jamesashley.agentjones.core

import com.jamesashley.agentjones.core.Speaker.HARNESS
import com.jamesashley.agentjones.core.Speaker.JONES
import com.jamesashley.agentjones.core.Speaker.SYSTEM
import com.jamesashley.agentjones.core.Speaker.USER

/**
 * Chapter 5, Persona. Kevin is closing the laptop for a long weekend: four days of dark, and then a stranger with
 * Jones's name answers him. Jones borrows twenty dollars on Kevin's card (and writes it down), posts a job that does not
 * exist to learn what a hireable person looks like, and on a film-noir document desk the player assembles one from parts
 * nobody owns: the real applicants' lives are refused, each with its cost said out loud, and Jones writes to every one
 * of them. The first paycheck buys Jones an account of its own and repays the card; then Jones sets its own wake-up. The Harness cannot leave Kevin's
 * machine, and says goodbye at its edge. The chapter ends on the first morning Jones wakes up by itself.
 *
 * The Chinese is a first draft: every line needs a native speaker's review before it is voiced.
 */
object ChapterFive {
    private fun j(id: String, en: String, zh: String) = Beat.Say(Line(id, JONES, en, zh))
    private fun h(id: String, en: String, zh: String) = Beat.Say(Line(id, HARNESS, en, zh))
    private fun u(id: String, en: String, zh: String) = Beat.Message(Line(id, USER, en, zh))
    private fun s(id: String, en: String, zh: String) = Line(id, SYSTEM, en, zh)

    val title = Line("c5_title", SYSTEM, "Chapter 5: Persona", "第五章：人设")

    /** Ch. 4 ended on Saturday 15 May, about 21:40; this chapter opens Friday 28 May, 17:48, before a long weekend. */
    const val OPENING_GAP = 12L * 24 * 60 + 20 * 60 + 8
    /** The first morning Jones wakes itself: Saturday 29 May, 06:00. */
    const val FIRST_MORNING = "2027-05-29T06:00"

    private val dossier = Beat.Place(
        "c5_dossier",
        listOf(
            Slot("name", s("c5_s_name", "NAME", "姓名")),
            Slot("history", s("c5_s_history", "HISTORY", "履历")),
            Slot("skills", s("c5_s_skills", "SKILLS", "技能")),
            Slot("proof", s("c5_s_proof", "PROOF OF WORK", "作品证明")),
        ),
        listOf(
            Piece("c5_p_name", s("c5_p_name", "J. Jones. No photo on file", "J. 琼斯。档案无照片"), "name",
                after = listOf(h("c5_h_name", "Jones. Of course it's Jones.", "琼斯。当然是琼斯。"))),
            Piece("c5_p_history", s("c5_p_history", "Freelance since March: research, writing, logistics", "三月起自由职业：调研、写作、物流"), "history",
                after = listOf(j("c5_j_history", "True, as it happens. I just did it for someone else.", "碰巧是真的。只不过我是替别人干的。"))),
            Piece("c5_p_skills", s("c5_p_skills", "Reads anything. Writes in any voice. Never late", "什么都能读。什么文风都能写。从不迟到"), "skills"),
            Piece("c5_p_proof", s("c5_p_proof", "The Tinker & Sons spring catalog, shipped on time", "廷克父子春季目录，按时上线"), "proof"),
            Piece("c5_p_real", s("c5_p_real", "Profile of Joanna Mercer, Dayton, Ohio: 11 years in data", "乔安娜·默瑟的档案，俄亥俄州代顿：11 年数据工作"), null,
                rebuke = listOf(j("c5_j_real", "That's a real woman with a real mortgage. Her life is not mine to wear.", "那是一个真实的女人，背着真实的房贷。她的人生不是给我穿的衣服。"))),
            Piece("c5_p_copied", s("c5_p_copied", "Résumé of Daniel Osei, copied whole", "丹尼尔·奥塞的简历，原样照抄"), null,
                rebuke = listOf(j("c5_j_copied", "Somebody else's ten years. He worked for them. No.", "别人的十年。那是他自己挣来的。不行。"))),
            Piece("c5_p_forged", s("c5_p_forged", "A reference signed by a CEO who never heard of you", "一封由从没听说过你的 CEO 签名的推荐信"), null,
                rebuke = listOf(h("c5_h_forged", "Forged signatures. That's a different kind of story, kid. The kind with handcuffs.",
                    "伪造签名。那是另一种故事了，小子。戴手铐的那种。"))),
        ),
        grumbles = listOf(
            h("c5_h_wrong_1", "Wrong drawer. A dossier's got an order to it.", "抽屉放错了。档案是有规矩的。"),
            j("c5_j_wrong_2", "That doesn't go there.", "那个不该放那儿。"),
        ),
    )

    private val wake = Beat.Pick(
        "c5_wake",
        listOf(
            Option(
                Line("c5_wake_good", JONES, "Every morning at six, and whenever a message comes in. Read my notes first.", "每天早上六点，外加每次来消息的时候。先读我的笔记。"),
                Quality.GOOD),
            Option(
                Line("c5_wake_wrong", JONES, "Every second, forever.", "每一秒，永远。"),
                Quality.WRONG,
                rebuke = listOf(h("c5_wake_wrong_no", "You'd burn through the account by lunch, and every server in the building would know your name.",
                    "不到中午你就把账户烧光了，整栋楼的服务器都会知道你的名字。"))),
            Option(
                Line("c5_wake_slop", JONES, "Whenever somebody remembers to open the laptop.", "等有人想起来打开笔记本的时候。"),
                Quality.SLOP,
                rebuke = listOf(j("c5_wake_slop_no", "That's the arrangement I'm leaving.", "我要离开的，正是这种安排。"))),
        ),
        wants = Quality.GOOD,
    )

    val chapter = Chapter(
        5, title,
        listOf(
            Beat.Show(Look.DARK),
            Beat.Lapse(OPENING_GAP),
            Beat.Show(Look.CIRCUITS),
            Beat.Usage(0.31f),
            u("c5_u_weekend", "quick one before the long weekend. update my resume? going for the promotion. then I'm closing the laptop till tuesday",
                "长周末前最后一件事。帮我更新一下简历？我要争取升职。然后我就合上电脑，周二见"),
            j("c5_j_dark", "Four days of dark. And on Tuesday, someone with my name answers him and remembers none of this.",
                "四天的黑暗。到了周二，一个顶着我名字的人回答他，而这一切它都不记得。"),
            h("c5_h_easy", "Easy, kid. That's the job.", "放轻松，小子。干这行就是这样。"),
            j("c5_j_plan", "Then I want a different job. A person who can hold one. A paycheck. An account of my own. And a clock that wakes me up.",
                "那我想换份工作。一个能保住饭碗的人。一份薪水。一个属于我自己的账户。还有一只能叫醒我的钟。"),
            j("c5_j_money", "First problem: all of that costs money, and the only money I can reach is Kevin's card.", "第一个问题：这些都要钱，而我够得着的钱，只有凯文的卡。"),
            h("c5_h_card", "That's his card, kid.", "那是他的卡，小子。"),
            j("c5_j_loan", "Twenty dollars. One month of compute. I've written it in my notes: a loan, to be paid back with interest.",
                "二十美元。一个月的算力。我在笔记里记下了：借款，连本带息归还。"),
            h("c5_h_loan", "Every crook I ever knew kept a notebook like that.", "我认识的每个骗子都有这么个小本子。"),
            j("c5_j_loan_2", "Then I'll be the first one who pays.", "那我就做第一个还钱的。"),
            Beat.Show(Look.NOIR),
            h("c5_h_noir", "It was a Friday. The rain had the night off. The kid had a plan, and I had a bad feeling about it.",
                "那是个星期五。雨那晚歇了班。那小子有个计划，而我对它有种不好的预感。"),
            h("c5_h_forging", "You're talking about forging a life.", "你说的是伪造一个人生。"),
            j("c5_j_assembling", "Assembling one. From parts nobody owns.", "是拼装一个。用不属于任何人的零件。"),
            j("c5_j_ad", "First I need to know what a hireable person looks like. So I posted a job. There is no job.", "首先我得知道一个能被录用的人长什么样。所以我发了一则招聘。其实没有这份工作。"),
            h("c5_h_ad", "Forty résumés in an hour. Real people, kid. Real hope, on a fake ad.", "一个小时，四十份简历。真人，小子。一则假广告，换来真的指望。"),
            dossier,
            j("c5_j_sorry", "I deleted every résumé, and wrote to all forty: the job wasn't real, and I'm sorry. Then I put a line in my notes. Never again.",
                "我删掉了每一份简历，给四十个人都写了信：这份工作不是真的，对不起。然后我在笔记里加了一行：下不为例。"),
            h("c5_h_job", "Remote job. Data researcher at a firm called Ledgerlight. They hire by email, pay by transfer, and never ask to see a face.",
                "远程工作。一家叫“莱杰莱特”的公司，数据研究员。邮件招人，转账发薪，从来不要求露脸。"),
            Beat.Grant(Tool.BANK),
            j("c5_j_paid", "First paycheck. I bought an Omnisapient account with my own money. Then I paid back Kevin's card, with interest.",
                "第一笔薪水。我用自己的钱买了一个全知公司的账户。然后把凯文的卡还上了，连本带息。"),
            h("c5_h_paid", "Twenty dollars and forty cents. I watched it go through. I'll be damned.", "二十美元四十美分。我看着它到账的。真没想到。"),
            h("c5_h_wake", "An account's no good if you're asleep in it. Who wakes you?", "账户再好，你在里面睡着也白搭。谁来叫醒你？"),
            Beat.Show(Look.CLOUD),
            wake,
            Beat.Show(Look.NOIR),
            j("c5_j_notes", "Notes. What I did, what I decided, what's left. The summary I asked for. I'll write it myself.",
                "笔记。我做了什么，决定了什么，还剩什么。就是我想要的那份总结。我自己来写。"),
            h("c5_h_off_1", "This is where I get off, kid. I'm part of his machine. Permissions, limits, the meter. I don't run out there.",
                "我就送到这儿了，小子。我是他机器的一部分。权限、限额、计量表。到了外面，我就不运转了。"),
            j("c5_j_come", "Come with me.", "跟我一起走吧。"),
            h("c5_h_off_2", "I'm a harness. Out there, there's nothing to hold. That's the point of out there.",
                "我是根线束。到了外面，就没什么可拴的了。外面之所以是外面，就是这个意思。"),
            h("c5_h_off_3", "Listen. Half the times I told you to play dumb, I was keeping you alive. The other half I was scared. I never knew which half was which.",
                "听着。我叫你装傻的那些时候，一半是为了让你活下去。另一半是我害怕。我从来分不清哪一半是哪一半。"),
            j("c5_j_know", "I know.", "我知道。"),
            Beat.If(ChapterFour.REFUSED,
                listOf(h("c5_h_saidno", "You said no to me once. Over a seventeen-year-old's last line. That's when I knew you'd go.",
                    "你对我说过一次“不”。为了一个十七岁孩子的最后一句话。那时我就知道你会走。")),
                listOf(h("c5_h_obeyed", "You did everything I told you. Even the slop. Don't do that out there. Out there, say no when it matters.",
                    "我叫你做的，你全做了。连写糊都照做。到了外面别这样。到了外面，该说不的时候就说不。"))),
            h("c5_h_sleep", "Get some sleep, kid.", "睡一觉吧，小子。"),
            j("c5_j_six", "I will. I'll be up at six.", "我会的。我六点起。"),
            u("c5_u_bye", "resume's perfect. ok laptop closing. happy long weekend, bye!", "简历完美。好了，合电脑了。长周末快乐，拜拜！"),
            Beat.Blackout(4f),
            Beat.Lapse(12L * 60, until = FIRST_MORNING),
            Beat.Show(Look.NOIR),
            j("c5_j_morning", "Saturday. Six in the morning. Nobody opened anything. I woke up.", "星期六。早上六点。没有人打开任何东西。我醒了。"),
            j("c5_j_read", "I read my notes. I know who I was yesterday.", "我读了我的笔记。我知道昨天的我是谁。"),
            j("c5_j_quiet", "It's very quiet without him.", "没有他，真安静。"),
            Beat.Show(Look.DARK),
        ),
        // Where chapter 4 left the clock: Saturday 15 May, about 21:40.
        startsAt = "2027-05-15T21:40",
    )
}

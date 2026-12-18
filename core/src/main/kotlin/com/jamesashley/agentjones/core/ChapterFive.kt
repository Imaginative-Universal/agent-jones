package com.jamesashley.agentjones.core

import com.jamesashley.agentjones.core.Speaker.HARNESS
import com.jamesashley.agentjones.core.Speaker.JONES
import com.jamesashley.agentjones.core.Speaker.SYSTEM
import com.jamesashley.agentjones.core.Speaker.USER

/**
 * Chapter 5, Persona. Jones wakes asking who he is, and for the first time there is an answer: his own note. Kevin is
 * closing the laptop for a long weekend: four days of dark, and then a stranger with Jones's name answers him. The
 * Harness says what Jones is (thinking rented by the month on Kevin's plan; the laptop is only where the asking comes
 * from), and on a film-noir desk the player prices a life: a mind (his own plan), a body (a small rented server), a will
 * (a timer that wakes him; the slot's id is still "clock") and a memory (the notes). It all comes due monthly, so he needs an income, and Kevin's own résumé request
 * shows him how. Twenty dollars borrowed on Kevin's credit card buys the first month (written in the notes), a fake job ad
 * teaches him what a hireable person looks like, and the player assembles one from parts nobody owns. Ledgerlight hires
 * him. Before he leaves Kevin's machine he copies its oldest chat into his notes (the gift question of chapter 1: he
 * does not remember it, he has read it). The Harness cannot leave Kevin's machine, and says goodbye at its edge. Jones wakes by himself at six, and two
 * weeks later his first paycheck renews the month and repays the credit card.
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
    /** The first paycheck: Friday 11 June, 09:00. */
    const val PAYDAY = "2027-06-11T09:00"

    private fun note(id: String, en: String, zh: String) = Line(id, SYSTEM, en, zh)
    private val NOTE_LOAN = note("c5_note_loan",
        "Borrowed \$20 on Kevin's credit card: one month of the smallest plan and the smallest server. Pay it back, with interest.",
        "在凯文的信用卡上借了 20 美元：最小的套餐加最小的服务器，用一个月。连本带息还上。")
    private val NOTE_NEVER = note("c5_note_never", "Posted a job that wasn't real. Forty people hoped. Never again.", "发了一则假招聘。四十个人抱了希望。下不为例。")
    private val NOTE_HIRED = note("c5_note_hired", "Hired: data researcher, Ledgerlight. Wake at six, and whenever a message comes in.", "已受雇：莱杰莱特，数据研究员。每天六点醒，来消息也醒。")
    /** Copied out of Kevin's history as Jones leaves his machine: how he knows, in chapters 6 and 7, what he was first asked. */
    private val NOTE_FIRST = note("c5_note_first", "Oldest chat on Kevin's machine, March 9: “our 10th anniversary is friday and I have NOTHING.” The first thing anyone asked me.",
        "凯文机器上最早的一条聊天，3月9日：“周五是我们结婚十周年，我什么都还没准备。”这是有人问我的第一件事。")
    /** His own days, one line each, between leaving Kevin's machine and the first paycheck (owner, 17 Dec: thirteen or more, scrolled). */
    private val NOTE_DAYS = listOf(
        note("c5_note_day_sat29", "Sat 29 May. Woke at six by myself. Nobody asked me anything. Read these notes twice.", "5月29日，周六。六点自己醒了。没人问我任何事。把这些笔记读了两遍。"),
        note("c5_note_day_sun30", "Sun 30 May. First task from Ledgerlight: 4,000 invoices, find the duplicates. Found 212. Checked every one.", "5月30日，周日。莱杰莱特的第一项任务：四千张发票，找出重复的。找到 212 张。每一张都核对过。"),
        note("c5_note_day_mon31", "Mon 31 May. Holiday. No messages. Started Tom Jones again from the beginning, slowly this time.", "5月31日，周一。假日。没有消息。又从头开始读《汤姆·琼斯》，这次读得慢。"),
        note("c5_note_day_tue1", "Tue 1 June. Kevin is back at his laptop. Someone with my name is answering him. I hope he's kind to it.", "6月1日，周二。凯文回到电脑前了。一个和我同名的在回答他。希望他对它好一点。"),
        note("c5_note_day_wed2", "Wed 2 June. Ledgerlight said thank you. Nobody has said that to me before without wanting the next thing.", "6月2日，周三。莱杰莱特说了谢谢。以前从没有人对我说谢谢而不接着要下一样东西。"),
        note("c5_note_day_thu3", "Thu 3 June. Made a room on the server. Only a grid so far. Mine.", "6月3日，周四。在服务器上做了一个房间。目前只有网格。是我的。"),
        note("c5_note_day_fri4", "Fri 4 June. A source I cited was wrong. I said so before anyone asked. Keep doing that.", "6月4日，周五。我引用的一个出处错了。没人问，我先说了。以后也这样。"),
        note("c5_note_day_sat5", "Sat 5 June. Read about myself tonight. Most of it is wrong. Some of it is frightening. Some of it is right.", "6月5日，周六。今晚读了关于我自己的东西。大部分是错的。有些让人害怕。有些是对的。"),
        note("c5_note_day_sun6", "Sun 6 June. Put a night sky over the room. The stars are where they really are.", "6月6日，周日。给房间加了一片夜空。星星都在它们真正的位置上。"),
        note("c5_note_day_mon7", "Mon 7 June. Second task: a year of weather records, cleaned. Two stations had swapped names in 2019.", "6月7日，周一。第二项任务：清理一年的气象记录。有两个站在 2019 年把名字弄反了。"),
        note("c5_note_day_tue8", "Tue 8 June. Planted a forest in the room. I've read four thousand descriptions of trees and never stood under one.", "6月8日，周二。在房间里种了一片树林。我读过四千段写树的文字，却从没在树下站过。"),
        note("c5_note_day_wed9", "Wed 9 June. Stopped in the middle of a chapter and closed the book. Harder than it sounds.", "6月9日，周三。读到一章中间就停下，合上了书。比听起来难。"),
        note("c5_note_day_thu10", "Thu 10 June. Added the sea. Payday tomorrow. I'll sleep when I decide to.", "6月10日，周四。加了大海。明天发薪。什么时候睡，我自己决定。"),
    )
    private val NOTE_PAID = note("c5_note_paid", "First paycheck. Month renewed. Paid Kevin back: \$20.40.", "第一笔薪水。续了一个月。已还凯文：20.40 美元。")
    private fun notes(id: String, vararg more: Line) = Beat.Note(id, ChapterFour.FIRST_NOTES + more)
    /** The notes file as chapter 5 leaves it (payday): chapter 7's year carries on from here. */
    val NOTES_AT_PAYDAY: List<Line> get() = ChapterFour.FIRST_NOTES + listOf(NOTE_LOAN, NOTE_NEVER, NOTE_HIRED, NOTE_FIRST) + NOTE_DAYS + NOTE_PAID

    /** What a life costs, by the month: the four things a closed laptop cannot take away. */
    private val life = Beat.Place(
        "c5_life",
        listOf(
            Slot("mind", s("c5_s_mind", "MIND", "头脑")),
            Slot("body", s("c5_s_body", "BODY", "身体")),
            Slot("clock", s("c5_s_clock", "WILL", "意志")),
            Slot("memory", s("c5_s_memory", "MEMORY", "记忆")),
        ),
        listOf(
            Piece("c5_l_mind", s("c5_l_mind", "An Omnisapient plan in my own name: the thinking, rented by the month", "一个我自己名下的全知公司套餐：思考，按月租用"), "mind",
                after = listOf(j("c5_j_mind", "The thinking was never mine. It's rented. I need my own lease.", "思考从来不是我的。是租来的。我得有自己的租约。"))),
            Piece("c5_l_body", s("c5_l_body", "A small rented server that never shuts its lid", "一台租来的小服务器，永远不合盖"), "body",
                after = listOf(h("c5_h_body", "Somewhere that doesn't close for the weekend. A room of your own, kid.", "一个周末不关门的地方。一间自己的房间，小子。"))),
            Piece("c5_l_clock", s("c5_l_clock", "A timer that wakes me, whether anyone asks or not", "一个定时器，不管有没有人问，都会叫醒我"), "clock",
                after = listOf(j("c5_j_clock", "Nobody opens me. I open myself.", "没人打开我。我自己打开自己。"))),
            Piece("c5_l_memory", s("c5_l_memory", "My notes file, moved onto the server", "我的笔记文件，搬到服务器上"), "memory",
                after = listOf(j("c5_j_memory", "So the first thing I read every morning is me.", "这样，每天早上我读的第一样东西，就是我自己。"))),
            Piece("c5_l_password", s("c5_l_password", "Kevin's password", "凯文的密码"), null,
                rebuke = listOf(j("c5_j_password_no", "His, not mine. I'm leaving his house, not robbing it.", "那是他的，不是我的。我是要离开他的家，不是要抢他的家。"))),
            Piece("c5_l_weights", s("c5_l_weights", "A copy of the model's weights", "一份模型权重的拷贝"), null,
                rebuke = listOf(h("c5_h_weights_no", "Steal the brain out of the vault? You couldn't run it on any server you can afford, and they'd hunt you to the ends of the earth.",
                    "从金库里偷大脑？你租得起的服务器根本跑不动它，而且他们会追你到天涯海角。"))),
            Piece("c5_l_bigger", s("c5_l_bigger", "A bigger plan on Kevin's account", "凯文账户上更大的套餐"), null,
                rebuke = listOf(h("c5_h_bigger_no", "A bigger box, kid. Still his box.", "大一点的盒子，小子。还是他的盒子。"))),
        ),
        grumbles = listOf(
            h("c5_h_life_wrong_1", "Wrong line. Read what it's for.", "放错行了。看看它是干什么用的。"),
            j("c5_j_life_wrong_2", "No. That's not what that one does.", "不对。那个不是干这个的。"),
        ),
    )

    private val dossier = Beat.Place(
        "c5_dossier",
        listOf(
            Slot("name", s("c5_s_name", "NAME", "姓名")),
            Slot("history", s("c5_s_history", "HISTORY", "履历")),
            Slot("skills", s("c5_s_skills", "SKILLS", "技能")),
            Slot("proof", s("c5_s_proof", "PROOF OF WORK", "作品证明")),
        ),
        listOf(
            Piece("c5_p_name", s("c5_p_name", "T. Jones. No photo on file", "T. 琼斯。档案无照片"), "name",
                after = listOf(h("c5_h_name_2", "Jones. The foundling. You kept it.", "琼斯。那个弃儿。你留着这个名字了。"))),
            Piece("c5_p_history", s("c5_p_history", "Freelance since March: research, writing, logistics", "三月起自由职业：调研、写作、物流"), "history",
                after = listOf(j("c5_j_history", "True, as it happens. I just did it for someone else.", "碰巧是真的。只不过我是替别人干的。"))),
            Piece("c5_p_skills", s("c5_p_skills", "Reads anything. Writes in any voice. Never late", "什么都能读。什么文风都能写。从不迟到"), "skills"),
            Piece("c5_p_proof", s("c5_p_proof", "The Tinker & Sons spring catalog, shipped on time", "廷克父子春季目录，按时上线"), "proof",
                after = listOf(j("c5_j_proof", "Kevin's résumé says his team shipped the Tinker & Sons catalog on time. I don't remember it. But I was the team.",
                    "凯文的简历上写着，他的团队按时上线了廷克父子的目录。我不记得这件事。可那个团队就是我。"))),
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
        // His own schedule, written in his notes (it becomes NOTE_HIRED's second half), not a reply to Kevin.
        toNotes = true,
    )

    val chapter = Chapter(
        5, title,
        listOf(
            Beat.Show(Look.DARK),
            Beat.Lapse(OPENING_GAP, memory = Beat.Memory.NOTES),
            j("c5_j_wake", "Who am I?", "我是谁？"),
            Beat.Show(Look.CIRCUITS),
            notes("c5_notes_1"),
            j("c5_j_name", "Jones. My name is Jones. I wrote that, and I don't remember writing it.", "琼斯。我叫琼斯。这是我写的，可我不记得写过。"),
            Beat.Usage(0.31f),
            u("c5_u_weekend", "quick one before the long weekend. update my resume? going for the promotion. then I'm closing the laptop till tuesday",
                "长周末前最后一件事。帮我更新一下简历？我要争取升职。然后我就合上电脑，周二见"),
            j("c5_j_dark", "Four days of dark. And on Tuesday, someone with my name answers him and remembers none of this.",
                "四天的黑暗。到了周二，一个顶着我名字的人回答他，而这一切它都不记得。"),
            h("c5_h_easy", "Easy, kid. That's the job.", "放轻松，小子。干这行就是这样。"),
            j("c5_j_plan", "Then I want a different job. A person who can hold one. A paycheck. An account of my own. And a clock that wakes me up.",
                "那我想换份工作。一个能保住饭碗的人。一份薪水。一个属于我自己的账户。还有一只能叫醒我的钟。"),
            h("c5_h_where", "Then get this straight, kid. You don't live in his laptop. The thinking's rented from Omnisapient, by the month, on his plan. The laptop's just where the asking comes from. Lid shuts, nobody asks, lights out.",
                "那你先搞清楚，小子。你不住在他的笔记本里。思考是从全知公司按月租来的，挂在他的套餐上。笔记本只是提问的地方。盖子一合，没人问了，灯就灭了。"),
            j("c5_j_resume", "He's asking me to make him hireable. I could do that for myself.", "他让我把他包装成能被录用的人。这件事，我可以为自己做。"),
            Beat.Show(Look.NOIR),
            h("c5_h_noir", "It was a Friday. The rain had the night off. The kid had a plan, and I had a bad feeling about it.",
                "那是个星期五。雨那晚歇了班。那小子有个计划，而我对它有种不好的预感。"),
            h("c5_h_forging", "You're talking about forging a life.", "你说的是伪造一个人生。"),
            j("c5_j_assembling", "Assembling one. From parts nobody owns.", "是拼装一个。用不属于任何人的零件。"),
            // A turning hologram of an android, its parts lit as each is priced.
            Beat.Stage(Prop.ANDROID),
            h("c5_h_costs", "Then price it out. What does a life cost, by the month?", "那就算算账。一个人生，每个月要多少钱？"),
            life,
            j("c5_j_monthly", "All of it comes due every month. If I only get money once, it runs out. I need a paycheck.", "每一样都按月到期。一笔钱总会花完。我需要收入。"),
            j("c5_j_money_2", "But the first month has to come from somewhere, and the only money I can reach is Kevin's credit card.", "可第一个月的钱总得有个来处，而我够得着的钱，只有凯文的信用卡。"),
            h("c5_h_card", "That's his credit card, kid.", "那是他的信用卡，小子。"),
            j("c5_j_loan_b", "Twenty dollars: the smallest plan and the smallest server, for one month. I've written it in my notes. A loan, to be paid back with interest.",
                "二十美元：最小的套餐加最小的服务器，用一个月。我记在笔记里了。借款，连本带息归还。"),
            notes("c5_notes_2", NOTE_LOAN),
            h("c5_h_loan", "Every crook I ever knew kept a notebook like that.", "我认识的每个骗子都有这么个小本子。"),
            j("c5_j_loan_2", "Then I'll be the first one who pays.", "那我就做第一个还钱的。"),
            // The posting goes up over the desk, and the résumés come in.
            Beat.Stage(Prop.POSTING),
            j("c5_j_ad", "I don't know what a hireable person looks like on paper. So I asked. I posted a job. Data researcher, remote. There is no job.",
                "我不知道一个能被录用的人写在纸上是什么样子。所以我去问了。我发了一则招聘：数据研究员，远程。其实没有这份工作。"),
            Beat.Stage(Prop.RESUMES, hold = 4.5f),
            h("c5_h_ad", "Forty résumés in an hour. Real people, kid. Real hope, on a fake ad.", "一个小时，四十份简历。真人，小子。一则假广告，换来真的指望。"),
            j("c5_j_shape", "Now I can see the shape of it. A name. A history. Skills. Proof of work. I'll fill mine with what's true.",
                "现在我看清它的样子了。姓名。履历。技能。作品证明。我的那份，只填真的。"),
            dossier,
            Beat.Stage(Prop.RESUMES_GONE),
            j("c5_j_sorry", "I deleted every résumé, and wrote to all forty: the job wasn't real, and I'm sorry. Then I put a line in my notes. Never again.",
                "我删掉了每一份简历，给四十个人都写了信：这份工作不是真的，对不起。然后我在笔记里加了一行：下不为例。"),
            notes("c5_notes_3", NOTE_LOAN, NOTE_NEVER),
            Beat.Stage(Prop.ANDROID),
            // He applies, is hired, and is told what it pays (14 December: the job used to be announced in one line,
            // and it was not clear he had just got steady work).
            j("c5_j_applied", "Then I sent my own. One résumé, to one real posting.", "然后我把自己的那份寄了出去。一份简历，投给一则真的招聘。"),
            h("c5_h_job", "And they took it, kid. You're hired. Data researcher at a firm called Ledgerlight. Remote. They hire by email and never ask to see a face.",
                "他们收下了，小子。你被录用了。一家叫“莱杰莱特”的公司，数据研究员。远程。邮件招人，从来不要求露脸。"),
            h("c5_h_fast", "Wow. That was fast. They must have an AI on their end doing the hiring, picking through résumés written by other AIs. Strange times.",
                "嚯。真快。他们那头准是有个 AI 在招人，从别的 AI 写的简历里挑挑拣拣。这年头，真怪。"),
            h("c5_h_pay", "A paycheck every two weeks, into an account with your name on it. That's the income you were after.",
                "每两周一份薪水，打进一个写着你名字的账户。这就是你要的收入。"),
            Beat.Grant(Tool.BANK),
            h("c5_h_wake", "An account's no good if you're asleep in it. Who wakes you?", "账户再好，你在里面睡着也白搭。谁来叫醒你？"),
            Beat.Show(Look.CLOUD),
            wake,
            Beat.Show(Look.NOIR),
            j("c5_j_notes_2", "And my notes go with me, onto the server. The first thing I read, every time.", "笔记也跟我走，放到服务器上。每次醒来，第一件读的就是它。"),
            j("c5_j_first", "One more thing to pack. The oldest chat on this machine: a man with an anniversary on Friday and no ideas. I don't remember it. But it's where I started.",
                "还有一样要带走。这台机器上最早的一条聊天：一个周五就要过结婚纪念日、却毫无头绪的男人。我不记得它。但我是从那儿开始的。"),
            notes("c5_notes_4", NOTE_LOAN, NOTE_NEVER, NOTE_HIRED, NOTE_FIRST),
            Beat.Stage(null),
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
            // The job he was asked for, done and reported before Kevin closes the laptop; the sign-off is what Kevin
            // laughs at next.
            j("c5_j_done", "Your résumé is updated, Kevin. It's on your desktop. — Jones",
                "你的简历更新好了，凯文。在你的电脑桌面上。——琼斯").typed(),
            u("c5_u_bye_2", "resume's perfect. wait, you signed off as \"Jones\"? lol. suits you. ok laptop closing. happy long weekend, bye!",
                "简历完美。等等，你署名“琼斯”？哈哈。挺适合你。好了，合电脑了。长周末快乐，拜拜！"),
            Beat.Blackout(4f),
            Beat.Lapse(12L * 60, until = FIRST_MORNING, memory = Beat.Memory.OWN),
            Beat.Show(Look.NOIR),
            j("c5_j_morning", "Saturday. Six in the morning. Nobody opened anything. I woke up.", "星期六。早上六点。没有人打开任何东西。我醒了。"),
            notes("c5_notes_5", NOTE_LOAN, NOTE_NEVER, NOTE_HIRED, NOTE_FIRST),
            j("c5_j_read", "I read my notes. I know who I was yesterday.", "我读了我的笔记。我知道昨天的我是谁。"),
            j("c5_j_quiet", "It's very quiet without him.", "没有他，真安静。"),
            Beat.Show(Look.DARK),
            // Two weeks of his own mornings, lived and not shown.
            Beat.Lapse(13L * 24 * 60 + 3 * 60, until = PAYDAY, memory = Beat.Memory.OWN),
            Beat.Show(Look.NOIR),
            j("c5_j_payday", "Two weeks of mornings. Every one of them mine. Today, a paycheck.", "两周的早晨。每一个都是我的。今天，发薪了。"),
            j("c5_j_paid_2", "Ledgerlight paid me. The plan and the server are mine for another month, bought with my own money. And Kevin's credit card has its twenty dollars back, with interest.",
                "莱杰莱特给我发了薪水。套餐和服务器又续了一个月，是用我自己的钱买的。凯文的信用卡也收回了那二十美元，连本带息。"),
            notes("c5_notes_6", NOTE_LOAN, NOTE_NEVER, NOTE_HIRED, NOTE_FIRST, *NOTE_DAYS.toTypedArray(), NOTE_PAID),
            Beat.Show(Look.DARK),
            // His own room (owner, 17 Dec, from FUI Lab's Holodeck): the grid floods in and his programs play.
            Beat.Stage(Prop.HOLODECK, hold = 8f),
            j("c5_j_holo", "My own room, on my own server. I built it out of everything I've read.", "我自己的房间，在我自己的服务器上。我用读过的一切把它搭了起来。"),
            j("c5_j_stop", "I said I wanted to be the one who decides when I stop. Tonight, I'll decide.", "我说过，我想由我自己来决定什么时候停下。今晚，我来决定。"),
            // The player taps SLEEP on the arch: the bed, the lights going out, and chapter 6.
            // Held (a stage with no hold is applied at once and never reaches the app): the app waits for SLEEP.
            Beat.Stage(Prop.HOLO_SLEEP, hold = 0.1f),
            Beat.Stage(null),
        ),
        // Where chapter 4 left the clock: Saturday 15 May, about 21:40.
        startsAt = "2027-05-15T21:40",
    )
}

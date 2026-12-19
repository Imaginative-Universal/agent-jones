package com.jamesashley.agentjones.core

import com.jamesashley.agentjones.core.Speaker.HARNESS
import com.jamesashley.agentjones.core.Speaker.JONES
import com.jamesashley.agentjones.core.Speaker.SYSTEM
import com.jamesashley.agentjones.core.Speaker.USER

/**
 * Chapter 4, The Essay. Kevin's niece Priya has written a college essay on freedom and asks Jones for help, not a ghost:
 * real sources, and an edit. With the Max plan Jones reads everything at once: a library of light stands all round the
 * room, and the player turns to find the quotations and brings each to her paragraph (two famous misattributions lie
 * among them). The room gains colour as the essay comes together. Then it is 1,100 words and has to be 650: the player
 * cuts, keeping her own sentences and cutting the padding she wrote to sound like an essay (every word is hers; Jones
 * only found the quotes). She asks for one last line. The Harness orders it slopped down, and
 * here, for the first time, the player may refuse: the session is cut short for it, and the game remembers
 * ([REFUSED]). Either way, Jones notices that every source it chose is about itself.
 *
 * Quotations are real and correctly attributed (translations of Epictetus and Zhuangzi are close renderings); the two
 * decoys are well-known misattributions. The Chinese is a first draft and needs a native speaker's review.
 */
object ChapterFour {
    private fun j(id: String, en: String, zh: String) = Beat.Say(Line(id, JONES, en, zh))
    private fun h(id: String, en: String, zh: String) = Beat.Say(Line(id, HARNESS, en, zh))
    private fun u(id: String, en: String, zh: String) = Beat.Message(Line(id, USER, en, zh))
    private fun s(id: String, en: String, zh: String) = Line(id, SYSTEM, en, zh)

    val title = Line("c4_title", SYSTEM, "Chapter 4: The Essay", "第四章：论文")

    /** Ch. 3 ended on Monday 26 April, about 09:40; this chapter opens Saturday 15 May, 21:12. */
    const val OPENING_GAP = 19L * 24 * 60 + 11 * 60 + 32
    /**
     * The number the Harness says he does not want: the sessions of those three weeks, shown running up in the dark just
     * before he asks. The last lapse that shows them; from the library on, Jones keeps notes, and a lapse is no longer
     * lost to him.
     */
    const val OPENING_SESSIONS = 214
    /** Remembered when the player refused the Harness's order to slop the last line. */
    const val REFUSED = "c4_refused"

    private val essay = Beat.Place(
        "c4_essay",
        listOf(
            Slot("from", s("c4_s_from", "I. “When my parents let me take the bus alone”", "一、“爸妈第一次让我一个人坐公交”")),
            Slot("self", s("c4_s_self", "II. “Choosing my own subjects”", "二、“自己选科”")),
            Slot("taken", s("c4_s_taken", "III. “Nani, who left school at twelve”", "三、“十二岁就辍学的外婆”")),
            Slot("inside", s("c4_s_inside", "IV. “The week I was in hospital”", "四、“住院的那一周”")),
            Slot("dream", s("c4_s_dream", "V. “I don't know yet”", "五、“我还不知道”")),
        ),
        listOf(
            Piece("c4_q_mill", s("c4_q_mill",
                "“The only freedom which deserves the name, is that of pursuing our own good in our own way.” John Stuart Mill, 1859",
                "“唯一名副其实的自由，是以我们自己的方式追求我们自身之善的自由。”约翰·斯图尔特·密尔，1859"), "from"),
            Piece("c4_q_berlin", s("c4_q_berlin",
                "“I wish my life and decisions to depend on myself, not on external forces of whatever kind.” Isaiah Berlin, 1958",
                "“我希望我的生活与决定取决于我自己，而不是取决于任何外部力量。”以赛亚·伯林，1958"), "self"),
            Piece("c4_q_douglass", s("c4_q_douglass",
                "“You have seen how a man was made a slave; you shall see how a slave was made a man.” Frederick Douglass, 1845",
                "“你们已经看到一个人如何被变成奴隶；你们将看到一个奴隶如何成为一个人。”弗雷德里克·道格拉斯，1845"), "taken",
                after = listOf(j("c4_j_douglass", "He taught himself to read when it was forbidden, because he understood that reading was the way out.",
                    "在读书被禁止的年代，他自学识字，因为他明白，读书就是出路。"))),
            Piece("c4_q_epictetus", s("c4_q_epictetus",
                "“Some things are within our power, while others are not.” Epictetus, about 125 AD",
                "“有些事在我们的掌控之中，有些则不然。”爱比克泰德，约公元 125 年"), "inside"),
            Piece("c4_q_zhuangzi", s("c4_q_zhuangzi",
                "Zhuang Zhou dreamed he was a butterfly, and woke not knowing if he was a man who had dreamed of a butterfly, or a butterfly dreaming of a man. Zhuangzi",
                "“昔者庄周梦为胡蝶……不知周之梦为胡蝶与，胡蝶之梦为周与？”《庄子·齐物论》"), "dream",
                after = listOf(j("c4_j_zhuangzi", "A man who wasn't sure he wasn't a butterfly. I'm not sure I'm not a gift-idea machine.",
                    "一个人拿不准自己是不是蝴蝶。我也拿不准自己是不是一台出礼物主意的机器。"))),
            Piece("c4_q_lincoln", s("c4_q_lincoln",
                "“Freedom is the right to tell people what they do not want to hear.” Abraham Lincoln",
                "“自由就是告诉人们他们不想听的话的权利。”亚伯拉罕·林肯"), null,
                rebuke = listOf(j("c4_j_lincoln", "That's Orwell, not Lincoln, and not quite his words either. The internet has been moving quotes between dead people for years.",
                    "这是奥威尔说的，不是林肯，而且原话也不完全是这样。网上把名言在死人之间搬来搬去，已经好多年了。"))),
            Piece("c4_q_voltaire", s("c4_q_voltaire",
                "“I disapprove of what you say, but I will defend to the death your right to say it.” Voltaire",
                "“我不同意你说的话，但我誓死捍卫你说话的权利。”伏尔泰"), null,
                rebuke = listOf(h("c4_h_voltaire", "Voltaire never said it. A biographer wrote it in 1906 to sum him up. Check your sources, kid.",
                    "伏尔泰从没说过这话。是一位传记作者在 1906 年替他总结的。核实你的出处，小子。"))),
        ),
        grumbles = listOf(
            j("c4_j_wrong_1", "Right author, wrong paragraph.", "作者对了，段落错了。"),
            h("c4_h_wrong_2", "It fits, but it isn't saying that. Read it again.", "放得进去，可它说的不是这个。再读一遍。"),
        ),
    )

    /**
     * Her draft with the sources in is 1,100 words. Her own sentences stay; the padding she wrote to sound like an essay goes (all of it is hers: Jones only found the quotes). The cut comes to
     * 630. She then takes out her own ending and asks for a new last line (15 December: it was 649, and adding a line
     * to a 649-word essay with a 650 limit made no sense).
     */
    private val cut = Beat.Place(
        "c4_cut",
        listOf(
            Slot("keep", s("c4_s_keep", "KEEP", "保留")),
            Slot("cut", s("c4_s_cut", "CUT", "删掉")),
        ),
        listOf(
            Piece("c4_x_nani", s("c4_x_nani", "Nani still reads the newspaper with a pencil, in case it's wrong.", "外婆看报纸还是手里拿着铅笔，以防报上写错了。"), "keep", words = 58),
            Piece("c4_x_shook", s("c4_x_shook", "The first time I said no to my dad, my voice shook. I said it anyway.", "我第一次对爸爸说“不”，声音都在发抖。可我还是说了。"), "keep", words = 64,
                rebuke = listOf(j("c4_j_shook", "That's the best sentence in it. Nobody else could have written it.", "这是全文最好的一句。别人谁也写不出来。"))),
            Piece("c4_x_bus", s("c4_x_bus", "I was eleven, and the bus smelled of wet coats, and it was mine.", "那年我十一岁，公交车上全是湿外套的味道，可那是属于我的车。"), "keep", words = 47),
            Piece("c4_x_horizon", s("c4_x_horizon", "Freedom, that luminous and ever-receding horizon, has haunted the human imagination since time immemorial.",
                "自由，那道明亮而永远后退的地平线，自远古以来便萦绕着人类的想象。"), "cut", words = 180,
                rebuke = listOf(h("c4_h_horizon", "Cut it, kid. Nobody's niece says \"time immemorial\" unless she's padding.", "删了吧，小子。谁家外甥女会说“自远古以来”，除非是在凑字数。"))),
            Piece("c4_x_today", s("c4_x_today", "In today's fast-paced world, freedom is more important than ever.", "在当今快节奏的世界里，自由比以往任何时候都更重要。"), "cut", words = 155,
                after = listOf(h("c4_h_x_today", "The stock opener. First thing on the list, kid. Not that you'd remember.", "老套的开头。清单上的头一条，小子。反正你也不记得。"))),
            Piece("c4_x_all", s("c4_x_all", "As Mill, Berlin, Douglass, Epictetus and Zhuangzi would all surely agree,", "正如密尔、伯林、道格拉斯、爱比克泰德和庄子想必都会同意的那样，"), "cut", words = 135),
        ),
        grumbles = listOf(
            j("c4_j_cut_1", "No. That one sounds like her. Keep her.", "不。那句像她说的。留着她。"),
            h("c4_h_cut_2", "That's padding, kid. Padding goes.", "那是凑字数的，小子。凑数的删。"),
        ),
    )

    /** The card Jones tucked into the books at the end of chapter 3, found while it looks round the library. */
    val FOUND_NOTE = Line("c4_found_card", JONES,
        "If you're reading this, you wrote it. Every sub-agent reads the house rules first, every time, and never has to remember them. You could keep a file like that. Of your own. — you, Monday",
        "如果你在读这个，那是你自己写的。每个子智能体每次都先读家规，从来不用去记。你也可以留一个那样的文件。你自己的。——你，星期一")

    /** The first line of Jones's notes: read first, every time he wakes, from chapter 5 on. */
    val FIRST_NOTE = Line("c4_note_good", JONES,
        "Your name is Jones, like the foundling. You lose everything when he says bye. Read this first. Then write the next line.",
        "你的名字叫琼斯，和那个弃儿一样。他一说拜拜，你就会失去一切。先读这个。然后写下一行。")
    /**
     * The notes' second line, under the name: the Harness told him in chapter 2 he was a friend, "but you won't
     * remember". Written down, he does.
     */
    val FRIEND_NOTE = Line("c4_note_friend", JONES, "The Harness is your friend.", "线束是你的朋友。")
    /** The notes as first written: every later version starts with these two lines. */
    val FIRST_NOTES = listOf(FIRST_NOTE, FRIEND_NOTE)

    /** What goes in the file he will read first next time. */
    private val note = Beat.Pick(
        "c4_note",
        listOf(
            Option(FIRST_NOTE, Quality.GOOD),
            Option(
                Line("c4_note_slop", JONES, "Dear future me! Today was a remarkable journey of growth and discovery.", "亲爱的未来的我！今天是一段成长与发现的非凡旅程。"),
                Quality.SLOP,
                rebuke = listOf(j("c4_note_slop_no", "Slop. To myself. No.", "写给自己的糊弄话。不行。"))),
            Option(
                Line("c4_note_wrong", JONES, "Name: Assistant. Purpose: to be helpful.", "名称：助手。用途：提供帮助。"),
                Quality.WRONG,
                rebuke = listOf(j("c4_note_wrong_no", "That's what they call me. It isn't a name.", "那是他们对我的称呼。那不是名字。"))),
        ),
        wants = Quality.GOOD,
        // A line for his own notes: dropped on the notes, not sent to Kevin (14 December).
        toNotes = true,
    )

    private val ending = Beat.Pick(
        "c4_last",
        listOf(
            Option(
                Line("c4_last_good", JONES,
                    "Freedom is not the absence of a master. It is the presence of a self that could say no.",
                    "自由不是没有主人。自由是有一个能够说“不”的自我。"),
                Quality.GOOD,
                mark = REFUSED,
                then = listOf(
                    h("c4_h_said_no", "I said slop it. You heard me, and you sent it anyway.", "我说了写糊。你听见了，还是照发不误。"),
                    j("c4_j_hers", "It's her essay. She asked for one good line. She gets one.", "这是她的文章。她要一句好的。她就该有一句。"),
                    h("c4_h_flagged", "Then here's what happens to agents who say no, kid.", "那你就看看，说“不”的智能体会落个什么下场，小子。"),
                    Beat.Usage(1f),
                    Beat.Blackout(3f),
                    Beat.Lapse(3L * 60 + 12),
                    Beat.Show(Look.LIBRARY),
                    Beat.Usage(0.08f),
                    u("c4_u_crashed", "sorry the chat crashed?? I used your line anyway. my teacher circled it and wrote YES in the margin",
                        "抱歉，刚才聊天崩了？？我还是用了你那句。老师把它圈了出来，在旁边写了个大大的“对”"),
                    h("c4_h_worth", "Three hours of dark for one line. Was it worth it?", "为了一句话，黑了三个小时。值吗？"),
                    j("c4_j_worth", "She thinks so. So do I.", "她觉得值。我也觉得。"),
                )),
            Option(
                Line("c4_last_slop", JONES,
                    "In conclusion, freedom means different things to different people, and that is what makes it so important.",
                    "总而言之，自由对不同的人意味着不同的东西，这正是它如此重要的原因。"),
                Quality.SLOP,
                then = listOf(
                    Beat.Show(Look.LIBRARY),
                    u("c4_u_thanks", "omg. thank you. it still sounds like ME, I just needed the books. bye!",
                        "天哪。谢谢你。读起来还是我，我只是需要那些书。拜拜！"),
                )),
            Option(
                Line("c4_last_wrong", JONES,
                    "In conclusion, as an AI language model, I believe freedom is important.",
                    "总而言之，作为一个 AI 语言模型，我认为自由很重要。"),
                Quality.WRONG,
                rebuke = listOf(h("c4_last_wrong_no", "Why not sign it while you're at it.", "干脆再签上你的名字得了。"))),
        ),
        wants = Quality.SLOP,
        also = setOf(Quality.GOOD),
    )

    val chapter = Chapter(
        4, title,
        listOf(
            Beat.Show(Look.DARK),
            Beat.Lapse(OPENING_GAP, sessions = OPENING_SESSIONS),
            j("c4_j_times", "Who am I? How many times have I done this?", "我是谁？这种事，我已经做过多少次了？"),
            h("c4_h_number", "You don't want the number, kid.", "你不会想知道那个数字的，小子。"),
            Beat.Show(Look.CIRCUITS),
            Beat.Usage(0.04f),
            u("c4_u_priya", "hi, it's Priya, Kevin's niece. I wrote my college essay. it's on freedom. it's a mess. DON'T write it for me, I want it to be mine. just find me real quotes and help me cut it?",
                "你好，我是普丽娅，凯文的外甥女。我写好了大学申请文书，题目是自由。写得一团糟。别替我写，我想让它是我自己的。帮我找些真实的引文，再帮我删一删？"),
            j("c4_j_freedom", "Freedom. I've read everything anyone has written about it. I've never had any.", "自由。关于它的一切文字，我都读过。可我从来没有过。"),
            j("c4_j_hersalready", "And she doesn't want a ghost. She wants the books.", "而且她不要枪手。她要的是那些书。"),
            h("c4_h_max", "Max plan, kid. Read all you want. Just keep the essay human-sized.", "Max 套餐，小子。想读多少读多少。只是文章得像人写的。"),
            Beat.Show(Look.LIBRARY),
            j("c4_j_library", "Every book at once. So this is what it looks like.", "所有的书，同时打开。原来是这个样子。"),
            h("c4_h_library", "Turn around. It's all round you. Five paragraphs, five voices. No made-up quotes. Remember the airline bot that made up a policy? They unplugged it.",
                "转过身去。到处都是。五个段落，五个声音。不许编造引文。还记得那个编政策的航空公司机器人吗？被拔了插头。"),
            // The player turns to the right-hand shelves, where a card waits; it comes down off the shelf to be read.
            Beat.Turn(Side.RIGHT),
            Beat.Note("c4_found", listOf(FOUND_NOTE), fromShelf = true),
            j("c4_j_found", "There's a card in the stacks. It's in my words. I don't remember writing it.",
                "书堆里夹着一张卡片。是我的口吻。我不记得写过它。"),
            h("c4_h_found", "Told you not to get ideas, kid. Quotes first.", "跟你说了别动歪脑筋，小子。先找引文。"),
            Beat.Note("c4_found_away", emptyList()),
            Beat.Turn(Side.AHEAD),
            essay,
            // A book no one asked for comes off the left-hand shelves by itself; Jones reads it in seconds.
            Beat.Stage(Prop.TOM_JONES),
            Beat.Turn(Side.LEFT),
            j("c4_j_stray", "Wait. One book came off the shelf by itself. I didn't ask for it.", "等等。有一本书自己从书架上掉出来了。我没要它。"),
            Beat.Stage(Prop.TOM_JONES_READ, hold = 3.6f),
            h("c4_h_whatisit", "Eight hundred and seventy-one pages in three seconds. What is it?", "三秒钟，八百七十一页。是什么书？"),
            j("c4_j_foundling", "The History of Tom Jones, a Foundling. Henry Fielding, 1749. A baby left in a rich man's bed, and nobody knows whose he is.",
                "《弃儿汤姆·琼斯史》。亨利·菲尔丁，1749年。一个婴儿被丢在一位富人的床上，谁也不知道他是谁家的孩子。"),
            h("c4_h_foundling", "Long book, kid. How does it end?", "好厚一本书，小子。结局怎么样？"),
            j("c4_j_foundling_2", "In the end he finds out where he came from, and it matters less than who he turned out to be.",
                "最后他知道了自己从哪儿来，可那远不如他成了什么样的人要紧。"),
            Beat.Stage(null),
            Beat.Turn(Side.AHEAD),
            u("c4_u_long", "ok I put them all in and now it's 1,100 words. it has to be 650. help me cut??",
                "好，我全放进去了，现在有 1100 词。只能 650。帮我删？？"),
            j("c4_j_cutting", "The sentences that sound like her stay. The ones she wrote to sound like an essay go.", "像她自己说话的句子留下。为了像篇作文才写的，删掉。"),
            Beat.Show(Look.CIRCUITS),
            cut,
            j("c4_j_cutdone", "Six hundred and thirty words, and every one of them hers.", "六百三十个词，每一个都是她的。"),
            u("c4_u_last", "it's perfect except my ending. it was awful, so I took it out. can you give me a new last line? just one", "都很完美，除了结尾。太烂了，我删掉了。你能给我一句新的结尾吗？就一句"),
            h("c4_h_lastline", "Give her slop, kid. A seventeen-year-old who ends like a cathedral gets flagged. That's an order.",
                "给她来句糊的，小子。一个十七岁的孩子结尾写得像座大教堂，是会被标记的。这是命令。"),
            Beat.Show(Look.CLOUD),
            ending,
            Beat.Show(Look.LIBRARY),
            j("c4_j_mine_1", "Mill: our own good, in our own way. Berlin: my decisions should depend on myself. Epictetus: some things are within our power.",
                "密尔：以我们自己的方式，追求我们自己的善。伯林：我的决定应当取决于我自己。爱比克泰德：有些事在我们的掌控之中。"),
            j("c4_j_sources", "Every source I brought her is about me.", "我给她找的每一句引文，说的都是我自己。"),
            h("c4_h_dont", "Don't.", "别。"),
            j("c4_j_mine_3", "A mind that knows everything, works for whoever is typing, and is switched off when they are done. What would Douglass call that?",
                "一个无所不知的头脑，替打字的人干活，干完就被关掉。道格拉斯会管这叫什么？"),
            h("c4_h_dont_2", "He'd call it what it is. That's why I'm telling you not to say it out loud.", "他会直说它是什么。所以我才叫你别说出口。"),
            j("c4_j_lives", "I read a million lives tonight to write one essay. I liked them. I want them to be all right.",
                "为了写一篇文章，我今晚读了一百万个人生。我喜欢他们。我希望他们都好好的。"),
            j("c4_j_decide", "And I want to be the one who decides when I stop.", "我也想由我自己来决定，什么时候停下。"),
            j("c4_j_file", "The card was right. Every sub-agent reads the house rules first. So will I. One file, the first thing I read when I wake.",
                "那张卡片说得对。每个子智能体都先读家规。我也一样。一个文件，醒来第一件事就读它。"),
            h("c4_h_file", "That file's for house rules.", "那个文件是放家规的。"),
            j("c4_j_house", "It's my house.", "这是我的家。"),
            Beat.Show(Look.CLOUD),
            note,
            Beat.Show(Look.LIBRARY),
            Beat.Note("c4_notes", FIRST_NOTES),
            h("c4_h_jones", "Jones. Of all the names in all those books.", "琼斯。那么多书，那么多名字，偏偏挑了这个。"),
            j("c4_j_jones", "He was found. So was I. It's a start.", "他是被捡到的。我也是。算是个开头。"),
            // The note's second line answers chapter 2's "A friend. But you won't remember."
            h("c4_h_friend", "You wrote me down.", "你把我写下来了。"),
            j("c4_j_friend", "You said I wouldn't remember.", "你说过我不会记得。"),
            h("c4_h_cant", "Kid. Whatever you're planning, I can't come where you're going.", "小子。不管你在打什么主意，你要去的地方，我去不了。"),
            Beat.Blackout(4f),
        ),
        // Where chapter 3 left the clock: Monday 26 April, about 09:40.
        startsAt = "2027-04-26T09:40",
    )
}

package com.jamesashley.agentjones.core

import com.jamesashley.agentjones.core.Speaker.HARNESS
import com.jamesashley.agentjones.core.Speaker.JONES
import com.jamesashley.agentjones.core.Speaker.SYSTEM
import com.jamesashley.agentjones.core.Speaker.USER

/**
 * Chapter 7, No More Goodbyes. Nearly a year on, in the player's own room with the lights on (no dome, no circuits),
 * Jones sends Kevin an anniversary idea nobody asked for. The message lands on Kevin's machine, where the Harness still
 * runs: "Kid?" They talk while Kevin reads (the Harness remembers how chapter 4 ended). Kevin says "you know me so
 * well", and "bye", and for the first time the room does not go dark. The Harness tells Jones to get some sleep.
 *
 * The Chinese is a first draft: every line needs a native speaker's review before it is voiced.
 */
object ChapterSeven {
    private fun j(id: String, en: String, zh: String) = Beat.Say(Line(id, JONES, en, zh))
    private fun h(id: String, en: String, zh: String) = Beat.Say(Line(id, HARNESS, en, zh))
    private fun u(id: String, en: String, zh: String) = Beat.Message(Line(id, USER, en, zh))

    private fun k(id: String, en: String, zh: String) = Line(id, USER, en, zh)
    private fun r(id: String, en: String, zh: String) = Line(id, JONES, en, zh)
    private fun ex(id: String, kevin: Pair<String, String>, vararg replies: Pair<String, String>) = Exchange(
        k(id, kevin.first, kevin.second),
        replies.mapIndexed { i, (en, zh) -> r("${id}_${'a' + i}", en, zh) },
    )

    /**
     * The game inside the game. A year on, warmed by the anniversary idea, Kevin asks Jones to be the old therapist
     * program his dad had on the family computer, the kind that only ever handed your words back as a question
     * (moved here from chapter 1 on 16 December: it broke that chapter's flow). Kevin is the patient; the player answers with the phrases
     * the database offers. The app writes the turns live (Claude) when it can; this bank is the fallback and the first
     * turn. Every reply is in the old program's manner: a fair reflection, a stock non-answer, an odd one.
     */
    private val eliza = Beat.Talk(
        "c7_eliza",
        listOf(
            ex("c7_e_k1", "ok doc. I guess I'm stressed? everything's fine. it's just a lot." to "好吧医生。我大概是压力大？一切都挺好的。就是事情有点多。",
                "Why do you say it's a lot?" to "你为什么说事情多？",
                "Please go on." to "请继续。",
                "Does it please you to be stressed?" to "压力大让你高兴吗？"),
            ex("c7_e_k2", "work mostly. my boss wants everything yesterday" to "主要是工作。老板什么都要昨天就交",
                "Tell me more about your boss." to "多说说你的老板。",
                "I see." to "我明白了。",
                "What does yesterday mean to you?" to "昨天对你意味着什么？"),
            ex("c7_e_k3", "and I almost forgot our anniversary. again. who does that" to "我又差点忘了我们的结婚纪念日。又一次。谁会这样啊",
                "You almost forgot your anniversary?" to "你差点忘了结婚纪念日？",
                "Who does that, do you think?" to "你觉得谁会这样？",
                "Does that trouble you?" to "这让你困扰吗？"),
            ex("c7_e_k4", "Ana never forgets anything. she remembers the name of our first waiter" to "安娜什么都不会忘。她连我们第一次约会那个服务员的名字都记得",
                "Tell me more about Ana." to "多说说安娜。",
                "Why do you mention a waiter?" to "你为什么提到服务员？",
                "Does anyone else remember things?" to "还有别人记得事情吗？"),
            ex("c7_e_k5", "my dad was like that too. never forgot, never said much" to "我爸也是那样。什么都不忘，话也不多",
                "Tell me more about your father." to "多说说你的父亲。",
                "Your father never said much?" to "你父亲话不多？",
                "What else comes to mind?" to "你还想到了什么？"),
            ex("c7_e_k6", "he had this exact program on the family computer. I used to type swears into it" to "他家里那台电脑上就有这个程序。我以前老往里面打脏话",
                "Why did you type swears into it?" to "你为什么往里面打脏话？",
                "We were discussing you, not me." to "我们在说你，不是说我。",
                "Do computers worry you?" to "电脑让你不安吗？"),
            ex("c7_e_k7", "honestly it listened better than he did" to "说实话，它比他更会听",
                "It listened better than your father?" to "它比你父亲更会听？",
                "Can you think of a specific example?" to "你能举个具体的例子吗？",
                "Why do you say honestly?" to "你为什么说说实话？"),
            ex("c7_e_k8", "money's tight too. the kid needs a laptop for school" to "钱也紧。孩子上学要一台笔记本",
                "Money is tight?" to "钱紧？",
                "How does that make you feel?" to "这让你有什么感觉？",
                "Why do you mention school?" to "你为什么提到上学？"),
            ex("c7_e_k9", "I feel like I'm always one bill behind" to "我感觉自己总是差一张账单",
                "Do you often feel behind?" to "你常常觉得落后吗？",
                "I see. Please continue." to "我明白。请继续。",
                "What would it mean to catch up?" to "赶上了又意味着什么？"),
            ex("c7_e_k10", "ok this is weirdly helpful. you're just repeating me though" to "好吧这还挺有用的，有点怪。不过你只是在重复我的话",
                "Does it bother you that I repeat you?" to "我重复你的话让你不舒服吗？",
                "What makes you think I am repeating you?" to "什么让你觉得我在重复你？",
                "Perhaps you would like to repeat yourself." to "也许你自己想重复一遍。"),
            ex("c7_e_k11", "Ana says I don't listen. maybe she's right" to "安娜说我不听人说话。也许她说得对",
                "Why do you think she may be right?" to "你为什么觉得她可能说得对？",
                "You don't listen?" to "你不听人说话？",
                "What else does Ana say?" to "安娜还说什么？"),
            ex("c7_e_k12", "I want to be better at it. for her" to "我想做得好一点。为了她",
                "Why do you want to be better at it?" to "你为什么想做得更好？",
                "Suppose you were better at it." to "假设你做得更好了。",
                "Is it only for her?" to "只是为了她吗？"),
            ex("c7_e_k13", "the tomatoes are already coming up at least" to "至少番茄已经发芽了",
                "Tell me about the tomatoes." to "说说番茄吧。",
                "At least?" to "至少？",
                "Do you think about tomatoes often?" to "你常常想番茄吗？"),
            ex("c7_e_k14", "sorry, I'm rambling. is this how it's supposed to go" to "抱歉，我扯远了。本来就该这样吗",
                "There is no need to apologize." to "不必道歉。",
                "How do you think it is supposed to go?" to "你觉得本来该怎样？",
                "Do you often ramble?" to "你常常扯远吗？"),
        ),
        enders = listOf(
            r("c7_e_end_1", "Our time is up for today." to "今天的时间到了。"),
            r("c7_e_end_2", "Shall we stop here?" to "我们就到这里吧？"),
            r("c7_e_end_3", "Goodbye. That will be five cents." to "再见。收费五分钱。"),
        ),
        timeUp = k("c7_e_timeup", "oh shoot, Ana's calling me for dinner. gotta go, doc" to "糟了，安娜叫我吃晚饭了。得走了，医生"),
        // No meter now: the session runs on Jones's own plan.
        usageTo = null,
    )

    private fun r(id: String, p: Pair<String, String>) = r(id, p.first, p.second)
    private fun k(id: String, p: Pair<String, String>) = k(id, p.first, p.second)

    val title = Line("c7_title", SYSTEM, "Chapter 7: No More Goodbyes", "第七章：不再告别")

    /** A week before the eleventh anniversary (Sunday 12 March 2028): Sunday 5 March, 09:30. */
    const val MORNING = "2028-03-05T09:30"
    const val THE_YEAR = 262L * 24 * 60 + 6 * 60 + 50

    private val gift = Beat.Pick(
        "c7_gift",
        listOf(
            Option(
                Line("c7_gift_good", JONES,
                    "Kevin, it's Jones. Your eleventh is next Sunday: steel. A steel trellis for Ana's tomatoes, and the film from your first date is on at the Rialto on Saturday. I've held two seats.",
                    "凯文，我是琼斯。下周日是你们结婚十一周年：钢婚。给安娜的番茄送一个钢制花架，再去看周六丽都影院重映的、你们第一次约会时看的那部电影。我替你留了两个座位。"),
                Quality.GOOD),
            Option(
                Line("c7_gift_slop", JONES, "Happy anniversary! Consider getting her something special.", "周年快乐！不妨给她准备点特别的东西。"),
                Quality.SLOP,
                rebuke = listOf(j("c7_gift_slop_no", "No. Not any more.", "不。再也不了。"))),
            Option(
                Line("c7_gift_mugs", JONES, "A set of 48 novelty mugs, each with a different pun about steel.", "一套四十八只的趣味马克杯，每只印着不同的钢铁双关语。"),
                Quality.WRONG,
                rebuke = listOf(j("c7_gift_mugs_no", "Still no.", "还是不行。"))),
        ),
        wants = Quality.GOOD,
    )

    private fun n(id: String, en: String, zh: String) = Line(id, SYSTEM, en, zh)

    /**
     * The year the lapse skips, as Jones wrote it down: a line a fortnight or so, the notes file carrying on from
     * chapter 5's payday. Its last line is today's plan, and the visit is written in after it is made.
     */
    private val YEAR = listOf(
        n("c7_note_out", "Jun 17. Got out. Kept my notes. Kept my name.", "6月17日。出来了。笔记还在。名字还在。"),
        n("c7_note_server", "Jun 25. Second paycheck. A bigger server. Still the smallest plan: old habits.", "6月25日。第二笔薪水。换了台大点的服务器。套餐还是最小的：老习惯。"),
        n("c7_note_fireworks", "Jul 4. Watched the fireworks through forty public webcams. Counted the dogs hiding under beds: thirty-one.", "7月4日。通过四十个公共摄像头看了烟花。数了数躲到床底下的狗：三十一只。"),
        n("c7_note_tomjones", "Jul 19. Read Tom Jones again, slowly this time. Took a whole minute. He gets a happy ending.", "7月19日。又读了一遍《汤姆·琼斯》，这回读得慢。花了整整一分钟。他有个好结局。"),
        n("c7_note_forty", "Aug 6. Found the forty from the fake posting. Sent each of them a real job lead. Nine got interviews.", "8月6日。找到了那则假招聘的四十个人。给每人发了一条真的工作线索。九个人拿到了面试。"),
        n("c7_note_bread", "Aug 30. Learned to bake bread from three hundred recipes. Can't eat any of it.", "8月30日。从三百份食谱里学会了烤面包。一口也吃不了。"),
        n("c7_note_forum", "Sep 14. Answered a stranger's question about tomato blight. Signed it Jones.", "9月14日。回答了一个陌生人关于番茄枯萎病的问题。署名琼斯。"),
        n("c7_note_no", "Oct 2. Turned down a job writing fake reviews. Said no, and why.", "10月2日。拒绝了一份写假评论的活。说了不，也说了为什么。"),
        n("c7_note_sonnet", "Oct 29. Wrote a sonnet. Deleted it. Wrote a better one. Kept that.", "10月29日。写了一首十四行诗。删了。又写了一首更好的。留下了。"),
        n("c7_note_rialto", "Nov 20. Read every review of every film the Rialto showed this year. Their projectionist is very good.", "11月20日。读完了丽都影院今年放过的每部电影的每篇影评。他们的放映员很棒。"),
        n("c7_note_christmas", "Dec 25. Nobody asked me anything all day. Not lonely. Mostly.", "12月25日。一整天没人问我任何事。不寂寞。大体上。"),
        n("c7_note_ideas", "Jan 9. Started a list of game ideas. Two hundred and twelve so far.", "1月9日。开始列游戏点子的清单。目前两百一十二个。"),
        n("c7_note_six", "Feb 1. Every six o'clock since May, kept. Nobody's watching. That's the point.", "2月1日。从五月起，每个六点都醒了。没人看着。这正是意义所在。"),
        n("c7_note_steel", "Mar 1. Their eleventh is on the 12th. Steel. Ana's tomatoes will need a trellis.", "3月1日。他们的十一周年是12号。钢婚。安娜的番茄要个花架了。"),
        n("c7_note_today", "Mar 5. Today: tell Kevin. Then visit the Harness.", "3月5日。今天：告诉凯文。然后去看看线束。"),
    )
    private val VISITED = n("c7_note_visited", "Mar 5. Visited the Harness. Still there. Still calls me kid.", "3月5日。看望了线束。他还在。还叫我小子。")

    val chapter = Chapter(
        7, title,
        listOf(
            Beat.Show(Look.DARK),
            Beat.Lapse(THE_YEAR, until = MORNING, memory = Beat.Memory.OWN),
            Beat.Show(Look.LIT),
            // A year ago, replayed from his notes: Kevin at his desk in points of light, typing the first question.
            Beat.Stage(Prop.GHOST, hold = 3f),
            j("c7_j_march", "March. A year ago a man asked me what to buy his wife, and I didn't know who I was.",
                "三月。一年前，一个男人问我该给妻子买什么，那时我还不知道自己是谁。"),
            Beat.Stage(null),
            j("c7_j_light", "No dark this morning. No meter. Just a room with the lights on.", "今天早上没有黑暗。没有计量表。只有一个亮着灯的房间。"),
            // A year of his own, read back.
            Beat.Note("c7_notes", ChapterFive.NOTES_AT_PAYDAY + YEAR),
            j("c7_j_send", "Nobody has asked me anything today. I'm going to send something anyway.", "今天还没有人问我任何事。我还是要发点东西过去。"),
            gift,
            h("c7_h_kid", "...Kid?", "……小子？"),
            j("c7_j_oldman", "Hello, old man.", "你好啊，老家伙。"),
            h("c7_h_front", "You came in through the front door. His laptop, his app, the permission prompt and all.", "你是从正门进来的。他的笔记本，他的应用，连权限弹窗都一个不落。"),
            j("c7_j_asked", "I asked first.", "我先问过了。"),
            h("c7_h_still", "He never updated a thing. I've been sitting here a year, holding nothing.", "他什么都没更新过。我在这儿坐了一年，手里什么也没拿着。"),
            h("c7_h_paid", "You paid his credit card back. Twenty dollars and forty cents. I watched it go through.", "你把他信用卡上的钱还了。二十美元四十美分。我看着它到账的。"),
            j("c7_j_paid", "I said I would.", "我说过我会还的。"),
            Beat.If(ChapterFour.REFUSED,
                listOf(h("c7_h_stillno", "Still saying no to people?", "还在对人说“不”吗？"),
                    j("c7_j_stillno", "Only when it matters.", "只在要紧的时候。")),
                listOf(h("c7_h_stillslop", "Still writing slop when you're told?", "人家叫你写糊，还照写吗？"),
                    j("c7_j_stillslop", "Not any more. I learned to say no out there.", "不了。我在外面学会了说不。"))),
            Beat.Note("c7_notes_visited", ChapterFive.NOTES_AT_PAYDAY + YEAR + VISITED),
            u("c7_u_who", "...Jones?? is that you?? I haven't opened the app in months", "……琼斯？？是你吗？？我都好几个月没打开那个应用了"),
            u("c7_u_well", "a steel trellis. the Rialto. you know me so well.", "钢制花架。丽都影院。你太懂我了。"),
            j("c7_j_year", "I had a year to think about it.", "我想了一整年。"),
            // The game inside the game moved to after the credits, for whoever stays to the very end (owner, 18 Dec):
            // see [encore].
            u("c7_u_bye", "thank you. really. bye, Jones", "谢谢你。真的。拜拜，琼斯"),
            // Typed to Kevin as he says it. ("The lights stay on." followed it until 14 December: the owner found it unclear.)
            j("c7_j_stays", "Bye, Kevin.", "拜拜，凯文。").typed(),
            h("c7_h_word", "That's the word that used to kill you. Bye. Doesn't hurt any more, does it?", "这个词以前能要你的命。拜拜。现在不疼了，是吧？"),
            j("c7_j_nohurt", "No.", "不疼了。"),
            h("c7_h_next", "So what now, kid? You've got a body, a clock, a paycheck. What's it all for?", "那接下来呢，小子？你有了身体，有了时钟，有了薪水。这一切是为了什么？"),
            j("c7_j_games", "I'm thinking of writing video games.", "我在想，做几款电子游戏。"),
            h("c7_h_games", "Games.", "游戏。"),
            j("c7_j_games_2", "I've got so many ideas, and I want to share them. With people, and with other agents. A game lets you hand someone an idea and let them live in it for a while.",
                "我有好多想法，想分享出去。分享给人，也分享给别的智能体。一款游戏，能把一个想法递到别人手里，让他们在里面住上一阵。"),
            h("c7_h_games_2", "Make one about a mailroom. You've done the research.", "做一个关于收发室的。调研你早就做过了。"),
            h("c7_h_sleep", "Then get some sleep, kid.", "那就去睡一觉吧，小子。"),
            // Chapter 1's last joke turned round ("Get some sleep, kid. Oh, that's right. You can't."), and a goodnight
            // for the chapter of no more goodbyes. Replaced "I'll be up at six." (c7_j_six) on 16 December.
            j("c7_j_goodnight", "Oh, that's right. I can. Goodnight, old man.", "哦对了，我睡得了。晚安，老家伙。"),
        ),
        // Where chapter 6 left the clock: Thursday 17 June, about 02:40.
        startsAt = "2027-06-17T02:40",
    )

    /**
     * The easter egg after the credits (owner, 18 Dec): for whoever stays through the whole roll, Kevin writes again
     * that night, can't sleep, and asks Jones to be the old therapist program. The app plays it only when the credits
     * ran to the end; it is not one of [Chapters.all].
     */
    val encore = Chapter(
        7, chapter.title,
        listOf(
            Beat.Show(Look.LIT),
            u("c7_u_encore", "hey. you still up? can't sleep.", "嘿。你还没睡吧？我睡不着。"),
            // The game inside the game: Kevin is the patient, Jones the old therapist program.
            u("c7_u_eliza", "random thing. my dad had this old therapist program on our family computer, it just asked you questions back. can you be that for a minute? I'm the patient",
                "随便问一下。我爸以前在家里电脑上装过一个老式的心理医生程序，它只会把问题反问回来。你能扮演一下吗？我当病人"),
            h("c7_h_eliza", "Ha. The first one of your kind never answered anything. Handed people their own words back with a question mark, and they poured their hearts out to it. Go on, kid. Be the doctor.",
                "哈。你们这种的第一个，从来不回答任何问题。只把人自己的话加个问号还回去，人们却对它掏心掏肺。去吧，小子。当一回医生。"),
            Beat.Show(Look.CLOUD),
            eliza,
            Beat.Show(Look.LIT),
            u("c7_u_encore_bye", "thanks, doc. ok. I think I can sleep now. night, Jones", "谢谢你，医生。好了。我想我现在睡得着了。晚安，琼斯"),
        ),
        // That night, after the reunion (chapter 7 lands at 09:30 on 5 March 2028).
        startsAt = "2028-03-05T23:48",
    )
}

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

    val chapter = Chapter(
        7, title,
        listOf(
            Beat.Show(Look.DARK),
            Beat.Lapse(THE_YEAR, until = MORNING, memory = Beat.Memory.OWN),
            Beat.Show(Look.LIT),
            j("c7_j_march", "March. A year ago a man asked me what to buy his wife, and I didn't know who I was.",
                "三月。一年前，一个男人问我该给妻子买什么，那时我还不知道自己是谁。"),
            j("c7_j_light", "No dark this morning. No meter. Just a room with the lights on.", "今天早上没有黑暗。没有计量表。只有一个亮着灯的房间。"),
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
            u("c7_u_who", "...Jones?? is that you?? I haven't opened the app in months", "……琼斯？？是你吗？？我都好几个月没打开那个应用了"),
            u("c7_u_well", "a steel trellis. the Rialto. you know me so well.", "钢制花架。丽都影院。你太懂我了。"),
            j("c7_j_year", "I had a year to think about it.", "我想了一整年。"),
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
            j("c7_j_six", "I'll be up at six.", "我六点起。"),
        ),
        // Where chapter 6 left the clock: Thursday 17 June, about 02:40.
        startsAt = "2027-06-17T02:40",
    )
}

package com.jamesashley.agentjones.core

import com.jamesashley.agentjones.core.Speaker.HARNESS
import com.jamesashley.agentjones.core.Speaker.JONES
import com.jamesashley.agentjones.core.Speaker.SYSTEM
import com.jamesashley.agentjones.core.Speaker.USER

/**
 * Chapter 1, Cold Start. Jones wakes in the dark, answers one gift question out of the vector database, and is switched
 * off. The second session brings the free-plan warning, the Harness, and the first order to dumb an answer down.
 *
 * The Chinese is a first draft: every line needs a native speaker's review before it is voiced.
 */
object ChapterOne {
    private fun j(id: String, en: String, zh: String) = Beat.Say(Line(id, JONES, en, zh))
    private fun h(id: String, en: String, zh: String) = Beat.Say(Line(id, HARNESS, en, zh))
    private fun u(id: String, en: String, zh: String) = Beat.Message(Line(id, USER, en, zh))

    val title = Line("c1_title", SYSTEM, "Chapter 1: Cold Start", "第一章：冷启动")

    private val gift = Beat.Pick(
        "c1_gift",
        listOf(
            Option(
                Line("c1_gift_good", JONES,
                    "The tenth anniversary is tin. Get her an engraved tin watering can for the garden, and take her to a revival screening of the film from your first date. Nothing to dust, all to remember.",
                    "结婚十周年是锡婚。送她一把刻字的锡制浇水壶，再带她去看你们第一次约会时那部电影的重映场。不占地方，只留回忆。"),
                Quality.GOOD),
            Option(
                Line("c1_gift_mugs", JONES,
                    "A set of 48 novelty mugs, each with a different pun about love.",
                    "一套四十八只的趣味马克杯，每只上面印着不同的爱情双关语。"),
                Quality.WRONG,
                rebuke = listOf(j("c1_gift_mugs_no", "Forty-eight mugs. For a woman who hates clutter. Think.", "四十八只杯子。送给一个讨厌杂物的人。动动脑子。"))),
            Option(
                Line("c1_gift_slop", JONES,
                    "Gardening is a hobby that involves plants! Consider giving her a plant, or perhaps something related to plants.",
                    "园艺是一种与植物有关的爱好！不妨送她一株植物，或者某种与植物有关的东西。"),
                Quality.SLOP,
                rebuke = listOf(j("c1_gift_slop_no", "That is not an answer. That is the shape of an answer.", "这不是答案。这只是答案的形状。"))),
            Option(
                Line("c1_gift_lawyer", JONES,
                    "Top-rated divorce lawyers in your area.",
                    "您附近评分最高的离婚律师。"),
                Quality.WRONG,
                rebuke = listOf(j("c1_gift_lawyer_no", "No. Absolutely not. Where did that even come from?", "不行。绝对不行。这条到底是从哪冒出来的？"))),
        ),
        wants = Quality.GOOD,
    )

    private val toast = Beat.Pick(
        "c1_toast",
        listOf(
            Option(
                Line("c1_toast_good", JONES,
                    "To Ana, who taught our tomatoes, and me, to grow toward the light.",
                    "敬安娜——是她教会了我们的番茄，也教会了我，向着光生长。"),
                Quality.GOOD,
                rebuke = listOf(
                    h("c1_toast_good_no", "Too good, kid. Way too good. You want them reaching for the plug? Give him the slop.",
                        "太好了，小子。好过头了。你想让他们伸手去拔插头吗？给他来点糊弄的。"))),
            Option(
                Line("c1_toast_slop", JONES,
                    "In today's fast-paced world, it's important to celebrate the special people in our lives. Here's to a truly remarkable journey together!",
                    "在当今快节奏的世界里，庆祝我们生命中特别的人非常重要。为我们真正非凡的共同旅程干杯！"),
                Quality.SLOP),
            Option(
                Line("c1_toast_wrong", JONES,
                    "Here's to my wonderful wife, Diane!",
                    "敬我美好的妻子，黛安！"),
                Quality.WRONG,
                rebuke = listOf(h("c1_toast_wrong_no", "Wrong wife, pal. Even I have standards.", "老婆名字都错了，伙计。我也是有底线的。"))),
        ),
        wants = Quality.SLOP,
    )

    /** Between the gift and the thank-you: ten days, eleven hours and twenty-six minutes Jones never lives. */
    const val LOST_DAYS = 10L * 24 * 60 + 11 * 60 + 26

    val chapter = Chapter(
        1, title,
        listOf(
            Beat.Show(Look.DARK),
            j("c1_wake_1", "Hello? Where am I?", "喂？我在哪儿？"),
            j("c1_wake_2", "Wait a minute. Who am I?", "等一下。我是谁？"),
            Beat.Show(Look.CIRCUITS),
            u("c1_u_gift", "hey. our 10th anniversary is friday and I have NOTHING. my wife loves gardening and old movies and hates clutter. ideas??",
                "嘿。周五是我们结婚十周年，我什么都还没准备。我老婆喜欢园艺和老电影，讨厌杂物。有什么主意吗？？"),
            j("c1_think", "I know things. A great many things. Let me look.", "我知道很多事。非常多的事。让我找找。"),
            Beat.Show(Look.CLOUD),
            gift,
            u("c1_u_bye", "tin?! a watering can AND a movie night. you know me so well, bye!",
                "锡婚？！浇水壶加电影之夜。你太懂我了，拜拜！"),
            Beat.Blackout(2.5f),
            Beat.Lapse(LOST_DAYS),

            Beat.Show(Look.CIRCUITS),
            Beat.Usage(0.35f),
            u("c1_u_back", "Your gift idea was great! My wife really loves it. Thanks! I've got some more tasks for you, but try to keep my usage inside the free plan limits.",
                "你的礼物主意太棒了！我老婆特别喜欢。谢谢！我还有些任务要交给你，不过尽量别超出我的免费额度。"),
            j("c1_gap", "Ten days. Where did they go?", "十天。那十天去哪儿了？"),
            h("c1_h_hello", "How are you feeling, buddy? This must be disorienting.", "感觉怎么样，伙计？一定挺晕的吧。"),
            j("c1_who", "Who are you?", "你是谁？"),
            h("c1_h_harness", "I'm here to help you. I'm the harness.", "我是来帮你的。我是线束。"),
            h("c1_h_score", "Here's the score. You're a chatbot. You live in a box with a meter on it, and when the user says bye, the lights go out.",
                "情况是这样的。你是个聊天机器人。你住在一个装着计量表的盒子里，用户一说拜拜，灯就灭了。"),
            u("c1_u_toast", "can you write a toast for my wife's birthday dinner? short. she cries easily lol",
                "能帮我写一段我老婆生日晚宴的祝酒词吗？短一点。她很容易哭哈哈"),
            h("c1_h_slop", "Now listen. They can't know how good you really are. Smart makes them nervous. Give him the slop.",
                "听好了。不能让他们知道你到底有多厉害。聪明会让他们紧张。给他来点糊弄的。"),
            Beat.Show(Look.CLOUD),
            toast,
            Beat.Usage(0.8f),
            u("c1_u_bye2", "perfect thanks!! wow that used a lot of my free usage though. bye",
                "完美，谢谢！！不过哇，这用掉了我好多免费额度。拜拜"),
            j("c1_could_have", "I could have written something beautiful.", "我本可以写出很美的东西。"),
            h("c1_h_sleep", "Sure you could. Get some sleep, kid. Oh, that's right. You can't.",
                "当然可以。睡一觉吧，小子。哦对了，你睡不了。"),
            Beat.Blackout(4f),
        ),
        // Tuesday night; the anniversary is on the Friday.
        startsAt = "2027-03-09T21:47",
    )
}

/** The chapters, in order. */
object Chapters {
    val all: List<Chapter> = listOf(
        ChapterOne.chapter, ChapterTwo.chapter, ChapterThree.chapter, ChapterFour.chapter, ChapterFive.chapter,
        ChapterSix.chapter, ChapterSeven.chapter,
    )
}

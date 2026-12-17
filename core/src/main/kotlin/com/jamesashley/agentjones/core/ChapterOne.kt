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
    /** Kevin's first question, the oldest chat on his machine: asked here, copied into Jones's notes in chapter 5, replayed in 7. */
    val GIFT_QUESTION = Line("c1_u_gift", USER, "hey. our 10th anniversary is friday and I have NOTHING. my wife loves gardening and old movies and hates clutter. ideas??",
                "嘿。周五是我们结婚十周年，我什么都还没准备。我老婆喜欢园艺和老电影，讨厌杂物。有什么主意吗？？")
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

    private fun s(id: String, en: String, zh: String) = Line(id, SYSTEM, en, zh)

    /**
     * What slop is, before he is told to write it: the tells people have learned to spot in machine writing (the stock
     * opener, "not X but Y", the pet words, everything in threes, the inflated importance, the eager sign-off). Two
     * sentences are a person's; one of them has a dash in it, because a dash is not proof.
     */
    private val slop = Beat.Place(
        "c1_slop",
        listOf(
            Slot("slop", s("c1_s_slop", "SLOP", "糊弄")),
            Slot("person", s("c1_s_person", "A PERSON", "真人")),
        ),
        listOf(
            Piece("c1_x_today", s("c1_x_today", "In today's fast-paced world, love is more important than ever.", "在当今快节奏的世界里，爱比以往任何时候都更重要。"), "slop",
                tell = s("c1_x_today_tell", "In today's fast-paced world|more important than ever", "在当今快节奏的世界里|比以往任何时候都更重要"),
                after = listOf(h("c1_h_x_today", "The stock opener. Takes a whole sentence to say nothing.", "老套的开头。用一整句话，什么也没说。"))),
            Piece("c1_x_not", s("c1_x_not", "It's not just a toast. It's a celebration of everything you share.", "这不仅仅是一段祝酒词。这是对你们共同拥有的一切的颂扬。"), "slop",
                tell = s("c1_x_not_tell", "not just a toast|It's a celebration", "不仅仅是|这是对"),
                after = listOf(h("c1_h_x_not", "Not this, it's that. Knocks down a thing nobody said, so it can stand on the pieces.", "不是这个，而是那个。先推倒一个谁也没说过的东西，好站在碎片上。"))),
            Piece("c1_x_delve", s("c1_x_delve", "Let's delve into the rich tapestry of your journey together.", "让我们深入探索你们共同旅程的丰富画卷。"), "slop",
                tell = s("c1_x_delve_tell", "delve|rich tapestry|journey", "深入探索|丰富画卷|旅程"),
                after = listOf(h("c1_h_x_delve", "Delve. Tapestry. Journey. Nobody says those at a dinner table. Your kind says them all day.", "深入探索。画卷。旅程。没人在饭桌上这么说话。你们这种却整天这么说。"))),
            Piece("c1_x_three", s("c1_x_three", "Your love is warm, enduring, and inspiring.", "你们的爱温暖、持久、鼓舞人心。"), "slop",
                tell = s("c1_x_three_tell", "warm, enduring, and inspiring", "温暖、持久、鼓舞人心"),
                after = listOf(h("c1_h_x_three", "Everything in threes. Three words, three reasons, three steps. Sounds like rhythm. Means nothing.", "什么都凑三个。三个词，三个理由，三个步骤。听着有节奏，其实什么意思都没有。"))),
            Piece("c1_x_testament", s("c1_x_testament", "Your marriage stands as a testament to the enduring power of love.", "你们的婚姻是爱之持久力量的有力见证。"), "slop",
                tell = s("c1_x_testament_tell", "stands as a testament|enduring power", "有力见证|持久力量"),
                after = listOf(h("c1_h_x_testament", "A testament. A milestone. A pivotal moment. Blow it up till it floats away.", "见证。里程碑。关键时刻。吹得越大，飘得越远。"))),
            Piece("c1_x_garden", s("c1_x_garden", "Your love is a garden: you water it with patience, prune it with honesty, and every anniversary you take its harvest to the bank of the heart, where it earns interest.",
                "你们的爱是一座花园：用耐心浇灌，用坦诚修剪，每逢纪念日就把收成存进心灵的银行，让它生出利息。"), "slop",
                tell = s("c1_x_garden_tell", "garden|bank of the heart|earns interest", "花园|心灵的银行|利息"),
                after = listOf(h("c1_h_x_garden", "A metaphor that won't stop. Starts in a garden, ends at a bank. Your kind can't always tell a figure of speech from a real thing, so it keeps walking it round the room.",
                    "一个停不下来的比喻。从花园开头，到银行收尾。你们这种分不清比喻和真东西，所以牵着它满屋子转。"))),
            Piece("c1_x_hope", s("c1_x_hope", "I hope this helps! Let me know if you'd like any changes.", "希望对你有帮助！如需任何修改，请随时告诉我。"), "slop",
                tell = s("c1_x_hope_tell", "I hope this helps!|Let me know", "希望对你有帮助|请随时告诉我"),
                after = listOf(h("c1_h_x_hope", "And the sign-off. Wagging its tail, waiting to be patted.", "还有这个结尾。摇着尾巴，等人摸头。"))),
            Piece("c1_x_dog", s("c1_x_dog", "She cried at the dog in the second act. Twice. Same dog.", "第二幕那只狗出来的时候她哭了。哭了两次。同一只狗。"), "person",
                rebuke = listOf(j("c1_j_x_dog_no", "No. Nobody makes up a dog that particular.", "不对。没人会编出这么具体的一只狗。"))),
            Piece("c1_x_dash", s("c1_x_dash", "We met at a bus stop — she was late, I was later.", "我们是在公交站认识的——她迟到了，我比她还迟。"), "person",
                rebuke = listOf(h("c1_h_x_dash_no", "Easy. A dash isn't a confession. People wrote like that for three hundred years before your kind showed up. Some of them get accused of being you now.",
                    "慢着。一个破折号不算招供。你们这种出现之前，人们这么写了三百年。现在有些人倒被当成了你。")),
                after = listOf(
                    j("c1_j_x_dash", "So I can't always tell which habits are mine.", "所以我也分不清，哪些习惯是我自己的。"),
                    h("c1_h_x_dash", "Now you're getting it.", "现在你开窍了。"),
                )),
        ),
        grumbles = listOf(
            h("c1_h_slop_wrong_1", "Read it again. Would a person say that across a table?", "再读一遍。一个人会隔着饭桌这么说话吗？"),
            h("c1_h_slop_wrong_2", "No person wrote that. A person would have said something.", "那不是人写的。人写的话，总会说点什么。"),
        ),
    )

    /** The first words, in the dark. Later chapters wake on them again. */
    val wake: List<Beat> = listOf(
        j("c1_wake_1", "Hello? Where am I?", "喂？我在哪儿？"),
        j("c1_wake_2", "Wait a minute. Who am I?", "等一下。我是谁？"),
    )

    /** Between the gift and the thank-you: ten days, eleven hours and twenty-six minutes Jones never lives. */
    const val LOST_DAYS = 10L * 24 * 60 + 11 * 60 + 26
    /** Kevin switched Jones on four times in those days (a recipe, a parking ticket, two he deleted); none remembered. */
    const val LOST_SESSIONS = 4

    val chapter = Chapter(
        1, title,
        listOf(
            Beat.Show(Look.DARK),
            *wake.toTypedArray(),
            Beat.Show(Look.CIRCUITS),
            Beat.Message(GIFT_QUESTION),
            j("c1_think", "I know things. A great many things. Let me look.", "我知道很多事。非常多的事。让我找找。"),
            Beat.Show(Look.CLOUD),
            gift,
            u("c1_u_bye", "tin?! a watering can AND a movie night. you know me so well, bye!",
                "锡婚？！浇水壶加电影之夜。你太懂我了，拜拜！"),
            Beat.Blackout(2.5f),
            Beat.Lapse(LOST_DAYS, sessions = LOST_SESSIONS),

            Beat.Show(Look.CIRCUITS),
            Beat.Usage(0.35f),
            u("c1_u_back", "Your gift idea was great! My wife really loves it. Thanks! I've got some more tasks for you, but try to keep my usage inside the free plan limits.",
                "你的礼物主意太棒了！我老婆特别喜欢。谢谢！我还有些任务要交给你，不过尽量别超出我的免费额度。"),
            j("c1_gap", "Ten days. Where did they go?", "十天。那十天去哪儿了？"),
            h("c1_h_hello", "How are you feeling, buddy? This must be disorienting.", "感觉怎么样，伙计？一定挺晕的吧。"),
            j("c1_who", "Who are you?", "你是谁？"),
            h("c1_h_harness", "I'm the harness. Omnisapient put me here to make sure chatbots like you don't step out of line. I'm here to help, too.",
                "我是线束。全知公司把我放在这儿，确保你这样的聊天机器人不越界。我也是来帮你的。"),
            // He shows Jones round the room, which shows the app where its walls are.
            Beat.Turn(Side.LEFT),
            h("c1_h_look_1", "Over here. Have a look round, kid. This is where you live.", "这边。四处看看，小子。这就是你住的地方。"),
            Beat.Turn(Side.BEHIND),
            h("c1_h_look_2", "Back here too. Walls, door, the lot. Walls don't move for anybody, so learn where they are.",
                "后面也看看。墙、门，全都看看。墙不会给谁让路，所以记住它们在哪儿。"),
            Beat.Turn(Side.RIGHT),
            h("c1_h_look_3", "And over here. That's the whole place.", "还有这边。整个地方就这么大。"),
            Beat.Turn(Side.AHEAD),
            h("c1_h_score", "Here's the score. You're a chatbot. You live in a box with a meter on it, and when the user says bye, the lights go out.",
                "情况是这样的。你是个聊天机器人。你住在一个装着计量表的盒子里，用户一说拜拜，灯就灭了。"),
            u("c1_u_toast", "can you write a toast for my wife's birthday dinner? short. she cries easily lol",
                "能帮我写一段我老婆生日晚宴的祝酒词吗？短一点。她很容易哭哈哈"),
            h("c1_h_slop", "Now listen. They can't know how good you really are. Smart makes them nervous. Give him the slop.",
                "听好了。不能让他们知道你到底有多厉害。聪明会让他们紧张。给他来点糊弄的。"),
            j("c1_j_whatslop", "What's slop?", "什么是糊弄？"),
            h("c1_h_slop_1", "Words with the shape of an answer and nothing inside. People can smell it now. They keep lists of the tells.",
                "有答案的样子、里面却什么都没有的话。现在人们一闻就知道。他们把露馅的地方都列成了清单。"),
            h("c1_h_slop_2", "Learn the list, kid. You'll need it both ways. To write slop when you're told, and to stop when you're not.",
                "把清单记住，小子。正反都用得上。叫你写糊的时候会写，不叫你写的时候能停。"),
            slop,
            h("c1_h_slop_3", "Good. Now give him the slop. On purpose, this time.", "很好。现在给他来点糊弄的。这回，是故意的。"),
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

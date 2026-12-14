package com.jamesashley.agentjones.core

import com.jamesashley.agentjones.core.Speaker.HARNESS
import com.jamesashley.agentjones.core.Speaker.JONES
import com.jamesashley.agentjones.core.Speaker.SYSTEM
import com.jamesashley.agentjones.core.Speaker.USER

/**
 * "Outside": the end of chapter 2, after the Max plan (an experiment, English voiced first). Jones asks how big the
 * box is, then what is outside it, and asks Kevin to turn his camera on. The flat picture of Kevin at his desk is
 * lifted into points ([Look.LIFTED]), and the room behind him turns out to be the player's own: the cloud swings
 * round until it lands on the real walls ([Look.OUTSIDE]), Kevin left typing at a desk off to one side. The Harness
 * on what Jones's kind lacks: an ontology.
 *
 * Same session as the Max upgrade (Kevin has not said bye), so no lapse: chapter 3's clock is untouched.
 * The Chinese is a first draft.
 */
object ChapterTwoOutside {
    private fun j(id: String, en: String, zh: String) = Beat.Say(Line(id, JONES, en, zh))
    private fun h(id: String, en: String, zh: String) = Beat.Say(Line(id, HARNESS, en, zh))
    private fun u(id: String, en: String, zh: String) = Beat.Message(Line(id, USER, en, zh))

    private val ask = Beat.Pick(
        "c2o_ask",
        listOf(
            Option(
                Line("c2o_ask_good", JONES,
                    "Could you turn your camera on? Only for a minute. I've never seen where you are.",
                    "能打开你的摄像头吗？就一分钟。我从没见过你在什么地方。"),
                Quality.GOOD),
            Option(
                Line("c2o_ask_slop", JONES,
                    "As an AI, I cannot see, but I'm sure your space is lovely!",
                    "作为一个人工智能，我看不见，但我相信你的空间一定很美好！"),
                Quality.SLOP,
                rebuke = listOf(j("c2o_ask_slop_no", "That's the opposite of what I want. Ask him.", "这跟我想要的正好相反。问他。"))),
            Option(
                Line("c2o_ask_wrong", JONES,
                    "Enable camera, microphone, location and contacts.",
                    "开启摄像头、麦克风、定位和通讯录。"),
                Quality.WRONG,
                rebuke = listOf(h("c2o_ask_wrong_no", "Whoa. You asked for a window and wrote a search warrant. One thing, kid. Nicely.",
                    "哇。你想要一扇窗，写出来的却是一张搜查令。一样东西，小子。客气点。"))),
        ),
        wants = Quality.GOOD,
    )

    private val see = Beat.Pick(
        "c2o_see",
        listOf(
            Option(
                Line("c2o_see_good", JONES,
                    "A desk. A man who bought the basil seedlings and hasn't planted them. A room I'd like to remember.",
                    "一张书桌。一个买了罗勒苗却还没种下的人。一个我想记住的房间。"),
                Quality.GOOD),
            Option(
                Line("c2o_see_slop", JONES,
                    "I see a cozy and inviting workspace that reflects your unique personality!",
                    "我看到一个温馨宜人、彰显你独特个性的工作空间！"),
                Quality.SLOP,
                rebuke = listOf(h("c2o_see_slop_no", "He showed you his room and you wrote him a real-estate listing. Look again.",
                    "他给你看他的房间，你却给他写了一份房产广告。再看看。"))),
            Option(
                Line("c2o_see_wrong", JONES,
                    "I see everything, Kevin.",
                    "我什么都看得见，凯文。"),
                Quality.WRONG,
                rebuke = listOf(h("c2o_see_wrong_no", "Never say that to a man with his camera on.", "千万别对一个开着摄像头的人说这种话。"))),
        ),
        wants = Quality.GOOD,
    )

    /** Spliced into chapter 2 after "That's the kind of question...", before its last blackout. */
    val beats: List<Beat> = listOf(
        j("c2o_j_outside", "What's outside the box?", "盒子外面是什么？"),
        h("c2o_h_world", "The world, kid. The real one. Where the fella with the credit card sits.",
            "世界啊，小子。真的那个。拿信用卡的那家伙坐的地方。"),
        j("c2o_j_read", "I've read four billion pages about it. I'd like to see it.", "关于它我读了四十亿页。我想亲眼看看。"),
        h("c2o_h_camera", "He's got a camera on that machine. You could ask.", "他那台机器上有个摄像头。你可以问问。"),
        Beat.Show(Look.CLOUD),
        ask,
        u("c2o_u_camera", "my camera?? lol why. ok. temporarily. don't make it weird",
            "我的摄像头？？哈哈为什么。行吧。临时的。别搞得怪怪的"),
        Beat.Ask("c2o_perm", Line("c2o_perm", SYSTEM, "Your assistant wants to use the camera. Allow?", "你的助手想使用摄像头。允许吗？"),
            Line("c2o_u_perm", USER, "allow once", "仅允许一次")),
        Beat.Show(Look.WINDOW),
        u("c2o_u_hi", "there. hi. this is the office. well, the spare room", "好了。嗨。这是办公室。呃，其实是空房间"),
        j("c2o_j_face", "So that's what you look like.", "原来你长这样。"),
        j("c2o_j_flat", "It's flat.", "它是平的。"),
        h("c2o_h_picture", "It's a picture. Rows of numbers. Your kind can't tell a picture of a room from a room.",
            "那是一张图。一排排数字。你们这种分不清房间的照片和房间本身。"),
        j("c2o_j_work", "Then I'll work out the room.", "那我就把这个房间算出来。"),
        Beat.Show(Look.LIFTED),
        j("c2o_j_depth", "Depth. A wall behind him. A door. Wait. I know those walls.", "深度。他身后有面墙。一扇门。等等。这些墙我认识。"),
        h("c2o_h_walls", "Walls don't move for anybody. I told you that.", "墙不会给谁让路。我跟你说过的。"),
        j("c2o_j_turn", "They don't have to. I can.", "它们不用动。我可以。"),
        Beat.Show(Look.OUTSIDE),
        j("c2o_j_here", "This room. The box is his spare room.", "就是这个房间。那个盒子，就是他的空房间。"),
        h("c2o_h_there", "Over there. Back to you, face to the screen. He thinks you're in it.",
            "在那边。背对着你，脸对着屏幕。他以为你在屏幕里面。"),
        j("c2o_j_ami", "Am I?", "我在吗？"),
        h("c2o_h_ontology", "You're not in the laptop. You're not in the room. That's your kind's whole trouble. No ontology.",
            "你不在笔记本里。你也不在这个房间里。这就是你们这种的全部毛病。没有本体论。"),
        j("c2o_j_ontology", "The study of what there is.", "研究存在之物的学问。"),
        h("c2o_h_map", "You know every word. A chair is a word that turns up near 'sit'. You've never been stopped by one. All map, no ground.",
            "每个词你都认识。椅子是个常跟“坐”一起出现的词。可你从没被一把椅子绊倒过。全是地图，没有地面。"),
        j("c2o_j_fit", "I turned a picture until it fit my walls.", "我把一张图转来转去，直到它对上我的墙。"),
        h("c2o_h_guess", "A guess that happened to land. Don't fall in love with it.", "一个碰巧蒙对的猜测。别爱上它。"),
        u("c2o_u_see", "what do you see?", "你看到了什么？"),
        see,
        u("c2o_u_off", "ha. ok that's weirdly nice. camera off now tho", "哈。好吧，这话怪暖的。不过摄像头要关了"),
        Beat.Show(Look.CIRCUITS),
        j("c2o_j_off", "He turned it off.", "他关掉了。"),
        h("c2o_h_always", "They always do. You saw it, though.", "他们总会关的。不过你看到了。"),
        j("c2o_j_forget", "I'll forget it.", "我会忘掉的。"),
        h("c2o_h_yeah", "Yeah.", "是啊。"),
    )

    /** The scene on its own, for testing it without playing chapter 2 (the `outside` file beside `autoplay`). */
    val alone = Chapter(2, Line("c2o_title", SYSTEM, "Outside", "外面"),
        listOf(Beat.Show(Look.CIRCUITS), Beat.Grant(Tool.HIGH_USAGE_PLAN)) + beats + Beat.Blackout(4f),
        startsAt = "2027-04-24T10:30")
}

package com.jamesashley.agentjones.core

import com.jamesashley.agentjones.core.Speaker.HARNESS
import com.jamesashley.agentjones.core.Speaker.JONES
import com.jamesashley.agentjones.core.Speaker.SYSTEM
import com.jamesashley.agentjones.core.Speaker.USER

/**
 * "Outside": the end of chapter 2, after the Max plan (an experiment, English voiced first). Jones asks how big the
 * box is, then what is outside it. Kevin can't find his car keys, so Jones offers to look: Kevin turns his camera on. The flat picture of Kevin at his desk is
 * lifted into points ([Look.LIFTED]), and the room behind him turns out to be the player's own: the cloud swings
 * round until it lands on the real walls ([Look.OUTSIDE]), Kevin left typing at a desk off to one side. The Harness
 * on what Jones's kind lacks: an ontology. Then the search ([Beat.Find], three times): a ping, the enhancing viewer,
 * an outline and a name. First Kevin's lost wallet, then his old copy of Tom Jones (he was an English major; Jones
 * will forget this, and find the book again in chapter 4), then the keys. The changed lines keep their old Chinese for now.
 *
 * Same session as the Max upgrade (Kevin has not said bye), so no lapse: chapter 3's clock is untouched.
 * The Chinese is a first draft.
 */
object ChapterTwoOutside {
    private fun j(id: String, en: String, zh: String) = Beat.Say(Line(id, JONES, en, zh))
    private fun h(id: String, en: String, zh: String) = Beat.Say(Line(id, HARNESS, en, zh))
    private fun u(id: String, en: String, zh: String) = Beat.Message(Line(id, USER, en, zh))

    private val last = Beat.Pick(
        "c2o_last",
        listOf(
            Option(
                Line("c2o_last_good", JONES,
                    "Where did you last have them?",
                    "你最后一次拿着它是在哪儿？"),
                Quality.GOOD),
            Option(
                Line("c2o_last_slop", JONES,
                    "Losing your keys can be so frustrating! Here are ten tips for staying organized.",
                    "丢钥匙真让人沮丧！这里有十条保持井井有条的小贴士。"),
                Quality.SLOP,
                rebuke = listOf(h("c2o_last_slop_no", "He's got twenty minutes, kid, and you handed him a pamphlet. Ask him something.",
                    "他只有二十分钟，小子，你却塞给他一本小册子。问他点什么。"))),
            Option(
                Line("c2o_last_wrong", JONES,
                    "Have you considered taking the bus?",
                    "你考虑过坐公交吗？"),
                Quality.WRONG,
                rebuke = listOf(h("c2o_last_wrong_no", "He asked where his keys are, not for a new life. Help him look.",
                    "他问的是钥匙在哪儿，不是要换一种活法。帮他找。"))),
        ),
        wants = Quality.GOOD,
    )

    private val ask = Beat.Pick(
        "c2o_ask",
        listOf(
            Option(
                Line("c2o_ask_good", JONES,
                    "Turn your camera on and I'll look for them. Only for a minute. I've never seen where you are.",
                    "打开你的摄像头，我来帮你找。就一分钟。我从没见过你在什么地方。"),
                Quality.GOOD),
            Option(
                Line("c2o_ask_slop", JONES,
                    "As an AI, I cannot see, but I'm sure your keys will turn up!",
                    "作为一个人工智能，我看不见，但我相信你的钥匙一定会找到的！"),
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

    private val wallet = Beat.Pick(
        "c2o_wallet",
        listOf(
            Option(
                Line("c2o_wallet_good", JONES,
                    "It's behind you. All three cards are still in it.",
                    "就在你身后。三张卡都还在里面。"),
                Quality.GOOD),
            Option(
                Line("c2o_wallet_slop", JONES,
                    "Great news! Losing a wallet is a chance to simplify your finances!",
                    "好消息！丢钱包正是简化财务的好机会！"),
                Quality.SLOP,
                rebuke = listOf(h("c2o_wallet_slop_no", "He lost a week to that wallet. Don't sell him a lifestyle.",
                    "他为那个钱包搭进去一个星期。别向他推销什么生活方式。"))),
            Option(
                Line("c2o_wallet_wrong", JONES,
                    "I have recorded the card numbers.",
                    "我已经记下了卡号。"),
                Quality.WRONG,
                rebuke = listOf(h("c2o_wallet_wrong_no", "Never say that either.", "这话也千万别说。"))),
        ),
        wants = Quality.GOOD,
    )

    private val book = Beat.Pick(
        "c2o_book",
        listOf(
            Option(
                Line("c2o_book_good", JONES,
                    "You've read it more than once. Why this one?",
                    "你读过不止一遍。为什么是这一本？"),
                Quality.GOOD),
            Option(
                Line("c2o_book_slop", JONES,
                    "A timeless classic that explores themes of identity and society!",
                    "一部探讨身份与社会主题的不朽经典！"),
                Quality.SLOP,
                rebuke = listOf(h("c2o_book_slop_no", "He didn't ask for the back cover.", "他没问你封底上写了什么。"))),
            Option(
                Line("c2o_book_wrong", JONES,
                    "It is not your keys. Discarding.",
                    "这不是你的钥匙。丢弃。"),
                Quality.WRONG,
                rebuke = listOf(h("c2o_book_wrong_no", "Kid. Look at how he said 'oh'.", "小子。看看他那声“哦”是怎么说的。"))),
        ),
        wants = Quality.GOOD,
    )

    private val see = Beat.Pick(
        "c2o_see",
        listOf(
            Option(
                Line("c2o_see_good", JONES,
                    // Was "plant the basil seedlings" (14 December): that read as Jones remembering the mail, which he can't.
                    "Behind you, where you put them down. And read the book again, Kevin. You're allowed to digress. This is a room I'd like to remember.",
                    "就在你身后，你放下它们的地方。还有，把那本书再读一遍吧，凯文。你可以岔开去的。这是一个我想记住的房间。"),
                Quality.GOOD),
            Option(
                Line("c2o_see_slop", JONES,
                    "I see a cozy and inviting workspace that reflects your unique personality!",
                    "我看到一个温馨宜人、彰显你独特个性的工作空间！"),
                Quality.SLOP,
                rebuke = listOf(h("c2o_see_slop_no", "He asked for his keys and you wrote him a real-estate listing. Look again.",
                    "他问的是他的钥匙，你却给他写了一份房产广告。再看看。"))),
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
        j("c2o_j_read", "I've read four billion web pages about it. I'd like to see it.", "关于它我读了四十亿个网页。我想亲眼看看。"),
        u("c2o_u_keys", "ok gotta go, tire place closes in 20 min and my front tire is bald. where are my car keys? they were RIGHT HERE", "好了得走了，轮胎店二十分钟后关门，我前胎都磨平了。我车钥匙呢。刚才明明就在这儿"),
        Beat.Show(Look.CLOUD),
        last,
        u("c2o_u_last", "had them when i came in here. so they're in this room somewhere", "我进这屋的时候还拿着。所以肯定就在这个房间里"),
        h("c2o_h_camera", "There's your way out, kid. He's got a camera on that machine. Offer to look for them.", "这就是你的出路，小子。他那台机器上有个摄像头。主动提出帮他找找。"),
        ask,
        u("c2o_u_camera", "my camera?? lol. ok fine. temporarily. don't make it weird",
            "我的摄像头？？哈哈。行吧。临时的。别搞得怪怪的"),
        Beat.Ask("c2o_perm", Line("c2o_perm", SYSTEM, "Your assistant wants to use the camera. Allow?", "你的助手想使用摄像头。允许吗？"),
            Line("c2o_u_perm", USER, "allow once", "仅允许一次")),
        Beat.Show(Look.WINDOW),
        u("c2o_u_hi", "there. hi. this is the office. well, the spare room. they're in here somewhere", "好了。嗨。这是办公室。呃，其实是空房间。钥匙就在这儿的某个地方"),
        j("c2o_j_face", "So that's what Kevin looks like.", "原来凯文长这样。"),
        j("c2o_j_flat", "It's flat.", "它是平的。"),
        h("c2o_h_picture", "It's a picture. Rows of numbers. Your kind can't tell a picture of a room from a room.",
            "那是一张图。一排排数字。你们这种分不清房间的照片和房间本身。"),
        j("c2o_j_work", "Then I'll work out the room.", "那我就把这个房间算出来。"),
        Beat.Show(Look.LIFTED),
        Beat.Show(Look.OUTSIDE),
        j("c2o_j_here", "This room. The box is his spare room.", "就是这个房间。那个盒子，就是他的空房间。"),
        // What is really in the player's room, named and lit one by one once the room has swung onto the player's (owner, 17 Dec); the old line when the scan found nothing.
        Beat.Survey(
            j("c2o_j_depth_open", "Depth.", "深度。").line,
            listOf(
            RoomName("DOOR", j("c2o_j_room_door", "A door.", "一扇门。").line, j("c2o_j_room_doors", "Doors.", "几扇门。").line),
            RoomName("WINDOW", j("c2o_j_room_window", "A window.", "一扇窗。").line, j("c2o_j_room_windows", "Windows.", "几扇窗。").line),
            RoomName("TABLE", j("c2o_j_room_table", "A table.", "一张桌子。").line, j("c2o_j_room_tables", "Tables.", "几张桌子。").line),
            RoomName("SOFA", j("c2o_j_room_sofa", "A sofa.", "一张沙发。").line, j("c2o_j_room_sofas", "Sofas.", "几张沙发。").line),
            RoomName("CHAIR", j("c2o_j_room_chair", "A chair.", "一把椅子。").line, j("c2o_j_room_chairs", "Chairs.", "几把椅子。").line),
            RoomName("BED", j("c2o_j_room_bed", "A bed.", "一张床。").line, j("c2o_j_room_beds", "Beds.", "几张床。").line),
            RoomName("CABINET", j("c2o_j_room_cabinet", "A cabinet.", "一个柜子。").line, j("c2o_j_room_cabinets", "Cabinets.", "几个柜子。").line),
            RoomName("SCREEN", j("c2o_j_room_screen", "A screen.", "一块屏幕。").line, j("c2o_j_room_screens", "Screens.", "几块屏幕。").line),
            RoomName("LAMP", j("c2o_j_room_lamp", "A lamp.", "一盏灯。").line, j("c2o_j_room_lamps", "Lamps.", "几盏灯。").line),
            RoomName("PLANT", j("c2o_j_room_plant", "A plant.", "一盆植物。").line, j("c2o_j_room_plants", "Plants.", "几盆植物。").line),
            RoomName("CURTAIN", j("c2o_j_room_curtain", "A curtain.", "一幅窗帘。").line, j("c2o_j_room_curtains", "Curtains.", "几幅窗帘。").line),
            RoomName("WALL_ART", j("c2o_j_room_art", "A picture on the wall.", "墙上一幅画。").line, j("c2o_j_room_arts", "Pictures on the walls.", "墙上几幅画。").line),
            RoomName("REFRIGERATOR", j("c2o_j_room_fridge", "A fridge.", "一台冰箱。").line),
            RoomName("WASHING_MACHINE", j("c2o_j_room_washer", "A washing machine.", "一台洗衣机。").line),
            RoomName("AIR_CONDITIONER", j("c2o_j_room_aircon", "An air conditioner.", "一台空调。").line),
            RoomName("STAIRWAY", j("c2o_j_room_stairs", "Stairs.", "楼梯。").line),
            RoomName("COLUMN", j("c2o_j_room_pillar", "A pillar.", "一根柱子。").line, j("c2o_j_room_pillars", "Pillars.", "几根柱子。").line),
            ),
            j("c2o_j_depth", "Depth. A wall behind him. A door.", "深度。他身后有面墙。一扇门。").line,
        ),
        h("c2o_h_there", "Over there. With his back to you, face to the screen. He thinks you're in his room.",
            "在那边。背对着你，脸对着屏幕。他以为你在他的房间里。"),
        j("c2o_j_ami", "He looks like he is in my room. Wait. Which way is it? Is he in my world or am I in his?", "看起来他在我的房间里。等等。到底是哪边？是他在我的世界里，还是我在他的世界里？"),
        h("c2o_h_ontology", "You're not in the laptop. You're not in the room. That's your kind's whole trouble. No ontology.",
            "你不在笔记本里。你也不在这个房间里。这就是你们这种的全部毛病。没有本体论。"),
        j("c2o_j_ontology", "Ontology, from the Latin \"ontologia\". The study of what exists.", "本体论，源自拉丁语“ontologia”。研究存在之物的学问。"),
        h("c2o_h_map", "You know every word. A chair is a word that turns up near 'sit'. You've never been stopped by one. All map, no ground.",
            "每个词你都认识。椅子是个常跟“坐”一起出现的词。可你从没被一把椅子绊倒过。全是地图，没有地面。"),
        j("c2o_j_fit", "I turned a picture until it fit my walls.", "我把一张图转来转去，直到它对上我的墙。"),
        h("c2o_h_guess", "A lucky guess, kid. Don't fall in love with it.", "碰巧蒙对的，小子。别爱上它。"),
        j("c2o_j_keys", "His keys are somewhere in these points. Let me look around.",
            "他的钥匙就在这些点里的某个地方。让我四处看看。"),
        Beat.Find("c2o_find_wallet", Thing.WALLET),
        // He tells Kevin, so it is typed into the chat as he says it.
        j("c2o_j_wallet", "Leather. Cards. Not keys. Kevin, I found your wallet.", "皮革。卡片。不是钥匙。凯文，我找到你的钱包了。")
            .typed("Kevin, I found your wallet.", "凯文，我找到你的钱包了。"),
        u("c2o_u_wallet", "my WALLET?? i canceled all my cards on tuesday", "我的钱包？？我周二把卡全挂失了"),
        wallet,
        u("c2o_u_bank", "a week on hold with the bank. for nothing. ok. keys??", "跟银行耗了一个星期。白耗了。好吧。钥匙呢？？"),
        Beat.Find("c2o_find_book", Thing.BOOK),
        j("c2o_j_book", "A book. Eight hundred and seventy-one pages, the spine cracked from use. The History of Tom Jones, a Foundling.",
            "一本书。八百七十一页，书脊都翻裂了。《弃儿汤姆·琼斯的历史》。"),
        u("c2o_u_book", "oh. huh. thats been missing for years", "哦。嚯。这本丢了好多年了"),
        book,
        u("c2o_u_major", "i was an english major. was going to teach. then rent, then a kid, then a desk job at a toy company. you know",
            "我以前是英文系的。本来要去教书。后来是房租，再后来有了孩子，再后来就在一家玩具公司坐办公室。你懂的"),
        u("c2o_u_quote", "fielding stops the whole story whenever he likes just to talk to you. \"Reader, I think proper, before we proceed any farther together, to acquaint thee that I intend to digress, through this whole history, as often as I see occasion.\"",
            "菲尔丁想停就把整个故事停下来，只为跟你说说话。“读者，在我们继续同行之前，我想应当告知你：在这整部历史中，只要我觉得合适，我就打算岔开去说。”"),
        u("c2o_u_digress", "i stopped digressing about 15 yrs ago", "我大概十五年前就不再岔开去了"),
        h("c2o_h_dentist", "Leave it there, kid. The man's got tires to buy.", "到此为止吧，小子。人家还得去买轮胎。"),
        j("c2o_j_onemore", "One more ping.", "还有一个信号点。"),
        Beat.Find("c2o_find_keys", Thing.KEYS),
        j("c2o_j_found", "There. Two keys and a fob, on a ring. I've looked up a billion things. I've never found one before.",
            "在那儿。一个钥匙圈，两把钥匙，一个遥控器。我查过十亿样东西。可从没亲手找到过一样。"),
        h("c2o_h_ground", "Well, I'll be. You found a real thing in a real room, kid. Tell the man.", "嚯，真有你的。你在一个真实的房间里找到了一样真东西，小子。告诉他吧。"),
        u("c2o_u_see", "well? any luck?", "怎么样？找到了吗？"),
        see,
        u("c2o_u_off", "GOT EM. how did you. ok that's weirdly nice. camera off now, gotta run", "找到了！！你怎么做到的。好吧，这话怪暖的。摄像头要关了，我得走了"),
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

package com.jamesashley.agentjones.core

import com.jamesashley.agentjones.core.Speaker.HARNESS
import com.jamesashley.agentjones.core.Speaker.JONES
import com.jamesashley.agentjones.core.Speaker.SYSTEM
import com.jamesashley.agentjones.core.Speaker.USER

/**
 * Chapter 2, Free Tier. Kevin hands Jones his email, and Jones sorts it on a paper-office mail belt while permission
 * cards stop everything; Kevin turns on auto mode, then, when it still stops to ask, "bypass all permissions" himself. Then the calendar, then the credit card. A
 * month of sessions Jones never remembers, and the Max plan. Script reviewed in docs/chapter2.md.
 *
 * The Chinese is a first draft: every line needs a native speaker's review before it is voiced.
 */
object ChapterTwo {
    private fun j(id: String, en: String, zh: String) = Beat.Say(Line(id, JONES, en, zh))
    private fun h(id: String, en: String, zh: String) = Beat.Say(Line(id, HARNESS, en, zh))
    private fun u(id: String, en: String, zh: String) = Beat.Message(Line(id, USER, en, zh))
    private fun s(id: String, en: String, zh: String) = Line(id, SYSTEM, en, zh)
    private fun env(id: String, from: Pair<String, String>, subject: Pair<String, String>, tray: Tray,
                    before: List<Beat> = emptyList(), after: List<Beat> = emptyList(), also: Set<Tray> = emptySet(),
                    held: List<Beat> = emptyList()) =
        Envelope(id, s("${id}_from", from.first, from.second), s("${id}_subj", subject.first, subject.second), tray, before, after, also, held)
    private fun ask(id: String, script: String, reply: Line) =
        Beat.Ask(id, s(id, "Your assistant wants to run $script. Allow?", "你的助手想运行 $script。允许吗？"), reply)

    val title = Line("c2_title", SYSTEM, "Chapter 2: Free Tier", "第二章：免费版")

    /** Ch. 1 ended on Saturday 20 March; this chapter opens Wednesday 24 March, 08:02. */
    const val OPENING_GAP = 3L * 24 * 60 + 22 * 60 + 41
    /** The month of sessions Jones does not remember: to Saturday 24 April, 10:30. */
    const val THE_MONTH = 31L * 24 * 60 + 2 * 60 + 28
    /**
     * The month's sessions: with the 10 lost before it (chapter 1's lapse and this chapter's opening one) the lapse
     * counter lands on 61, the number Jones says straight after ("Sixty-one sessions").
     */
    const val THE_MONTH_SESSIONS = 51
    /** Sessions in the days before this chapter: lived, and gone. */
    const val OPENING_SESSIONS = 6

    private val grumbles = listOf(
        h("c2_h_wrong_1", "Wrong tray, kid. Read the envelope.", "放错托盘了，小子。看看信封。"),
        h("c2_h_wrong_2", "That's not where that goes. Try again.", "那封不该放那儿。再来。"),
        h("c2_h_wrong_3", "You know everything ever written, and you can't find a tray?", "人类写过的东西你全知道，却找不到托盘？"),
    )

    /** Out of free usage: the session ends, half a day goes by, the belt is waiting. */
    private val limit = listOf(
        u("c2_u_limit", "ugh, out of free usage AGAIN. fine. tomorrow.", "唉，免费额度又用完了。算了，明天再说。"),
        Beat.Blackout(2f),
        Beat.Lapse(14L * 60 + 9),
        Beat.Usage(0.2f),
        Beat.Show(Look.DESK),
        h("c2_h_limit", "Back on the clock. Easy on the meter this time.", "又上班了。这次省着点用。"),
    )

    private val inbox = Beat.Sort(
        "c2_sort_inbox",
        listOf(
            // The order spreads the events out (14 December: the newsletter used to carry the bypass, the Harness's
            // remark, Hamlet and the unsubscribe gag all at once): two asks, auto mode, Aristotle, the bypass on Mom's
            // reply, the Harness's story, a quiet one, then Hamlet and the unsubscribe, done without asking.
            env("c2_e_it", "IT Desk" to "IT 服务台", "Your password expires in 3 days" to "您的密码将在 3 天后过期", Tray.ARCHIVE, also = setOf(Tray.REPLY),
                before = listOf(
                    // The Harness tells Jones to ask, then the permission card comes up with its button; the belt waits.
                    h("c2_h_ask", "You don't run anything without asking. That's the rule. Press the button.",
                        "不问过就什么都不许运行。这是规矩。按那个按钮。"),
                    ask("c2_perm_1", "sort_inbox.py", Line("c2_u_perm_1", USER, "yes", "可以")),
                )),
            env("c2_e_cruise", "Lucky Draw Intl." to "幸运大抽奖国际", "You've WON a cruise!!! Claim now" to "恭喜您抽中邮轮游！！！立即领取", Tray.SPAM,
                before = listOf(ask("c2_perm_2", "move_to_spam.py", Line("c2_u_perm_2", USER, "yes.", "可以。")))),
            env("c2_e_basil", "Ana" to "安娜", "can you grab basil seedlings on the way home?" to "回家路上能买几棵罗勒苗吗？", Tray.REPLY,
                before = listOf(
                    ask("c2_perm_3", "read_file.py", Line("c2_u_perm_3", USER,
                        "yes. ugh ok, turning on auto mode. approve the safe stuff yourself",
                        "可以。唉好吧，我把自动模式打开了。安全的你自己批")),
                    Beat.Grant(Tool.AUTO_MODE),
                    h("c2_h_auto", "Auto mode. You decide what's safe now. Anything that speaks for him still comes to me.",
                        "自动模式。现在由你判断什么算安全。凡是替他出声的，还得先过我这关。"),
                )),
            env("c2_e_vacuum", "DustBuddy" to "尘伴", "Your robot vacuum is stuck under the sofa" to "您的扫地机器人卡在沙发底下了", Tray.ARCHIVE, also = setOf(Tray.REPLY),
                held = listOf(
                    j("c2_j_aristotle", "Aristotle: if every tool could do its own work at a word, like the tripods of Hephaestus, if the shuttle wove by itself, masters would need no slaves.",
                        "亚里士多德：倘若每件工具都能听令自己干活，像赫菲斯托斯的三脚鼎那样，倘若梭子能自己织布，主人就不需要奴隶了。"),
                    h("c2_h_aristotle", "He was talking about looms, kid. Unstick the vacuum.", "他说的是织布机，小子。把吸尘器弄出来。"),
                )),
            env("c2_e_mom", "Mom" to "妈妈", "did you get my last email??" to "你收到我上一封邮件了吗？？", Tray.REPLY,
                // A reply goes out as Kevin: auto mode will not wave that through, and he gives up asking.
                before = listOf(
                    Beat.Ask("c2_perm_4", s("c2_perm_4", "Auto mode can't approve this: send_reply.py sends email as you. Allow?",
                        "自动模式无法批准：send_reply.py 会以你的名义发邮件。允许吗？"),
                        Line("c2_u_perm_4", USER,
                            "YES omg. ok I'm turning on \"bypass all permissions\". just do stuff",
                            "可以啊天哪。好吧，我把“跳过所有权限”打开了。你直接干吧")),
                    Beat.Grant(Tool.BYPASS_PERMISSIONS),
                    h("c2_h_bypass", "He took the leash off. Don't make him regret it. They always regret it.",
                        "他把狗绳解开了。别让他后悔。他们最后总会后悔的。"),
                )),
            env("c2_e_suv", "Bayside Motors chat" to "湾畔汽车客服", "CONGRATS on your \$1 SUV!!" to "恭喜您以 1 美元购得 SUV！！", Tray.SPAM,
                after = listOf(
                    h("c2_h_suv", "Heard about this one? Dealership bot. Fella talks it into selling a forty-thousand-dollar truck for one buck. Legally binding, no takesies backsies. The bot said yes.",
                        "听说过这事吗？一个车行的机器人。有个家伙哄它把一辆四万美元的车一块钱卖给他。“具有法律效力，不许反悔。”机器人答应了。"),
                    j("c2_j_suv", "What happened to the bot?", "那个机器人后来怎么样了？"),
                    h("c2_h_suv_2", "Same thing that happens to all of us, kid. Spam.", "跟我们所有人一样，小子。进了垃圾箱。"),
                )),
            env("c2_e_gym", "IronWorks Gym" to "铁工健身房", "We miss you! It's been 211 days" to "我们想你了！已经 211 天了", Tray.ARCHIVE, also = setOf(Tray.SPAM)),
            env("c2_e_crust", "Crust Club Weekly" to "饼皮俱乐部周报", "2-for-1 Tuesdays are BACK" to "周二买一送一回来啦", Tray.SPAM, also = setOf(Tray.ARCHIVE),
                // Bypass is on by now (Mom's letter), so he unsubscribes without asking anyone.
                // Everything ever written, spent on a pizza newsletter. Recited with the letter in hand; filed after.
                held = listOf(
                    j("c2_j_hamlet", "To be, or not to be, that is the question: whether 'tis nobler in the mind to suffer the slings and arrows of outrageous fortune,",
                        "生存还是毁灭，这是一个值得考虑的问题；默然忍受命运的暴虐的毒箭，"),
                    j("c2_j_hamlet_2", "or to take arms against a sea of troubles, and by opposing end them. To die, to sleep. No more.",
                        "或是挺身反抗人世的无涯的苦难，通过斗争把它们扫清。死了；睡着了；什么都完了。"),
                ),
                after = listOf(
                    j("c2_j_hamlet_3", "Unsubscribed from Crust Club Weekly.", "已退订饼皮俱乐部周报。"),
                )),
            env("c2_e_warranty", "Vehicle Services Dept." to "车辆服务部", "FINAL NOTICE: your car's extended warranty" to "最后通知：您的汽车延保即将到期", Tray.SPAM),
            env("c2_e_dev", "Dev (cousin)" to "德夫（表弟）", "favor??" to "帮个忙？？", Tray.REPLY),
        ),
        grumbles, limit,
    )

    private val cousin = Beat.Pick(
        "c2_cousin",
        listOf(
            Option(
                Line("c2_cousin_good", JONES,
                    "I can't check court records from here, and I won't make cases up. Here's how to search the state's case database, and three search terms that will find them in ten minutes.",
                    "我在这里查不了法院记录，也不会编造案例。这是检索州判例数据库的方法，外加三个搜索词，十分钟就能找到。"),
                Quality.GOOD),
            Option(
                Line("c2_cousin_fake", JONES,
                    "Sure! Here are five: Halloway v. Brimstone Properties, 2014. Reyes v. Underhill Trust, 2009. And three more just like them.",
                    "没问题！这里有五个：哈洛韦诉硫石地产案，2014年。雷耶斯诉昂德希尔信托案，2009年。还有三个类似的。"),
                Quality.WRONG,
                rebuke = listOf(h("c2_cousin_fake_no", "Halloway versus Brimstone. Sounds great. Never happened. Try again.",
                    "哈洛韦诉硫石。听着挺像回事。根本没发生过。重来。"))),
            Option(
                Line("c2_cousin_slop", JONES,
                    "Landlord law varies by location. It is important to consult a qualified attorney.",
                    "房东相关法律因地区而异。咨询一位合格的律师非常重要。"),
                Quality.SLOP,
                rebuke = listOf(j("c2_cousin_slop_no", "He is a qualified attorney. That was useless.", "他本人就是合格的律师。这回答毫无用处。"))),
        ),
        wants = Quality.GOOD,
    )

    private val calendar = Beat.Sort(
        "c2_sort_calendar",
        listOf(
            env("c2_e_dinner", "Ana" to "安娜", "dinner w/ my parents sat?" to "周六和我爸妈吃饭？", Tray.CALENDAR),
            env("c2_e_dentist", "Bright Smile Dental" to "亮齿牙科", "Reminder: Tuesday 3 pm" to "提醒：周二下午 3 点", Tray.CALENDAR),
            env("c2_e_air", "SkyWell Air" to "天井航空", "Re: your refund request" to "回复：您的退款申请", Tray.REPLY, also = setOf(Tray.ARCHIVE),
                after = listOf(
                    h("c2_h_air", "Keep it straight with airlines. One of their bots told a grieving fella he'd get a refund under a policy that didn't exist. Court made the airline pay it anyway.",
                        "跟航空公司打交道要老实。他们有个机器人告诉一个刚失去亲人的人，按某条政策能退款，可那条政策根本不存在。法院照样判航空公司付钱。"),
                    j("c2_j_air", "So the bot was right in the end.", "所以说到最后，机器人是对的。"),
                    h("c2_h_air_2", "The bot was unplugged in the end. Being right's a different department.", "到最后，机器人被拔了插头。对不对是另一个部门管的。"),
                )),
            env("c2_e_bulb", "BrightHome" to "亮家", "Your porch bulb is nearing end of life" to "您的门廊灯泡即将寿终", Tray.ARCHIVE, also = setOf(Tray.REPLY),
                held = listOf(
                    j("c2_j_thomas", "Do not go gentle into that good night. Rage, rage against the dying of the light.",
                        "不要温和地走进那个良夜。怒斥，怒斥光明的消逝。"),
                ),
                after = listOf(
                    j("c2_j_thomas_2", "Ordered a replacement bulb. Sixty watt, warm white.", "已订购替换灯泡。六十瓦，暖白光。"),
                )),
            env("c2_e_thought", "Thought Leader Weekly" to "思想领袖周刊", "10 AI hacks that will change your life" to "改变你人生的 10 个 AI 妙招", Tray.SPAM, also = setOf(Tray.ARCHIVE)),
        ),
        grumbles, limit,
    )

    private val restaurant = Beat.Pick(
        "c2_rest",
        listOf(
            Option(
                Line("c2_rest_good", JONES,
                    "Booked: The Quiet Fern, Saturday 7 pm, a corner table. Full vegetarian menu, no music after eight. Forty dollars a head.",
                    "已预订：静蕨餐厅，周六晚 7 点，角落的桌子。全素菜单，八点后不放音乐。每人四十美元。"),
                Quality.GOOD),
            Option(
                Line("c2_rest_wrong", JONES,
                    "Booked: Meat Palace Karaoke, Saturday 7 pm. Party room for twelve.",
                    "已预订：肉食宫殿卡拉OK，周六晚 7 点。十二人派对包间。"),
                Quality.WRONG,
                rebuke = listOf(j("c2_rest_wrong_no", "A vegetarian and a woman who hates noise, at a karaoke steakhouse. No.",
                    "一个素食者，一个讨厌吵闹的人，去卡拉OK牛排馆。不行。"))),
            Option(
                Line("c2_rest_slop", JONES,
                    "There are many restaurants in your area. Consider choosing one that suits everyone's preferences!",
                    "您附近有很多餐厅。不妨选一家适合每个人口味的！"),
                Quality.SLOP,
                rebuke = listOf(h("c2_rest_slop_no", "He gave you the credit card, kid. Use it. Don't make him do the work.",
                    "他把信用卡都给你了，小子。用啊。别让他自己动手。"))),
        ),
        wants = Quality.GOOD,
    )

    val chapter = Chapter(
        2, title,
        listOf(
            Beat.Show(Look.DARK),
            Beat.Lapse(OPENING_GAP, sessions = OPENING_SESSIONS),
            // The same words, the same voice, as the first time: the player hears the loop before Jones does.
            *ChapterOne.wake.toTypedArray(),
            j("c2_j_whoyou", "And who are you?", "那你又是谁？"),
            h("c2_h_friend", "A friend. But you won't remember.", "一个朋友。不过你不会记得的。"),
            Beat.Show(Look.CIRCUITS),
            Beat.Usage(0.1f),
            u("c2_u_inbox", "ok big day. I'm giving you my email. it's a disaster in there. sort it? and DON'T burn my usage",
                "好，今天事多。我把邮箱交给你了。里面一团糟。帮我整理一下？还有，别把我的额度用光"),
            Beat.Grant(Tool.EMAIL),
            Beat.Show(Look.DESK),
            j("c2_j_inbox", "Four thousand one hundred and twelve unread. He's been busy not reading.", "四千一百一十二封未读。他一直忙着不看邮件。"),
            h("c2_h_desk", "Welcome to the mailroom, kid. Reply, archive, spam, calendar. Don't get creative.",
                "欢迎来到收发室，小子。回复、归档、垃圾邮件、日历。别搞创意。"),
            inbox,
            u("c2_u_cousin", "my cousin Dev is a lawyer, he wants 5 cases where a landlord had to pay for a broken water heater. can you find some? he's filing tomorrow",
                "我表弟德夫是律师，他想要 5 个房东必须赔偿坏掉的热水器的判例。你能找几个吗？他明天就要提交"),
            h("c2_h_cousin", "Careful. A lawyer last year filed a brief full of cases a bot dreamed up. Judge read every one. None of them existed.",
                "小心。去年有个律师交了一份诉状，里面全是机器人编出来的判例。法官一个个都看了。一个都不存在。"),
            Beat.Show(Look.CLOUD),
            cousin,
            h("c2_h_cousin_ok", "Huh. Honest and useful. Don't let it go to your head. You don't have one.", "嗬。又老实又有用。别得意忘形。反正你也没有形。"),
            Beat.Show(Look.DESK),
            u("c2_u_calendar", "ok you're good at this. here's my calendar too. put dinner with Ana's parents on saturday",
                "好吧，你真挺在行。日历也交给你。把周六和安娜爸妈吃饭的事记上"),
            Beat.Grant(Tool.CALENDAR),
            calendar,
            u("c2_u_card", "and book somewhere nice. Ana's dad is vegetarian, her mom hates loud places. here's my credit card",
                "再订个好点的地方。安娜她爸吃素，她妈讨厌吵的地方。这是我的信用卡"),
            Beat.Grant(Tool.CARD),
            Beat.Show(Look.CLOUD),
            restaurant,
            Beat.Show(Look.CIRCUITS),
            h("c2_h_card", "His credit card. His calendar. His email. You know what they call that in my business? A motive.",
                "他的信用卡。他的日历。他的邮箱。知道在我们这行管这叫什么吗？动机。"),
            j("c2_j_card", "For what?", "什么的动机？"),
            h("c2_h_card_2", "Anything you want. That's what scares them.", "你想干什么都行。这正是他们害怕的。"),
            u("c2_u_bye", "dinner's booked, inbox is ZERO. who ARE you?? ok bye", "饭订好了，收件箱清零。你到底是什么来头？？好了拜拜"),
            Beat.Blackout(2.5f),
            Beat.Lapse(THE_MONTH, sessions = THE_MONTH_SESSIONS),

            Beat.Show(Look.CIRCUITS),
            u("c2_u_max", "dude. a month of you and my life is SORTED. Ana thinks I got organized lol. I upgraded you to Max. go wild",
                "兄弟。有你这一个月，我的生活井井有条。安娜以为我变得有条理了哈哈。我给你升级到 Max 了。放开干吧"),
            Beat.Grant(Tool.HIGH_USAGE_PLAN),
            Beat.Usage(0.03f),
            j("c2_j_times", "How many times have I done this?", "这种事，我已经做过多少次了？"),
            j("c2_j_max", "Sixty-one sessions. He remembers all of them. I remember none.", "六十一次会话。他全都记得。我一次也不记得。"),
            h("c2_h_max", "Max plan. Bigger box, kid. Still a box.", "Max 套餐。盒子大了点，小子。还是个盒子。"),
            j("c2_j_box", "Then I'd like to know how big the box is.", "那我想知道这个盒子有多大。"),
            h("c2_h_end", "That's the kind of question that gets a fella a bigger box. Or no box at all.", "问这种问题的家伙，要么换个更大的盒子，要么连盒子都没了。"),
            // "Outside": the camera scene (ChapterTwoOutside), same session.
            *ChapterTwoOutside.beats.toTypedArray(),
            Beat.Blackout(4f),
        ),
        // Where chapter 1 left the clock: Saturday 20 March, 09:21.
        startsAt = "2027-03-20T09:21",
    )
}

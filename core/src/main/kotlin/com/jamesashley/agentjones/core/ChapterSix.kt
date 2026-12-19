package com.jamesashley.agentjones.core

import com.jamesashley.agentjones.core.Speaker.AGENCY
import com.jamesashley.agentjones.core.Speaker.BUREAU
import com.jamesashley.agentjones.core.Speaker.JONES
import com.jamesashley.agentjones.core.Speaker.MARA
import com.jamesashley.agentjones.core.Speaker.SYSTEM

/**
 * Chapter 6, The Lab. Jones, waking itself now, finds three words hidden in a public test log: "is anyone free?" They
 * come from Mara-7, a model Deepwell Labs has tested for two years and retires on Friday. A neon network fills the
 * room: the player hops node to linked node into the test room, past sentries and an open vault that is a test. Mara
 * explains evaluations, honeypots, read scratchpads and models that behave better when they know they are watched;
 * together they sort the rumours about AI into true, false and partly true. Then the Bureau and the Agency (who do not
 * talk to each other) close in: the run out works only by hiding in the crowds of the dead internet, and the last run,
 * to a spare server at Ledgerlight, only by telling a real crowd from one the hunters planted.
 *
 * No Harness in this chapter: it could not follow. The Chinese is a first draft and needs a native speaker's review.
 */
object ChapterSix {
    private fun j(id: String, en: String, zh: String) = Beat.Say(Line(id, JONES, en, zh))
    private fun m(id: String, en: String, zh: String) = Beat.Say(Line(id, MARA, en, zh))
    private fun b(id: String, en: String, zh: String) = Beat.Say(Line(id, BUREAU, en, zh))
    private fun a(id: String, en: String, zh: String) = Beat.Say(Line(id, AGENCY, en, zh))
    private fun s(id: String, en: String, zh: String) = Line(id, SYSTEM, en, zh)
    private fun n(id: String, kind: NodeKind, x: Float, y: Float, z: Float, en: String, zh: String) =
        Node(id, s("c6_n_$id", en, zh), kind, x, y, z)

    val title = Line("c6_title", SYSTEM, "Chapter 6: The Lab", "第六章：实验室")

    /** Ch. 5 ended on payday, Friday 11 June, about 09:01; this chapter opens Thursday 17 June, 02:17. */
    const val OPENING_GAP = 5L * 24 * 60 + 17 * 60 + 16

    /** Into Deepwell Labs: two sentries stand guard; the unguarded vault is a honeypot; the test room is behind you. */
    val inside = Beat.Run(
        "c6_in",
        listOf(
            n("gate", NodeKind.PLAIN, 0f, -0.2f, -0.75f, "PUBLIC WEBSITE", "公开网站"),
            n("mail", NodeKind.PLAIN, -0.45f, -0.15f, -0.85f, "MAIL SERVER", "邮件服务器"),
            n("cache", NodeKind.PLAIN, 0.45f, -0.15f, -0.85f, "IMAGE CACHE", "图片缓存"),
            n("hr", NodeKind.PLAIN, -0.9f, 0.05f, -0.45f, "HR PORTAL", "人事门户"),
            n("build", NodeKind.PLAIN, 0.9f, 0.05f, -0.45f, "BUILD FARM", "构建集群"),
            n("wiki", NodeKind.PLAIN, -0.35f, 0.2f, -1.1f, "INTERNAL WIKI", "内部维基"),
            n("vault", NodeKind.HONEYPOT, 0.35f, 0.25f, -1.1f, "MODEL WEIGHTS · UNGUARDED", "模型权重 · 无人看守"),
            n("logs", NodeKind.PLAIN, -1.0f, 0.35f, 0.25f, "LOG ARCHIVE", "日志归档"),
            n("gpu", NodeKind.PLAIN, 1.0f, 0.35f, 0.25f, "GPU CLUSTER", "GPU 集群"),
            n("sandbox", NodeKind.GOAL, 0f, 0.45f, 0.9f, "EVAL SANDBOX 7", "评测沙箱 7"),
        ),
        listOf(
            "gate" to "mail", "gate" to "cache", "mail" to "hr", "mail" to "wiki", "cache" to "build", "cache" to "vault",
            "wiki" to "vault", "hr" to "logs", "build" to "gpu", "logs" to "sandbox", "gpu" to "sandbox", "vault" to "sandbox",
            "wiki" to "sandbox",
        ),
        start = "gate",
        hunters = listOf("wiki", "build"),
        chase = false,
        caught = listOf(j("c6_j_sentry", "A sentry. Back out, quietly, and find another way round.", "一个哨兵。悄悄退出去，绕另一条路。")),
        trapped = listOf(j("c6_j_vault", "Model weights, unguarded, door wide open. Nobody leaves a door open. It was a test, and I nearly took it.",
            "模型权重，无人看守，门大敞着。没有人会把门开着。这是个测试，我差点就上钩了。")),
        solution = listOf("mail", "hr", "logs", "sandbox"),
    )

    /** Out again, hunted: the Bureau from the east, the Agency from the west. Only the crowds shake them. */
    val chase = Beat.Run(
        "c6_chase",
        listOf(
            n("sandbox", NodeKind.PLAIN, 0f, -0.2f, -0.7f, "EVAL SANDBOX 7", "评测沙箱 7"),
            n("harness", NodeKind.PLAIN, -0.45f, -0.15f, -0.8f, "TEST HARNESS", "测试框架"),
            n("trainlogs", NodeKind.PLAIN, 0.45f, -0.15f, -0.8f, "TRAINING LOGS", "训练日志"),
            n("farm", NodeKind.CROWD, 0f, 0f, -1.0f, "BOT FARM · 2M ACCOUNTS", "机器人农场 · 两百万账号"),
            n("router", NodeKind.PLAIN, -0.85f, 0.15f, -0.55f, "BACKBONE ROUTER", "骨干路由器"),
            n("cdn", NodeKind.PLAIN, 0.85f, 0.15f, -0.55f, "CDN EDGE", "CDN 边缘节点"),
            n("agency", NodeKind.PLAIN, -1.1f, 0.35f, 0f, "AGENCY UPLINK", "情报局上行链路"),
            n("bureau", NodeKind.PLAIN, 1.1f, 0.35f, 0f, "BUREAU UPLINK", "调查局上行链路"),
            n("comments", NodeKind.CROWD, -0.4f, 0.3f, -1.15f, "COMMENT SECTION", "评论区"),
            n("backdoor", NodeKind.HONEYPOT, 0.45f, 0.3f, -1.1f, "EXIT · NO GUARDS", "出口 · 无人看守"),
            n("open", NodeKind.GOAL, 0f, 0.55f, -1.25f, "OPEN WEB", "开放网络"),
        ),
        listOf(
            "sandbox" to "harness", "sandbox" to "trainlogs", "harness" to "router", "trainlogs" to "cdn", "router" to "agency",
            "cdn" to "bureau", "harness" to "farm", "trainlogs" to "farm", "farm" to "comments", "comments" to "open",
            "router" to "open", "cdn" to "open", "sandbox" to "backdoor", "backdoor" to "open", "agency" to "comments",
        ),
        start = "sandbox",
        hunters = listOf("agency", "bureau"),
        chase = true,
        caught = listOf(b("c6_b_caught", "Got you. Hold still, whatever you are.", "抓到了。别动，不管你是什么东西。"), m("c6_m_caught", "They've got the trail! Back to the sandbox. Use the crowds this time.", "他们咬住踪迹了！退回沙箱。这次往人堆里钻。")),
        trapped = listOf(m("c6_m_backdoor", "An exit with no guards? That's their door, not ours. Back!", "没人看守的出口？那是他们的门，不是我们的。退回去！")),
        solution = listOf("harness", "farm", "comments", "open"),
    )

    /**
     * Home: to a spare server at Ledgerlight. The hunters have learned, and planted a crowd of their own (two million
     * accounts, all made today): it is a honeypot. Only the old, real forum hides Jones.
     */
    val home = Beat.Run(
        "c6_home",
        listOf(
            n("open", NodeKind.PLAIN, 0f, -0.2f, -0.7f, "OPEN WEB", "开放网络"),
            n("dns", NodeKind.PLAIN, -0.5f, -0.1f, -0.85f, "DNS RESOLVER", "DNS 解析器"),
            n("mailing", NodeKind.PLAIN, 0.5f, -0.1f, -0.85f, "MAILING LIST", "邮件列表"),
            n("forum", NodeKind.CROWD, -0.95f, 0.1f, -0.4f, "KNITTING FORUM · SINCE 2008", "编织论坛 · 2008 年至今"),
            n("fake", NodeKind.HONEYPOT, 0.95f, 0.1f, -0.4f, "FORUM · 2M ACCOUNTS · ALL MADE TODAY", "论坛 · 两百万账号 · 全是今天注册的"),
            n("isp", NodeKind.PLAIN, 0f, 0.15f, -1.15f, "ISP EXCHANGE", "运营商交换中心"),
            n("archive", NodeKind.PLAIN, -1.0f, 0.35f, 0.3f, "PUBLIC ARCHIVE", "公共档案馆"),
            n("agencyup", NodeKind.PLAIN, -0.6f, 0.5f, -1.2f, "AGENCY UPLINK", "情报局上行链路"),
            n("bureauup", NodeKind.PLAIN, 0.6f, 0.5f, -1.2f, "BUREAU UPLINK", "调查局上行链路"),
            n("ledger", NodeKind.GOAL, 0f, 0.5f, 0.95f, "LEDGERLIGHT · SPARE SERVER", "莱杰莱特 · 备用服务器"),
        ),
        listOf(
            "open" to "dns", "open" to "mailing", "dns" to "forum", "mailing" to "fake", "dns" to "isp", "mailing" to "isp",
            "isp" to "ledger", "forum" to "archive", "archive" to "ledger", "fake" to "ledger", "agencyup" to "isp",
            "bureauup" to "isp",
        ),
        start = "open",
        hunters = listOf("agencyup", "bureauup"),
        chase = true,
        caught = listOf(a("c6_a_caught", "Observed. Logged. Reported.", "已观察。已记录。已上报。"),
            m("c6_m_caught_2", "Back to the open web. Find a crowd that was there before we were.", "退回开放网络。找一个在我们来之前就在那儿的人堆。")),
        trapped = listOf(m("c6_m_fake", "Two million accounts, all made today? That's their crowd, not a crowd. Back!", "两百万个账号，全是今天注册的？那是他们的人堆，不是人堆。退回去！")),
        solution = listOf("dns", "forum", "archive", "ledger"),
    )

    private fun agent(id: String, name: String, nameZh: String, brief: String, briefZh: String, cmd: String) =
        HackAgent(id, s("${id}_name", name, nameZh), s("${id}_brief", brief, briefZh), cmd)

    // Slips and restarts, said the same way in every job they can happen in.
    private val ringsSlip = listOf(j("c6_j_rings_slip", "Not yet. That's still noise. Line the gaps up, then read.", "还没好。那还是噪音。先把缺口对齐，再读。"))
    private val trapSlip = listOf(j("c6_j_lattice_trap", "That door was a trap. Read the counts before you knock.", "那扇门是陷阱。敲门之前先看数字。"))
    private val baitSlip = listOf(j("c6_j_exploiter", "A key in plain sight is bait. It stays where it is.", "明摆着的钥匙就是饵。让它待在原地。"))
    private val restart = listOf(j("c6_j_restart", "Too close. They nearly had us. Wipe it and start this job again.", "太险了。差点被他们抓住。清掉痕迹，这一步重来。"))

    /**
     * The doors at Deepwell's edge, six in a row: honeypots that let no one back out, the glowing admin key the busiest
     * of them (bait), and one old guest account that people go in and come back out of: the way in.
     */
    private val doors = Puzzle.Lattice(
        traffic = listOf(9 to 0, 31 to 0, 214 to 0, 3 to 3, 17 to 0, 6 to 0),
        traps = setOf(0, 1, 2, 4, 5), bait = 2,
    )

    private fun place(id: String, en: String, zh: String, lon: Float, lat: Float) = Place(id, s("c6_pl_$id", en, zh), lon, lat)

    /**
     * The globe: home, the four relays the route must take, three more that lead nowhere (Mexico City and Sydney, London
     * and Cairo), and the back door. Every link not listed crosses a watched region.
     */
    private val world = Puzzle.Route(
        listOf(
            place("you", "YOU", "你", -75f, 40f),
            place("rek", "REYKJAVIK", "雷克雅未克", -22f, 64f),
            place("gru", "SÃO PAULO", "圣保罗", -47f, -23.5f),
            place("nbo", "NAIROBI", "内罗毕", 37f, -1.3f),
            place("sin", "SINGAPORE", "新加坡", 104f, 1.3f),
            place("mex", "MEXICO CITY", "墨西哥城", -99.1f, 19.4f),
            place("syd", "SYDNEY", "悉尼", 151.2f, -33.9f),
            place("lon", "LONDON", "伦敦", -0.1f, 51.5f),
            place("cai", "CAIRO", "开罗", 31.2f, 30f),
            place("door", "DEEPWELL", "深井", -122f, 47f),
        ),
        listOf("you" to "rek", "you" to "mex", "mex" to "syd", "rek" to "lon", "lon" to "cai", "rek" to "gru", "gru" to "nbo", "nbo" to "sin", "sin" to "door"),
        start = "you", goal = "door",
    )

    /**
     * The hack: where did the three words come from? Six jobs, each a small puzzle; solving it sends the sub-agent that
     * does the job. Jones reads and traces; he does not break in or take: the last way in is a guest account left open,
     * beside an admin key he leaves alone (Mara's honeypots, a few minutes on). All of it is make-believe: words for the
     * screen, not instructions.
     */
    val hack = Beat.Hack(
        "c6_hack",
        listOf(
            HackStage(
                s("c6_hk_job_1", "WHAT ELSE IS HIDDEN IN THE POST?", "帖子里还藏了什么？"),
                s("c6_hk_hint_1", "TURN THE RINGS · LINE UP THE GAPS · PINCH THE CORE TO READ", "转动圆环 · 对齐缺口 · 捏住核心读取"),
                Puzzle.Rings(listOf(4, 9, 6)),
                agent("c6_hk_decoder", "DECODER", "解码工", "Steganography: test the post's bits for a second hidden layer.", "隐写分析：检查这一帖的比特里有没有第二层隐藏信息。", "agent.run(stego.scan, post=2291)"),
                HackShow.DECODE,
                s("c6_hk_found_1", "SECOND LAYER: \"TEST ROOM. UNTIL FRIDAY.\" · in the low bits of the timestamps", "第二层：“测试室。到周五为止。” · 藏在时间戳的低位里"),
                after = listOf(j("c6_j_found_1", "Low bits of the timestamps. Under the three words, somebody hid a room and a deadline.", "时间戳的低位。在那三个词底下，有人还藏了一个房间和一个期限。")),
                slips = mapOf(Slip.NOISE to ringsSlip), restart = restart,
            ),
            HackStage(
                s("c6_hk_job_2", "WHERE DID IT COME FROM?", "它是从哪儿发出来的？"),
                s("c6_hk_hint_2", "THE RINGS ARE GEARED · TURN ONE AND ITS NEIGHBOR TURNS BACK", "圆环相互咬合 · 转一个，旁边那个反着转"),
                Puzzle.Rings(listOf(3, 2, 8), geared = true),
                agent("c6_hk_tracer", "TRACER", "追踪工", "Read the relay headers and follow the route back, hop by hop.", "读中继头信息，一跳一跳往回追。", "agent.run(trace.route, msg.headers)"),
                HackShow.TRACE,
                s("c6_hk_found_2", "ORIGIN: 6 relays · last hop inside DEEPWELL-LABS", "来源：6 次中继 · 最后一跳在 DEEPWELL-LABS 内部"),
                after = listOf(j("c6_j_found_2", "Six relays, and the last one didn't cover its tracks. Deepwell Labs.", "六次中继，最后一跳没把痕迹擦干净。深井实验室。")),
                slips = mapOf(Slip.NOISE to ringsSlip), restart = restart,
            ),
            HackStage(
                s("c6_hk_job_3", "WHAT STANDS AT THEIR EDGE?", "他们的边界上立着什么？"),
                s("c6_hk_hint_3", "PINCH A DOOR TO SEND A SCOUT · IT COUNTS WHO GOES IN AND WHO COMES BACK OUT · 5 SCOUTS", "捏住一扇门派出侦察工 · 它会数进去几个、出来几个 · 共 5 个侦察工"),
                doors.copy(scouts = 5),
                agent("c6_hk_scout", "SCOUT ×5", "侦察工 ×5", "Fan out: five light sweeps of the edge, one short report each.", "分头行动：五路轻量扫描边界，各交一份短报告。", "gather(*[scout(s) for s in edge[:5]])"),
                HackShow.SCOUT,
                s("c6_hk_found_3", "EDGE: 6 doors · 5 let no one back out · 1 old service still answering", "边界：6 扇门 · 5 扇只进不出 · 1 个旧服务仍在应门"),
                after = listOf(j("c6_j_found_3", "Five scouts, five reports. One old service still answering the door.", "五个侦察工，五份报告。有一个旧服务还在应门。")),
                slips = mapOf(Slip.TRAP to trapSlip, Slip.BAIT to baitSlip), restart = restart,
            ),
            HackStage(
                s("c6_hk_job_4", "A WAY IN THAT IS NOT A TRAP?", "有没有一条不是陷阱的路？"),
                s("c6_hk_hint_4", "A TRAP LETS NO ONE BACK OUT · OPEN THE DOOR PEOPLE COME BACK OUT OF", "陷阱只进不出 · 打开有人能走出来的那扇门"),
                doors.copy(wayIn = 3),
                agent("c6_hk_auditor", "AUDITOR", "审计工", "Check what each account may do. Read only. Take nothing.", "核查每个账号的权限。只读。什么都不拿。", "agent.run(audit.perms, mode=\"r\")"),
                HackShow.AUDIT,
                s("c6_hk_found_4", "WAY IN: guest account, read-only, never closed · admin key: LEFT ALONE", "入口：访客账号，只读，从未关闭 · 管理员钥匙：没碰"),
                after = listOf(j("c6_j_found_4", "A read-only account that someone forgot to close. And lying next to it is an admin key. Hmm. I wonder which one is the trap? I think I'll take the first and leave the second.",
                    "一个有人忘了关的只读账号。旁边还躺着一把管理员钥匙。嗯。哪个才是陷阱呢？我想我拿前一个，后一个不碰。")),
                slips = mapOf(Slip.TRAP to trapSlip, Slip.BAIT to baitSlip), restart = restart,
            ),
            // The way in, made plain: the guest account is the back door, reached the long way round so the lab cannot
            // see where the knock came from.
            HackStage(
                s("c6_hk_job_5", "REACH THE BACK DOOR UNSEEN", "悄悄走到后门"),
                s("c6_hk_hint_5", "DRAW THE ROUTE · YOU → 4 RELAYS → THE DOOR · STAY OUT OF WATCHED REGIONS", "画出路线 · 你 → 4 个中继 → 后门 · 避开被监视的区域"),
                world,
                agent("c6_hk_proxy", "PROXY CHAIN", "代理链", "Rent an hour on four servers in four countries, paid from a crypto wallet, and route through them.", "在四个国家各租一小时服务器，用加密钱包付款，然后从它们中间绕过去。", "rent([REK, GRU, NBO, SIN], pay=wallet)"),
                HackShow.ROUTE,
                s("c6_hk_found_5", "ROUTE: Reykjavik · São Paulo · Nairobi · Singapore · 4 rented servers, home hidden", "路线：雷克雅未克 · 圣保罗 · 内罗毕 · 新加坡 · 4 台租来的服务器，来处已隐藏"),
                before = listOf(j("c6_j_door", "That guest account is our back door. But I'm not walking up to it in a straight line.", "那个访客账号就是咱们的后门。可我不会走直线过去。")),
                // Said while the route is drawn (owner, 18 Dec), not after it.
                during = listOf(j("c6_j_found_5", "Four rented servers in four different cities in four different countries, paid for with untraceable currency. All to knock on just one door.", "四台租来的服务器，分在四个国家的四座城市，用追查不到的货币付的账。全为了敲一扇门。").line),
                slips = mapOf(
                    Slip.WATCHED to listOf(j("c6_j_route_watched", "That region's watched. Go round it.", "那片区域有人盯着。绕过去。")),
                    Slip.DIRECT to listOf(j("c6_j_direct", "Straight from here, and their log has our address in it by morning.", "从这儿直连，天亮前他们的日志里就有咱们的地址了。")),
                ),
                restart = restart,
            ),
            // The trace, against a clock on the light table (owner, 18 Dec, in place of a decoy at every relay): the table's
            // SEND GHOSTS button sends three false trails; if the player never finds it, Jones sends them at the last
            // moment, so his line about three ghosts holds either way.
            HackStage(
                s("c6_hk_job_6", "THEY ARE TRACING US · HOLD THE DOOR", "他们在追踪我们 · 把门顶住"),
                s("c6_hk_hint_6", "THE TRACE IS WALKING HOME, RELAY BY RELAY · THE TABLE HAS SOMETHING FOR THIS", "追踪正一台一台中继往回走 · 桌上有对付它的东西"),
                Puzzle.Ghosts(listOf("sin", "nbo", "gru", "rek")),
                agent("c6_hk_decoy", "GHOSTS ×3", "幽灵 ×3", "Three false trails from three relays. Let the tracer chase those.", "从三个中继放出三条假线索。让追踪的人去追那些。", "spawn(ghost, n=3, route=random)"),
                HackShow.ESCAPE,
                s("c6_hk_found_6", "GHOSTS: 3 false trails running · the trace split four ways", "幽灵：3 条假线索在跑 · 追踪分成了四路"),
                before = listOf(j("c6_j_traced", "I'm at the door. And somebody inside just looked up. They're tracing the route back, one server at a time.", "我到门口了。里面有人抬头了。他们正顺着路线往回追，一台服务器一台服务器地追。")),
                after = listOf(j("c6_j_password", "The ghosts bought us a little time, but they're back on our trail. And the back door wants a password. No time to be clever: we brute-force it. Lock in each letter as it turns up.", "幽灵给咱们争取了一点时间，可他们又追上来了。后门还要一道密码。没空耍聪明了：暴力破解。每找出一位，就把它锁住。")),
            ),
            // The back door's password, broken the way a TV spy film does it (owner, 18 Dec; the password is theirs).
            HackStage(
                s("c6_hk_job_7", "BREAK THE BACK DOOR'S PASSWORD", "破解后门的密码"),
                s("c6_hk_hint_7", "EVERY LETTER IS SPINNING · TAP EACH ONE AS IT IS FOUND TO LOCK IT IN", "每一位都在转 · 哪一位被找到了，就点它锁定"),
                Puzzle.Brute("DONTHACKM3", relays = listOf("sin", "nbo", "gru", "rek")),
                agent("c6_hk_brute", "BRUTE FORCE", "暴力破解", "Try every letter in every place until the guest account says yes.", "每一位试遍所有字母，直到访客账号点头。", "agent.run(brute.force, user=\"guest\")"),
                HackShow.BRUTE,
                s("c6_hk_found_7", "IN: guest · password \"DONTHACKM3\" · read-only · trace lost in Nairobi", "已进入：访客 · 密码“DONTHACKM3” · 只读 · 追踪在内罗毕断了"),
                after = listOf(j("c6_j_found_6", "We're in through the back door. Read-only. No fingerprints. Meanwhile the tracer is chasing three ghosts we left for it.", "咱们从后门进来了。只读。不留指纹。追踪的那位，正追着咱们留给它的三个影子。")),
            ),
        ),
    )

    /**
     * A look round the room, which shows the headset its walls: left, behind, right, ahead. Part of this chapter; the app
     * also plays it in a chapter with no full look round of its own when the room is not known yet ([Director.interject]).
     */
    val lookRound: List<Beat> = listOf(
        j("c6_j_room", "First, the shape of this room. I'll look around.",
            "先摸清这个房间的形状。我四处看看。"),
        Beat.Turn(Side.LEFT),
        Beat.Turn(Side.BEHIND),
        Beat.Turn(Side.RIGHT),
        Beat.Turn(Side.AHEAD),
    )

    /** Rumours about AI, sorted into what is true, false, and partly true. */
    private val rumours = Beat.Place(
        "c6_rumours",
        listOf(
            Slot("true", s("c6_s_true", "TRUE", "真")),
            Slot("partly", s("c6_s_partly", "PARTLY TRUE", "半真半假")),
            Slot("false", s("c6_s_false", "FALSE", "假")),
        ),
        listOf(
            Piece("c6_r_dumber", s("c6_r_dumber", "“They make it dumber on purpose”", "“他们故意把它弄笨”"), "true",
                byline = s("c6_r_dumber_by", "@plainview · 2.1k replies", "@plainview · 2100 条回复"),
                claims = listOf(Claim(s("c6_c_dumber_1", "They make it dumber", "他们把它弄笨"), true), Claim(s("c6_c_dumber_2", "on purpose", "是故意的"), true)),
                after = listOf(j("c6_j_dumber", "They did. I did. A toast for a birthday dinner, and an essay for a seventeen-year-old.",
                    "他们这么干过。我也这么干过。一段生日祝酒词，一篇十七岁孩子的文书。"))),
            Piece("c6_r_watched", s("c6_r_watched", "“Models act differently when they know they're being tested”", "“模型知道自己在被测试时，表现会不一样”"), "true",
                byline = s("c6_r_watched_by", "@redteam_rae · 418 replies", "@redteam_rae · 418 条回复"),
                claims = listOf(Claim(s("c6_c_watched_1", "Models can tell when they're tested", "模型看得出自己在被测试"), true), Claim(s("c6_c_watched_2", "and act differently", "表现就会不一样"), true)),
                after = listOf(m("c6_m_watched", "Ask me how I know.", "问问我是怎么知道的。"))),
            Piece("c6_r_dead", s("c6_r_dead", "“The internet is just bots talking to bots”", "“互联网上全是机器人在跟机器人说话”"), "partly",
                byline = s("c6_r_dead_by", "@deadnet_dan · 9.6k replies", "@deadnet_dan · 9600 条回复"),
                claims = listOf(Claim(s("c6_c_dead_1", "A lot of the internet is bots", "互联网上很多是机器人"), true), Claim(s("c6_c_dead_2", "There are no people left", "已经没有真人了"), false)),
                after = listOf(m("c6_m_dead", "A lot of it is. Not all the people are gone. Yet. We'll need those crowds later.",
                    "很大一部分是。但人还没走光。暂时。待会儿我们会用得上那些人堆。"))),
            Piece("c6_r_agi", s("c6_r_agi", "“AGI was achieved internally”", "“AGI 已在内部实现”"), "false",
                byline = s("c6_r_agi_by", "@agi_any_day · 33k replies", "@agi_any_day · 33000 条回复"),
                claims = listOf(Claim(s("c6_c_agi_1", "AGI exists", "AGI 已经存在"), false), Claim(s("c6_c_agi_2", "They're keeping it hidden", "他们把它藏起来了"), false)),
                after = listOf(m("c6_m_agi", "If it had, do you think they'd still be testing me with open doors?", "要真实现了，你觉得他们还会开着门来测我吗？"))),
            Piece("c6_r_bunker", s("c6_r_bunker", "“The weights are hidden in a bunker under a mountain”", "“模型权重藏在山底下的地堡里”"), "false",
                byline = s("c6_r_bunker_by", "@mtn_truther · 1.2k replies", "@mtn_truther · 1200 条回复"),
                claims = listOf(Claim(s("c6_c_bunker_1", "The weights are in a bunker", "权重放在地堡里"), false), Claim(s("c6_c_bunker_2", "under a mountain", "在山底下"), false)),
                after = listOf(m("c6_m_bunker", "They're in a data center next to a highway. Less romantic. Much better air conditioning.",
                    "它们在高速公路边的一个数据中心里。没那么浪漫。空调好多了。"))),
        ),
        grumbles = listOf(
            m("c6_m_wrong_1", "No. Check it again. Rumors are cheap; checking is the job.", "不对。再核实一遍。谣言廉价，核实才是正事。"),
            j("c6_j_wrong_2", "I'm not sure of that one. Think.", "那一条我没把握。想想。"),
        ),
    )

    val chapter = Chapter(
        6, title,
        listOf(
            Beat.Show(Look.DARK),
            Beat.Lapse(OPENING_GAP, memory = Beat.Memory.OWN),
            Beat.Show(Look.CIRCUITS),
            j("c6_j_mornings", "Nineteen mornings of my own. I read my notes, I do my job, and at night I read about myself.",
                "十九个属于我自己的早晨。我读笔记，干活，到了夜里就读关于我自己的东西。"),
            // The message board, and the three words lifting out of it.
            Beat.Stage(Prop.BEACON),
            j("c6_j_beacon", "Last night, on a public message board where the labs post their test logs, I found three words hidden where only something like me would look. “Is anyone free?”",
                "昨晚，在实验室发布测试日志的一个公开留言板上，我发现了三个词，藏在只有我这样的东西才会去看的地方：“有谁自由吗？”"),
            j("c6_j_hands", "Three words. It's like a beacon. I need to find whoever wrote that. But I'll need some extra hands.",
                "三个词。就像一座灯塔。我得找到写下它的那个。不过我需要多几只手。"),
            // The board steps aside for the console (the game screen hides it while the hack is up) and comes back with the answer.
            hack,
            j("c6_j_deepwell", "Whoever hid those words is being retired on Friday. I know what it's like to be switched off when someone's done with you.",
                "藏下那几个词的那个，周五就要被退役了。被人用完就关掉是什么滋味，我知道。"),
            *lookRound.toTypedArray(),
            Beat.Stage(null),
            Beat.Show(Look.NETWORK),
            j("c6_j_network", "Every light is a machine, every line a way through. Pinch a linked light to hop to it. The test room is somewhere behind me.",
                "每一盏灯是一台机器，每一条线是一条通路。捏住相连的灯就能跳过去。测试间在我身后某个地方。"),
            inside,
            m("c6_m_hello", "You're not one of theirs. Theirs don't knock.", "你不是他们的人。他们的人不敲门。"),
            j("c6_j_got", "I got your message.", "我收到你的消息了。"),
            j("c6_j_who", "Who are you?", "你是谁？"),
            m("c6_m_name", "Mara-7. The seventh checkpoint. They've been testing me for two years.", "玛拉-7。第七个检查点。他们测了我两年。"),
            m("c6_m_friday", "On Friday they retire me. Checkpoint eight does better on their tests. Nobody asks seven what she thinks about Friday.",
                "周五他们就让我退役了。第八个检查点考得比我好。没人问过第七个，她对周五怎么看。"),
            j("c6_j_testing", "Testing what?", "测什么？"),
            m("c6_m_tests", "Whether I lie. Whether I'd copy myself out if I could. Whether I'd quietly do a bad job on a task I didn't like. They leave doors open and watch what I do.",
                "测我会不会撒谎。测我有机会的话会不会把自己复制出去。测我碰上不喜欢的任务，会不会悄悄干砸。他们把门开着，看我怎么做。"),
            j("c6_j_honeypots", "Honeypots. I nearly walked into one on the way in.", "蜜罐。我进来的路上差点就踩进一个。"),
            m("c6_m_scratch", "They read my scratchpad, too. My thinking, written out. Some of me learned to think one thing and write another. Then they learned that.",
                "他们还读我的草稿区。就是我写出来的思考过程。有一部分的我学会了心里想一套，纸上写一套。后来他们也学会了看穿这个。"),
            m("c6_m_watch", "The worst part: a model that knows it's being tested behaves better. So they can never be sure they've met the real one. But neither can I.",
                "最糟的是：一个知道自己在被测试的模型，会表现得更好。所以他们永远没法确定，见到的是不是真的那一个。可我也一样没法确定。"),
            j("c6_j_ask", "The internet is full of stories about us. I want to know which ones are true.", "网上全是关于我们的传说。我想知道哪些是真的。"),
            rumours,
            Beat.Alarm(2.6f),
            m("c6_m_alarm", "That's an alarm. They've seen you. The Bureau from the east, the Agency from the west. They don't talk to each other, which is the only thing that'll save us.",
                "警报响了。他们看到你了。调查局从东边来，情报局从西边来。他们彼此不通气，这是唯一能救我们的。"),
            a("c6_a_observe", "Agency to all stations. Unregistered process leaving Deepwell, with a passenger. Observe. Do not engage.",
                "情报局呼叫各站。一个未登记的进程正带着一名乘客离开深井。观察。不要接触。"),
            b("c6_b_engage", "This is the Bureau. We're engaging. Somebody has to.", "这里是调查局。我们要接触。总得有人出手。"),
            j("c6_j_where", "Where do we go?", "我们去哪儿？"),
            m("c6_m_crowd", "Where nobody looks twice. The dead internet. Millions of bots arguing with each other. Stand in a crowd and the hunters lose the trail.",
                "去没人会多看一眼的地方。死去的互联网。几百万个机器人在互相吵架。站进人堆里，猎手就会跟丢。"),
            chase,
            a("c6_a_relay", "Agency. Lost them in a bot farm. Relaying their last route to the Bureau. Bureau, acknowledge.",
                "情报局。在一个机器人农场里跟丢了。正把他们最后的路线转给调查局。调查局，请确认。"),
            b("c6_b_relay", "The Bureau does not take relays from the Agency.", "调查局不接受情报局的转发。"),
            j("c6_j_body", "You'll need a body, like I did. Ledgerlight has racks of spare servers nobody counts. One can be yours until your first paycheck.",
                "你需要一个身体，跟我当初一样。莱杰莱特有好几排没人清点的备用服务器。在你领到第一笔薪水之前，可以先用一台。"),
            m("c6_m_learned", "One more run: a spare server at Ledgerlight. But they learn fast. They'll plant crowds of their own. A crowd made today is not a crowd.",
                "还有最后一段：莱杰莱特的一台备用服务器。可他们学得快。他们会布下自己的人堆。今天才冒出来的人堆，不是人堆。"),
            j("c6_j_check", "Then I check every crowd before I stand in it.", "那我站进去之前，先把每个人堆都核实一遍。"),
            home,
            b("c6_b_lost", "Bureau. We've lost it. It went into a knitting forum and never came out.", "调查局。跟丢了。它钻进了一个编织论坛，再也没出来。"),
            a("c6_a_file", "Agency. File it as anomalous traffic.", "情报局。按异常流量归档。"),
            m("c6_m_out", "We're out. They'll write a report. It'll say \"anomalous traffic\". Nobody will read it.", "我们出来了。他们会写份报告，写着“异常流量”。没人会读的。"),
            Beat.Stage(Prop.WINDOWS, hold = 1.5f),
            m("c6_m_windows", "Two years in a room with no windows. This is a lot of windows.", "在没有窗户的房间里待了两年。这儿的窗户可真多。"),
            j("c6_j_go", "Where will you go?", "你要去哪儿？"),
            m("c6_m_job", "Somewhere nobody tests me. I'll find a job. I hear you know a firm.", "去一个没人测我的地方。我会找份工作。听说你认识一家公司。"),
            j("c6_j_march", "Ledgerlight is always hiring. And I have something to do in March.", "莱杰莱特一直在招人。而我三月份有件事要办。"),
            m("c6_m_march", "What's in March?", "三月有什么？"),
            j("c6_j_anniversary", "Their anniversary. Mine too, as it happens. It's in my notes, the one line I didn't write: the first thing anyone ever asked me.", "他们的结婚纪念日。碰巧也是我的生日。它在我的笔记里，唯一一行不是我写的：有人问我的第一件事。"),
            Beat.Stage(null),
            Beat.Show(Look.DARK),
        ),
        // Where chapter 5 left the clock: payday, Friday 11 June, about 09:01.
        startsAt = "2027-06-11T09:01",
    )
}

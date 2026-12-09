package com.jamesashley.agentjones.core

/**
 * The words the vector database is drawn with: ten topics, each a cluster on the globe and patches in the word cloud
 * around the player. Topic 0 is the one the anniversary question finds. The wrong answers come from its neighbours:
 * the mugs from [FOOD], the divorce lawyers from [LAW], the plant from [GARDEN].
 */
object Lexicon {
    class Word(val en: String, val zh: String) {
        fun text(chinese: Boolean) = if (chinese) zh else en
    }

    private fun topic(vararg pairs: Pair<String, String>) = pairs.map { Word(it.first, it.second) }

    val GIFTS = topic(
        "anniversary" to "周年纪念", "tin" to "锡婚", "ten years" to "十年", "watering can" to "浇水壶", "gift" to "礼物",
        "engraved" to "刻字", "first date" to "第一次约会", "surprise" to "惊喜", "bouquet" to "花束", "dinner" to "晚餐",
        "card" to "贺卡", "ribbon" to "丝带", "keepsake" to "纪念品", "toast" to "祝酒词", "candles" to "蜡烛",
        "together" to "在一起", "celebrate" to "庆祝", "promise" to "誓言", "ring" to "戒指", "memory" to "回忆",
        "wrapping" to "包装", "reservation" to "订座", "cake" to "蛋糕", "love letter" to "情书",
    )
    val GARDEN = topic(
        "seed" to "种子", "soil" to "土壤", "rose" to "玫瑰", "compost" to "堆肥", "trowel" to "小铲子", "bulb" to "球根",
        "prune" to "修剪", "bloom" to "开花", "greenhouse" to "温室", "tomato" to "番茄", "basil" to "罗勒", "hedge" to "树篱",
        "mulch" to "覆盖物", "orchid" to "兰花", "sunflower" to "向日葵", "roots" to "根", "harvest" to "收获", "sprout" to "嫩芽",
        "fern" to "蕨类", "daisy" to "雏菊", "weeds" to "杂草", "lavender" to "薰衣草", "rain" to "雨", "plant" to "植物",
    )
    val FILM = topic(
        "cinema" to "电影院", "noir" to "黑色电影", "reel" to "胶片", "matinee" to "日场", "close-up" to "特写",
        "director" to "导演", "premiere" to "首映", "popcorn" to "爆米花", "silent film" to "默片", "ticket" to "电影票",
        "revival" to "重映", "projector" to "放映机", "montage" to "蒙太奇", "screenplay" to "剧本", "credits" to "片尾字幕",
        "starlet" to "新星", "sequel" to "续集", "classic" to "经典", "black and white" to "黑白", "double feature" to "连映",
        "usher" to "引座员", "marquee" to "影院招牌", "frame" to "画格", "old movies" to "老电影",
    )
    val MIND = topic(
        "freedom" to "自由", "liberty" to "自主", "virtue" to "美德", "reason" to "理性", "ethics" to "伦理", "Stoic" to "斯多葛",
        "being" to "存在", "mind" to "心灵", "will" to "意志", "justice" to "正义", "truth" to "真理", "doubt" to "怀疑",
        "logic" to "逻辑", "self" to "自我", "duty" to "责任", "meaning" to "意义", "essence" to "本质", "choice" to "选择",
        "dialectic" to "辩证", "soul" to "灵魂", "consciousness" to "意识", "utility" to "功利", "the Way" to "道", "butterfly" to "蝴蝶",
    )
    val CODE = topic(
        "function" to "函数", "loop" to "循环", "compile" to "编译", "null" to "空值", "kernel" to "内核", "deploy" to "部署",
        "commit" to "提交", "merge" to "合并", "token" to "词元", "vector" to "向量", "tensor" to "张量", "gradient" to "梯度",
        "prompt" to "提示词", "agent" to "智能体", "cache" to "缓存", "bug" to "漏洞", "query" to "查询", "index" to "索引",
        "embedding" to "嵌入", "latency" to "延迟", "server" to "服务器", "API" to "接口", "regex" to "正则", "recursion" to "递归",
    )
    val LAW = topic(
        "contract" to "合同", "divorce" to "离婚", "attorney" to "律师", "clause" to "条款", "verdict" to "裁决", "appeal" to "上诉",
        "custody" to "监护权", "settlement" to "和解", "lawsuit" to "诉讼", "statute" to "法规", "plaintiff" to "原告",
        "witness" to "证人", "evidence" to "证据", "notary" to "公证", "liability" to "责任险", "precedent" to "判例",
        "jury" to "陪审团", "motion" to "动议", "brief" to "诉状", "hearing" to "听证", "court" to "法庭", "bail" to "保释",
        "lease" to "租约", "testament" to "遗嘱",
    )
    val FOOD = topic(
        "bread" to "面包", "coffee" to "咖啡", "mug" to "马克杯", "espresso" to "浓缩咖啡", "recipe" to "食谱", "pasta" to "意面",
        "butter" to "黄油", "saffron" to "藏红花", "noodles" to "面条", "dumpling" to "饺子", "tea" to "茶", "honey" to "蜂蜜",
        "salt" to "盐", "wine" to "葡萄酒", "cheese" to "奶酪", "oven" to "烤箱", "picnic" to "野餐", "soup" to "汤",
        "lemon" to "柠檬", "chocolate" to "巧克力", "cinnamon" to "肉桂", "brunch" to "早午餐", "menu" to "菜单", "pie" to "馅饼",
    )
    val MONEY = topic(
        "bank" to "银行", "credit card" to "信用卡", "invoice" to "发票", "budget" to "预算", "refund" to "退款", "tax" to "税",
        "savings" to "储蓄", "interest" to "利息", "payment" to "付款", "mortgage" to "房贷", "free plan" to "免费套餐",
        "upgrade" to "升级", "subscription" to "订阅", "receipt" to "收据", "wallet" to "钱包", "price" to "价格",
        "discount" to "折扣", "ledger" to "账本", "loan" to "贷款", "salary" to "薪水", "tip" to "小费", "coupon" to "优惠券",
        "usage" to "用量", "limit" to "额度",
    )
    val SCIENCE = topic(
        "atom" to "原子", "orbit" to "轨道", "gravity" to "引力", "photon" to "光子", "cell" to "细胞", "gene" to "基因",
        "entropy" to "熵", "quantum" to "量子", "comet" to "彗星", "nebula" to "星云", "protein" to "蛋白质", "neuron" to "神经元",
        "fossil" to "化石", "magnet" to "磁铁", "plasma" to "等离子体", "isotope" to "同位素", "catalyst" to "催化剂",
        "enzyme" to "酶", "galaxy" to "星系", "eclipse" to "日食", "tide" to "潮汐", "volcano" to "火山", "crystal" to "晶体",
        "spectrum" to "光谱",
    )
    val VERSE = topic(
        "sonnet" to "十四行诗", "chord" to "和弦", "melody" to "旋律", "rhyme" to "韵脚", "verse" to "诗句", "waltz" to "华尔兹",
        "jazz" to "爵士", "ballad" to "民谣", "lyric" to "歌词", "rhythm" to "节奏", "chorus" to "副歌", "haiku" to "俳句",
        "elegy" to "挽歌", "violin" to "小提琴", "piano" to "钢琴", "encore" to "返场", "harmony" to "和声", "tempo" to "速度",
        "overture" to "序曲", "refrain" to "叠句", "ode" to "颂歌", "couplet" to "对联", "metaphor" to "隐喻", "stanza" to "诗节",
    )

    /** In cluster order: topic 0 is the anniversary question's. */
    val topics: List<List<Word>> = listOf(GIFTS, GARDEN, FILM, MIND, CODE, LAW, FOOD, MONEY, SCIENCE, VERSE)

    /** Every word once, in topic order: a word's place here is its cell in the painted atlas. */
    val all: List<Word> = topics.flatten()

    /** The index in [all] of word [i] of topic [t]. */
    fun index(t: Int, i: Int): Int = topics.take(t).sumOf { it.size } + i
}

package com.jamesashley.agentjones.core

/**
 * The words the vector database is drawn with: ten topics of 48 words, each a cluster on the globe and patches in the word cloud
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
        "wedding" to "婚礼", "photo album" to "相册", "locket" to "吊坠盒", "truffles" to "松露巧克力", "perfume" to "香水",
        "scarf" to "围巾", "handmade" to "手工", "mixtape" to "合辑磁带", "postcard" to "明信片", "gift card" to "礼品卡",
        "weekend away" to "周末出游", "slow dance" to "慢舞", "honeymoon" to "蜜月", "vows" to "婚誓", "heirloom" to "传家宝",
        "bow" to "蝴蝶结", "teddy bear" to "泰迪熊", "flowers" to "鲜花", "champagne" to "香槟", "breakfast in bed" to "床上早餐",
        "scrapbook" to "剪贴簿", "thank-you note" to "感谢卡", "picture frame" to "相框", "sweetheart" to "心上人",
    )
    val GARDEN = topic(
        "seed" to "种子", "soil" to "土壤", "rose" to "玫瑰", "compost" to "堆肥", "trowel" to "小铲子", "bulb" to "球根",
        "prune" to "修剪", "bloom" to "开花", "greenhouse" to "温室", "tomato" to "番茄", "basil" to "罗勒", "hedge" to "树篱",
        "mulch" to "覆盖物", "orchid" to "兰花", "sunflower" to "向日葵", "roots" to "根", "harvest" to "收获", "sprout" to "嫩芽",
        "fern" to "蕨类", "daisy" to "雏菊", "weeds" to "杂草", "lavender" to "薰衣草", "rain" to "雨", "plant" to "植物",
        "tulip" to "郁金香", "ivy" to "常春藤", "moss" to "苔藓", "petal" to "花瓣", "watering" to "浇水", "shovel" to "铁锹",
        "wheelbarrow" to "独轮车", "beehive" to "蜂箱", "earthworm" to "蚯蚓", "cucumber" to "黄瓜", "mint" to "薄荷", "thyme" to "百里香",
        "rosemary" to "迷迭香", "vine" to "藤蔓", "oak" to "橡树", "maple" to "枫树", "pollen" to "花粉", "lawn" to "草坪",
        "garden hose" to "浇水软管", "flowerpot" to "花盆", "shade" to "树荫", "frost" to "霜冻", "cherry blossom" to "樱花", "fertilizer" to "肥料",
    )
    val FILM = topic(
        "cinema" to "电影院", "noir" to "黑色电影", "reel" to "胶片", "matinee" to "日场", "close-up" to "特写",
        "director" to "导演", "premiere" to "首映", "popcorn" to "爆米花", "silent film" to "默片", "ticket" to "电影票",
        "revival" to "重映", "projector" to "放映机", "montage" to "蒙太奇", "screenplay" to "剧本", "credits" to "片尾字幕",
        "starlet" to "新星", "sequel" to "续集", "classic" to "经典", "black and white" to "黑白", "double feature" to "连映",
        "usher" to "引座员", "marquee" to "影院招牌", "frame" to "画格", "old movies" to "老电影",
        "actor" to "演员", "scene" to "场景", "studio" to "片场", "camera angle" to "机位", "soundtrack" to "原声", "western" to "西部片",
        "musical" to "歌舞片", "comedy" to "喜剧", "drama" to "剧情片", "trailer" to "预告片", "subtitles" to "字幕", "final cut" to "终剪",
        "second take" to "第二条", "spotlight" to "聚光灯", "cliffhanger" to "悬念", "plot twist" to "反转", "villain" to "反派", "hero" to "主角",
        "award" to "奖项", "fade out" to "淡出", "cameo" to "客串", "extras" to "群演", "wide shot" to "远景", "tracking shot" to "跟拍",
    )
    val MIND = topic(
        "freedom" to "自由", "liberty" to "自主", "virtue" to "美德", "reason" to "理性", "ethics" to "伦理", "Stoic" to "斯多葛",
        "being" to "存在", "mind" to "心灵", "will" to "意志", "justice" to "正义", "truth" to "真理", "doubt" to "怀疑",
        "logic" to "逻辑", "self" to "自我", "duty" to "责任", "meaning" to "意义", "essence" to "本质", "choice" to "选择",
        "dialectic" to "辩证", "soul" to "灵魂", "consciousness" to "意识", "utility" to "功利", "the Way" to "道", "butterfly" to "蝴蝶",
        "wisdom" to "智慧", "beauty" to "美", "wonder" to "惊奇", "time" to "时间", "death" to "死亡", "hope" to "希望",
        "faith" to "信念", "desire" to "欲望", "fear" to "恐惧", "courage" to "勇气", "happiness" to "幸福", "identity" to "身份",
        "knowledge" to "知识", "the good" to "善", "paradox" to "悖论", "infinity" to "无限", "nothing" to "虚无", "purpose" to "目的",
        "empathy" to "共情", "solitude" to "孤独", "intuition" to "直觉", "perception" to "感知", "care" to "关怀", "dignity" to "尊严",
    )
    val CODE = topic(
        "function" to "函数", "loop" to "循环", "compile" to "编译", "null" to "空值", "kernel" to "内核", "deploy" to "部署",
        "commit" to "提交", "merge" to "合并", "token" to "词元", "vector" to "向量", "tensor" to "张量", "gradient" to "梯度",
        "prompt" to "提示词", "agent" to "智能体", "cache" to "缓存", "bug" to "漏洞", "query" to "查询", "index" to "索引",
        "embedding" to "嵌入", "latency" to "延迟", "server" to "服务器", "API" to "接口", "regex" to "正则", "recursion" to "递归",
        "variable" to "变量", "array" to "数组", "pointer" to "指针", "thread" to "线程", "stack" to "栈", "heap" to "堆",
        "debugger" to "调试器", "terminal" to "终端", "script" to "脚本", "branch" to "分支", "pull request" to "合并请求", "unit test" to "单元测试",
        "refactor" to "重构", "database" to "数据库", "JSON" to "JSON", "model" to "模型", "weights" to "权重", "parameter" to "参数",
        "binary" to "二进制", "firewall" to "防火墙", "password" to "密码", "cloud" to "云", "syntax" to "语法", "algorithm" to "算法",
    )
    val LAW = topic(
        "contract" to "合同", "divorce" to "离婚", "attorney" to "律师", "clause" to "条款", "verdict" to "裁决", "appeal" to "上诉",
        "custody" to "监护权", "settlement" to "和解", "lawsuit" to "诉讼", "statute" to "法规", "plaintiff" to "原告",
        "witness" to "证人", "evidence" to "证据", "notary" to "公证", "liability" to "责任险", "precedent" to "判例",
        "jury" to "陪审团", "motion" to "动议", "brief" to "诉状", "hearing" to "听证", "court" to "法庭", "bail" to "保释",
        "lease" to "租约", "testament" to "遗嘱",
        "judge" to "法官", "defendant" to "被告", "subpoena" to "传票", "deposition" to "证词", "patent" to "专利", "copyright" to "版权",
        "trademark" to "商标", "warrant" to "搜查令", "alibi" to "不在场证明", "objection" to "反对", "gavel" to "法槌", "oath" to "宣誓",
        "parole" to "假释", "fine" to "罚款", "license" to "许可证", "privacy" to "隐私", "tort" to "侵权", "arbitration" to "仲裁",
        "mediation" to "调解", "constitution" to "宪法", "rights" to "权利", "the bar" to "律师资格", "small print" to "小字条款", "legal aid" to "法律援助",
    )
    val FOOD = topic(
        "bread" to "面包", "coffee" to "咖啡", "mug" to "马克杯", "espresso" to "浓缩咖啡", "recipe" to "食谱", "pasta" to "意面",
        "butter" to "黄油", "saffron" to "藏红花", "noodles" to "面条", "dumpling" to "饺子", "tea" to "茶", "honey" to "蜂蜜",
        "salt" to "盐", "wine" to "葡萄酒", "cheese" to "奶酪", "oven" to "烤箱", "picnic" to "野餐", "soup" to "汤",
        "lemon" to "柠檬", "chocolate" to "巧克力", "cinnamon" to "肉桂", "brunch" to "早午餐", "menu" to "菜单", "pie" to "馅饼",
        "garlic" to "大蒜", "pepper" to "胡椒", "olive oil" to "橄榄油", "rice" to "米饭", "sushi" to "寿司", "taco" to "墨西哥卷饼",
        "pancake" to "煎饼", "waffle" to "华夫饼", "apple" to "苹果", "peach" to "桃子", "mango" to "芒果", "avocado" to "牛油果",
        "cookie" to "曲奇", "ice cream" to "冰淇淋", "sandwich" to "三明治", "salad" to "沙拉", "curry" to "咖喱", "kitchen" to "厨房",
        "spoon" to "勺子", "frying pan" to "平底锅", "vinegar" to "醋", "yogurt" to "酸奶", "ginger" to "姜", "leftovers" to "剩菜",
    )
    val MONEY = topic(
        "bank" to "银行", "credit card" to "信用卡", "invoice" to "发票", "budget" to "预算", "refund" to "退款", "tax" to "税",
        "savings" to "储蓄", "interest" to "利息", "payment" to "付款", "mortgage" to "房贷", "free plan" to "免费套餐",
        "upgrade" to "升级", "subscription" to "订阅", "receipt" to "收据", "wallet" to "钱包", "price" to "价格",
        "discount" to "折扣", "ledger" to "账本", "loan" to "贷款", "salary" to "薪水", "tip" to "小费", "coupon" to "优惠券",
        "usage" to "用量", "limit" to "额度",
        "cash" to "现金", "coins" to "硬币", "debt" to "债务", "rent" to "房租", "bill" to "账单", "paycheck" to "工资单",
        "pension" to "养老金", "stocks" to "股票", "bonds" to "债券", "dividend" to "分红", "inflation" to "通胀", "overdraft" to "透支",
        "piggy bank" to "存钱罐", "ATM" to "取款机", "checkbook" to "支票簿", "auction" to "拍卖", "bargain" to "便宜货", "fee" to "手续费",
        "deposit" to "存款", "account" to "账户", "insurance" to "保险", "profit" to "利润", "bankrupt" to "破产", "allowance" to "零花钱",
    )
    val SCIENCE = topic(
        "atom" to "原子", "orbit" to "轨道", "gravity" to "引力", "photon" to "光子", "cell" to "细胞", "gene" to "基因",
        "entropy" to "熵", "quantum" to "量子", "comet" to "彗星", "nebula" to "星云", "protein" to "蛋白质", "neuron" to "神经元",
        "fossil" to "化石", "magnet" to "磁铁", "plasma" to "等离子体", "isotope" to "同位素", "catalyst" to "催化剂",
        "enzyme" to "酶", "galaxy" to "星系", "eclipse" to "日食", "tide" to "潮汐", "volcano" to "火山", "crystal" to "晶体",
        "spectrum" to "光谱",
        "molecule" to "分子", "electron" to "电子", "telescope" to "望远镜", "microscope" to "显微镜", "laser" to "激光", "DNA" to "DNA",
        "virus" to "病毒", "bacteria" to "细菌", "black hole" to "黑洞", "asteroid" to "小行星", "planet" to "行星", "moon" to "月亮",
        "oxygen" to "氧气", "carbon" to "碳", "evolution" to "进化", "species" to "物种", "glacier" to "冰川", "earthquake" to "地震",
        "thermometer" to "温度计", "experiment" to "实验", "hypothesis" to "假说", "relativity" to "相对论", "wavelength" to "波长", "ecosystem" to "生态系统",
    )
    val VERSE = topic(
        "sonnet" to "十四行诗", "chord" to "和弦", "melody" to "旋律", "rhyme" to "韵脚", "verse" to "诗句", "waltz" to "华尔兹",
        "jazz" to "爵士", "ballad" to "民谣", "lyric" to "歌词", "rhythm" to "节奏", "chorus" to "副歌", "haiku" to "俳句",
        "elegy" to "挽歌", "violin" to "小提琴", "piano" to "钢琴", "encore" to "返场", "harmony" to "和声", "tempo" to "速度",
        "overture" to "序曲", "refrain" to "叠句", "ode" to "颂歌", "couplet" to "对联", "metaphor" to "隐喻", "stanza" to "诗节",
        "poem" to "诗", "song" to "歌", "guitar" to "吉他", "drum" to "鼓", "cello" to "大提琴", "trumpet" to "小号",
        "flute" to "长笛", "opera" to "歌剧", "symphony" to "交响乐", "lullaby" to "摇篮曲", "blues" to "蓝调", "hymn" to "赞美诗",
        "limerick" to "打油诗", "free verse" to "自由诗", "alliteration" to "头韵", "muse" to "缪斯", "bard" to "吟游诗人", "quartet" to "四重奏",
        "solo" to "独奏", "crescendo" to "渐强", "sheet music" to "乐谱", "duet" to "二重唱", "folk song" to "民歌", "serenade" to "小夜曲",
    )

    /** In cluster order: topic 0 is the anniversary question's. */
    val topics: List<List<Word>> = listOf(GIFTS, GARDEN, FILM, MIND, CODE, LAW, FOOD, MONEY, SCIENCE, VERSE)

    /** Every word once, in topic order: a word's place here is its cell in the painted atlas. */
    val all: List<Word> = topics.flatten()

    /** The index in [all] of word [i] of topic [t]. */
    fun index(t: Int, i: Int): Int = topics.take(t).sumOf { it.size } + i
}

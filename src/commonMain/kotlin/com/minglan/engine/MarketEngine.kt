package com.minglan.engine

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.setValue
import com.minglan.model.Candle
import com.minglan.model.IndexQuote
import com.minglan.model.Market
import com.minglan.model.NewsItem
import com.minglan.model.OrderBookLevel
import com.minglan.model.PricePoint
import com.minglan.model.Stock
import com.minglan.model.TradingTick
import com.minglan.util.nextCalendarDate
import com.minglan.util.formatTradeDate
import com.minglan.util.roundTo
import com.minglan.util.tradingTimeLabel
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** 单次分配替换列表末尾元素，避免 dropLast + plus 产生两次列表拷贝。 */
internal fun <T> replaceLastItem(list: List<T>, item: T): List<T> {
    if (list.isEmpty()) return listOf(item)
    val out = ArrayList<T>(list.size)
    out.addAll(list.subList(0, list.size - 1))
    out.add(item)
    return out
}

/** 单次分配追加元素并在超出上限时丢弃最旧项。 */
internal fun <T> appendCapped(list: List<T>, item: T, cap: Int): List<T> {
    if (list.size < cap) {
        val out = ArrayList<T>(list.size + 1)
        out.addAll(list)
        out.add(item)
        return out
    }
    val out = ArrayList<T>(cap)
    out.addAll(list.subList(list.size - cap + 1, list.size))
    out.add(item)
    return out
}

data class SectorSummary(
    val name: String,
    val changePct: Double,
    val amountYi: Double,
    val netInflowYi: Double,
    val leaderName: String,
    val count: Int,
)

@Stable
class MarketEngine {
    val stocks = mutableStateMapOf<String, Stock>()
    val watchlist = mutableStateListOf<String>()
    val indices = mutableStateListOf<IndexQuote>()
    val newsFeed = mutableStateListOf<NewsItem>()
    // 纯引擎内部漂移量，不被 UI 观察：使用普通 HashMap，避免每个 tick 写入快照状态
    val sectorDrift = HashMap<String, Double>()
    val ticksFeed = mutableStateMapOf<String, List<TradingTick>>()

    var simMinute by mutableIntStateOf(72)
    var dayIndex by mutableIntStateOf(21)
    var tickCounter by mutableLongStateOf(0L)
    var liveEnabled by mutableStateOf(true)
    var speedIndex by mutableIntStateOf(0)

    // 真实行情（腾讯财经）运行状态
    val realOrderBook = mutableStateMapOf<String, Pair<List<OrderBookLevel>, List<OrderBookLevel>>>()
    val realKlineLoaded = mutableStateSetOf<String>()
    val realIntradayLoaded = mutableStateSetOf<String>()
    val realFiveDayLoaded = mutableStateSetOf<String>()
    var realConnected by mutableStateOf(false)
    var realFetching by mutableStateOf(false)
    var realStatusText by mutableStateOf("本地模拟行情源")
    var lastRealSyncLabel by mutableStateOf("--:--:--")
    var calendarY by mutableIntStateOf(2026)
    var calendarM by mutableIntStateOf(12)
    var calendarD by mutableIntStateOf(29)
    var onAutoNextDay: (() -> Unit)? = null

    /** 当前详情页正在查看的标的：仅它需要逐 tick 维护日K/逐笔流，避免全市场 50 只标的高频重建列表。 */
    var chartFocusCode: String? = null

    fun focusChart(code: String?) {
        chartFocusCode = code
        if (code != null) {
            val s = stocks[code] ?: return
            val last = s.daily.lastOrNull() ?: return
            s.daily = replaceLastItem(s.daily, last.copy(
                close = s.price,
                high = max(last.high, s.high),
                low = if (last.low > 0) min(last.low, s.low) else s.low,
                volume = s.volume,
            ))
        }
    }

    private var newsSeq = 1000L
    private var cachedLabelMinute = -1
    private var cachedLabelValue = ""

    private fun labelFor(minute: Int): String {
        if (minute != cachedLabelMinute) {
            cachedLabelMinute = minute
            cachedLabelValue = tradingTimeLabel(minute)
        }
        return cachedLabelValue
    }
    private val random = Random(20261229)
    private val newsPool = listOf(
        NewsItem(1, "09:45", "工信部召开人工智能与算力产业推进会，部署新一代智算集群建设", "会议强调加快国产高端芯片与高速光模块规模化商用，智算基础设施补贴政策有望年内落地。", "人工智能", 1, true),
        NewsItem(2, "10:02", "多家晶圆厂上调产能利用率预期，先进制程订单排期延至下季度", "产业链调研显示，AI 推理芯片与车规级 MCU 拉货动能强劲，半导体设备与材料环节同步受益。", "半导体", 1, true),
        NewsItem(3, "10:18", "碳酸锂现货报价企稳回升，头部电池厂排产环比提升 12%", "下游储能需求超预期叠加旺季备货，锂电产业链库存周转天数显著下降。", "新能源", 1, false),
        NewsItem(4, "10:31", "部分白酒渠道批价承压，经销商备货趋于谨慎", "渠道调研反馈节前回款节奏放缓，终端动销分化明显，机构提示短期库存去化压力。", "白酒消费", -1, false),
        NewsItem(5, "10:47", "创新药出海授权交易再下一城，国产双抗管线获跨国药企高额首付款", "年内 License-out 总金额同比大幅增长，创新药国际化估值重塑逻辑持续强化。", "医药生物", 1, true),
        NewsItem(6, "11:05", "央行开展大额公开市场逆回购操作，维护季末流动性合理充裕", "资金面利率中枢小幅回落，大金融板块估值修复空间获机构关注。", "金融", 1, false),
        NewsItem(7, "11:20", "新款智能驾驶车型预售订单突破 5 万台，城市 NOA 渗透率快速提升", "高阶智驾平权趋势明确，激光雷达、域控制器与智能座舱产业链需求旺盛。", "智能车", 1, true),
        NewsItem(8, "13:08", "海外市场芯片出口管制传闻扰动，短期风险偏好边际收敛", "市场人士指出传闻尚未获得官方证实，板块短期或现情绪性波动。", "半导体", -1, true),
        NewsItem(9, "13:25", "南向资金净买入额持续放大，港股互联网龙头获集中加仓", "港股通成交活跃度创阶段新高，平台经济回购力度加大提振市场信心。", "港股科技", 1, false),
        NewsItem(10, "13:46", "英伟达新一代数据中心 GPU 供不应求，云厂商资本开支指引超预期", "全球 AI 算力军备竞赛延续，美股半导体与云计算板块盘前走强。", "美股科技", 1, true),
        NewsItem(11, "14:02", "券商板块异动拉升，两市成交额连续突破万亿大关", "市场风险偏好回暖带动经纪与两融业务预期改善，头部券商估值处于历史低位。", "金融", 1, false),
        NewsItem(12, "14:18", "光伏产业链部分环节报价竞争加剧，行业自律限产协议仍在磋商", "部分二三线厂商开工率下调，市场关注产能出清节奏。", "新能源", -1, false),
        NewsItem(13, "14:35", "医保目录谈判落地，多款国产创新药成功纳入且降幅温和", "政策鼓励真创新信号明确，具备差异化管线的药企商业化前景向好。", "医药生物", 1, false),
        NewsItem(14, "14:52", "大模型推理成本大幅下降，企业级 AI 应用商业化进程提速", "多家软件厂商发布基于原生 Agent 的行业解决方案，应用端付费转化率显著提升。", "人工智能", 1, false),
        NewsItem(15, "09:52", "高端白酒批价环比回暖，中秋国庆旺季备货窗口开启", "渠道信心逐步修复，头部酒企控量挺价策略见效。", "白酒消费", 1, false),
        NewsItem(16, "10:12", "美债收益率波动上行，部分高估值成长股短线承压", "交易员重新定价海外降息路径，高久期资产短期波动加大。", "美股科技", -1, false),
    )

    val sectors: List<String> = listOf(
        "半导体", "人工智能", "新能源", "智能车", "白酒消费", "金融", "医药生物", "港股科技", "美股科技"
    )

    init {
        seedStocks()
        seedIndices()
        resetSectorDrift()
        newsFeed.addAll(newsPool.take(8).reversed().mapIndexed { idx, n -> n.copy(id = idx + 1L, timeLabel = tradingTimeLabel(72 - idx * 6)) })
        watchlist.addAll(
            listOf(
                "600519.SH", "300750.SZ", "688981.SH", "00700.HK", "NVDA.US", "002594.SZ",
                "300059.SZ", "601127.SH", "01810.HK", "002230.SZ"
            )
        )
    }

    private fun resetSectorDrift() {
        sectors.forEach { sectorDrift[it] = random.nextDouble(-0.0012, 0.0012) }
    }

    private fun seedStocks() {
        data class Seed(
            val code: String, val name: String, val market: Market, val sector: String,
            val price: Double, val lot: Int, val pe: Double, val pb: Double,
            val capYi: Double, val vol: Double, val desc: String, val decimals: Int = 2,
        )

        val fxHk = 0.92
        val fxUs = 7.18
        val seeds = listOf(
            Seed("600519.SH", "贵州茅台", Market.SH, "白酒消费", 1488.0, 100, 22.4, 7.8, 18690.0, 0.42, "中国白酒龙头，核心大单品飞天茅台具备稀缺品牌壁垒与极强定价权，渠道护城河深厚。"),
            Seed("000858.SZ", "五粮液", Market.SZ, "白酒消费", 128.6, 100, 16.8, 3.6, 4990.0, 0.65, "浓香型白酒龙头，第八代五粮液为核心大单品，品牌矩阵覆盖高端与次高端价格带。"),
            Seed("600809.SH", "山西汾酒", Market.SH, "白酒消费", 186.4, 100, 19.5, 5.2, 2274.0, 0.78, "清香型白酒鼻祖，青花系列全国化扩张稳步推进，省外市场营收占比持续提升。"),
            Seed("000568.SZ", "泸州老窖", Market.SZ, "白酒消费", 136.2, 100, 14.9, 4.1, 2005.0, 0.71, "浓香国酒代表，国窖1573稳居高端白酒前三，数智营销体系赋能渠道精细化运营。"),

            Seed("688981.SH", "中芯国际", Market.SH, "半导体", 88.6, 100, 68.5, 4.2, 7062.0, 2.85, "中国大陆晶圆代工龙头，提供 0.35 微米至先进节点多平台集成电路制造服务。"),
            Seed("002371.SZ", "北方华创", Market.SZ, "半导体", 412.5, 100, 42.3, 7.4, 2194.0, 1.12, "国内半导体设备平台型龙头，刻蚀、薄膜沉积、清洗、炉管设备全面布局。"),
            Seed("603501.SH", "韦尔股份", Market.SH, "半导体", 126.8, 100, 35.6, 5.9, 1542.0, 1.64, "全球领先 CIS 图像传感器设计企业，手机高端主摄与车载视觉份额持续扩张。"),
            Seed("688041.SH", "海光信息", Market.SH, "半导体", 152.4, 100, 98.2, 12.6, 3543.0, 2.34, "国产高端处理器领军企业，DCU 深算系列与高端 CPU 受益国产算力自主可控。"),
            Seed("688256.SH", "寒武纪", Market.SH, "半导体", 618.0, 100, 210.0, 26.5, 2580.0, 3.15, "人工智能芯片独角兽，云端训练与推理芯片产品线持续放量，生态体系不断完善。"),

            Seed("002230.SZ", "科大讯飞", Market.SZ, "人工智能", 52.8, 100, 76.4, 6.1, 1221.0, 2.46, "智能语音与认知智能国家队，星火大模型赋能教育、医疗、办公多场景落地。"),
            Seed("300308.SZ", "中际旭创", Market.SZ, "人工智能", 168.4, 100, 28.7, 8.9, 1886.0, 3.72, "全球光模块龙头，800G/1.6T 高速光模块深度绑定海外头部云计算客户。"),
            Seed("300502.SZ", "新易盛", Market.SZ, "人工智能", 134.2, 100, 31.2, 9.4, 951.0, 4.15, "高速光通信模块核心供应商，海外数通市场份额快速提升，盈利能力行业领先。"),
            Seed("601138.SH", "工业富联", Market.SH, "人工智能", 26.45, 100, 22.1, 3.8, 5252.0, 1.08, "全球精密制造与 AI 服务器龙头，云计算设备与高速交换机业务高速增长。"),
            Seed("000977.SZ", "浪潮信息", Market.SZ, "人工智能", 48.9, 100, 33.5, 4.6, 719.0, 3.05, "国内 AI 服务器领军品牌，互联网与运营商智算中心建设核心供应商。"),

            Seed("300750.SZ", "宁德时代", Market.SZ, "新能源", 186.4, 100, 21.6, 4.5, 8209.0, 1.36, "全球动力电池与储能电池双料龙头，神行、麒麟电池技术引领行业迭代。"),
            Seed("601012.SH", "隆基绿能", Market.SH, "新能源", 18.65, 100, 0.0, 2.1, 1413.0, 1.95, "全球光伏硅片与组件龙头，BC 电池转换效率屡创世界纪录，引领光伏技术变革。"),
            Seed("300274.SZ", "阳光电源", Market.SZ, "新能源", 88.2, 100, 17.8, 5.4, 1828.0, 2.12, "全球光伏逆变器与储能系统龙头，海外大储与工商业储能渠道优势显著。"),
            Seed("002460.SZ", "赣锋锂业", Market.SZ, "新能源", 36.8, 100, 0.0, 1.7, 742.0, 2.68, "全球锂生态全产业链布局企业，覆盖锂矿资源开发、锂盐深加工与固态电池研发。"),

            Seed("002594.SZ", "比亚迪", Market.SZ, "智能车", 268.5, 100, 24.8, 5.1, 7812.0, 1.42, "新能源汽车全球销冠，垂直整合电池、电机、电控与半导体，海外出海加速。"),
            Seed("601127.SH", "赛力斯", Market.SH, "智能车", 128.4, 100, 36.2, 7.2, 1938.0, 2.84, "与华为联合打造 AITO 问界高端品牌，M9/M7 系列在豪华新能源 SUV 市场持续热销。"),
            Seed("02015.HK", "理想汽车-W", Market.HK, "智能车", 96.8, 100, 18.4, 2.8, 2051.0, 1.12, "家庭智能电动车领军企业，增程与纯电双平台并进，超充网络加速布局。"),
            Seed("09868.HK", "小鹏汽车-W", Market.HK, "智能车", 58.6, 100, 0.0, 2.9, 1115.0, 1.86, "智驾科技标杆车企，XNGP 端到端大模型全场景贯通，MONA 系列打开大众市场。"),

            Seed("601318.SH", "中国平安", Market.SH, "金融", 48.2, 100, 8.9, 1.0, 8779.0, 0.86, "综合金融与医疗健康养老集团，寿险改革成效显现，负债端与投资端双轮驱动。"),
            Seed("600036.SH", "招商银行", Market.SH, "金融", 36.5, 100, 6.8, 0.96, 9208.0, 0.52, "零售银行标杆，高净值客户 AUM 持续增长，资产质量稳健、分红率领先同业。"),
            Seed("300059.SZ", "东方财富", Market.SZ, "金融", 24.68, 100, 32.4, 3.9, 3895.0, 3.46, "互联网财富管理龙头，证券经纪与基金代销市占率稳居互联网券商首位。"),
            Seed("600030.SH", "中信证券", Market.SH, "金融", 26.85, 100, 16.2, 1.4, 3980.0, 1.18, "国内综合实力最强券商之一，投行、机构业务与跨境金融协同优势突出。"),

            Seed("600276.SH", "恒瑞医药", Market.SH, "医药生物", 46.8, 100, 52.6, 6.8, 2984.0, 1.28, "创新药研发龙头，肿瘤、自免、代谢管线梯队丰富，对外授权交易频频落地。"),
            Seed("300760.SZ", "迈瑞医疗", Market.SZ, "医药生物", 248.6, 100, 26.5, 8.2, 3014.0, 0.68, "医疗器械国产龙头，生命信息支持、体外诊断与医学影像三大产线全球布局。"),
            Seed("603259.SH", "药明康德", Market.SH, "医药生物", 58.9, 100, 19.8, 3.3, 1702.0, 1.74, "全球医药外包 CRDMO 龙头，一体化服务平台粘性极高，多肽产能加速扩张。"),
            Seed("688271.SH", "联影医疗", Market.SH, "医药生物", 138.5, 100, 48.2, 5.6, 1142.0, 0.92, "高端医学影像设备国产龙头，MR、CT、PET-CT 打破外资垄断并加速出海。"),

            Seed("00700.HK", "腾讯控股", Market.HK, "港股科技", 482.6, 100, 21.5, 3.8, 44500.0, 0.42, "中国互联网社交与游戏巨头，微信生态视频号、小程序及混元 AI 驱动高质量增长。"),
            Seed("09988.HK", "阿里巴巴-W", Market.HK, "港股科技", 118.4, 100, 17.2, 2.1, 22650.0, 0.68, "电商与云计算双引擎，淘天集团用户体验升级，阿里云受益 AI 大模型推理需求爆发。"),
            Seed("03690.HK", "美团-W", Market.HK, "港股科技", 156.8, 100, 24.6, 4.2, 9560.0, 0.95, "本地生活服务平台龙头，即时零售万物到家打开长期增长空间，经营效率持续优化。"),
            Seed("01810.HK", "小米集团-W", Market.HK, "港股科技", 36.45, 200, 28.4, 4.8, 9120.0, 1.45, "人车家全生态闭环成型，智能手机高端化突破，汽车业务交付量与毛利率超预期。"),
            Seed("09999.HK", "网易-S", Market.HK, "港股科技", 168.5, 100, 16.4, 3.4, 5340.0, 0.38, "自研精品游戏与音乐教育生态，多款重磅新游全球发行，游戏流水稳健。"),

            Seed("NVDA.US", "英伟达", Market.US, "美股科技", 138.4, 1, 45.2, 38.5, 33800.0, 1.85, "全球 AI 计算与 GPU 霸主，CUDA 生态构筑极深护城河，Blackwell 架构全面放量。", 2),
            Seed("AAPL.US", "苹果", Market.US, "美股科技", 232.6, 1, 34.8, 46.2, 35200.0, 0.62, "全球消费电子与软硬件生态巨头，Apple Intelligence 推动端侧换机周期。", 2),
            Seed("MSFT.US", "微软", Market.US, "美股科技", 428.5, 1, 33.6, 11.8, 31800.0, 0.58, "全球云计算与生产力软件领导者，Azure AI 与 Copilot 商业化变现领先。", 2),
            Seed("TSLA.US", "特斯拉", Market.US, "美股科技", 352.8, 1, 98.5, 16.4, 11350.0, 3.42, "全球电动车与智能驾驶先锋，FSD 完全自动驾驶订阅率与 Robotaxi 进展备受瞩目。", 2),
            Seed("AVGO.US", "博通", Market.US, "美股科技", 224.3, 1, 38.2, 14.5, 10520.0, 1.36, "定制 AI 算力 ASIC 与网络芯片龙头，VMware 整合后软件业务现金流强劲。", 2),
            Seed("GOOG.US", "谷歌", Market.US, "美股科技", 196.2, 1, 22.8, 6.4, 24100.0, 0.84, "搜索与广告基本盘稳健，Gemini 大模型与 Google Cloud 构建全栈 AI 优势。", 2),
        )

        for (s in seeds) {
            val decimals = when (s.market) {
                Market.HK -> if (s.price > 300) 1 else 2
                else -> s.decimals
            }
            val fx = when (s.market) {
                Market.HK -> fxHk
                Market.US -> fxUs
                else -> 1.0
            }
            val limitPct = if (s.code.startsWith("300") || s.code.startsWith("688")) 0.20 else 0.10
            val prevClose = (s.price / (1.0 + random.nextDouble(-0.016, 0.024)) * 100.0).let { (it + 0.5).toInt() / 100.0 }
            val openPrice = (prevClose * (1.0 + random.nextDouble(-0.008, 0.008)) * 100.0).toInt() / 100.0
            val stock = Stock(
                code = s.code,
                symbol = s.code.substringBefore('.'),
                name = s.name,
                market = s.market,
                sector = s.sector,
                lotSize = s.lot,
                decimals = decimals,
                fxToCny = fx,
                limitPct = limitPct,
                pe = s.pe,
                pb = s.pb,
                totalCapYi = s.capYi,
                floatCapYi = s.capYi * 0.88,
                description = s.desc,
                initialPrice = s.price,
                initialPrevClose = prevClose,
                initialOpen = openPrice,
                initialHigh = max(s.price, openPrice),
                initialLow = min(s.price, openPrice),
                initialVolume = 0.0,
                initialTurnoverRate = 0.0,
                initialPoints = emptyList(),
                initialDaily = emptyList(),
                initialFiveDay = emptyList(),
            )
            val stockRand = Random(s.code.hashCode())
            val generated = buildHistory(stock, stockRand, s.vol / 100.0 * 0.75, simMinute)
            stock.daily = generated.daily
            stock.fiveDay = generated.prevFourDays
            stock.points = generated.intraday.first
            stock.high = generated.intraday.second
            stock.low = generated.intraday.third
            stock.volume = generated.volume
            stock.amount = generated.amount
            stock.turnoverRate = s.vol * (0.32 + stockRand.nextDouble() * 0.22)
            stocks[s.code] = stock
            ticksFeed[s.code] = initialTicks(stock)
        }
    }

    private data class HistResult(
        val daily: List<Candle>,
        val prevFourDays: List<PricePoint>,
        val intraday: Triple<List<PricePoint>, Double, Double>,
        val volume: Double,
        val amount: Double,
    )

    private fun buildHistory(stock: Stock, rnd: Random, volStep: Double, targetMinute: Int): HistResult {
        // 119 historical daily candles ending at yesterday's close (prevClose)
        val dates = recentTradingDates(119, calendarY, calendarM, calendarD)
        val rawCloses = ArrayList<Double>(119)
        var c = 100.0
        rawCloses.add(c)
        repeat(118) {
            val drift = sin(it / 14.0 + stock.code.length) * 0.0012
            c *= (1.0 + drift + (rnd.nextDouble() - 0.5) * volStep * 4.2)
            rawCloses.add(max(c, 5.0))
        }
        val scale = stock.prevClose / rawCloses.last()
        val daily = ArrayList<Candle>(121)
        var prev = rawCloses.first() * scale * (1 - volStep)
        for (i in 0 until 119) {
            val close = rawCloses[i] * scale
            val open = prev
            val high = max(open, close) * (1.0 + rnd.nextDouble(0.002, volStep * 3.2))
            val low = min(open, close) * (1.0 - rnd.nextDouble(0.002, volStep * 3.2))
            val baseVol = stock.floatCapYi * 1e8 / stock.prevClose * 0.024
            val v = baseVol * (0.55 + rnd.nextDouble() * 1.2)
            daily.add(Candle(dates[i], open.roundTo(stock.decimals), high.roundTo(stock.decimals), low.roundTo(stock.decimals), close.roundTo(stock.decimals), v))
            prev = close
        }
        val todayCandle = Candle(
            label = "今日",
            open = stock.open,
            high = stock.high,
            low = stock.low,
            close = stock.price,
            volume = stock.volume,
        )
        daily.add(todayCandle)

        // Previous 4 days intraday (49 sample points spaced 5 trading minutes), encoded minuteIndex = d*241 + m
        val fiveDay = ArrayList<PricePoint>(4 * 49)
        for (d in 0 until 4) {
            // daily[115..118] 为昨日及之前 4 个交易日，daily[119] 是今日 K 线
            val dayCandle = daily[115 + d]
            val dayClose = dayCandle.close
            val startP = dayCandle.open
            val dayPoints = ArrayList<PricePoint>(49)
            var p = startP
            var daySum = 0.0
            for (k in 0 until 49) {
                val m = k * 5
                p = if (k == 48) dayClose else (p * (1.0 + (rnd.nextDouble() - 0.5) * volStep * 2.2))
                val rp = p.roundTo(stock.decimals)
                daySum += rp
                val runAvg = daySum / (k + 1)
                val barV = stock.floatCapYi * 1e8 / stock.prevClose * 0.0005 * (0.5 + rnd.nextDouble()) * (if (k < 6 || k > 43) 1.6 else 0.85)
                dayPoints.add(
                    PricePoint(
                        minuteIndex = d * 241 + m,
                        label = tradingTimeLabel(m),
                        price = rp,
                        avg = runAvg.roundTo(stock.decimals),
                        volume = barV,
                    )
                )
            }
            fiveDay.addAll(dayPoints)
        }

        val intra = generateIntraday(stock, rnd, volStep, targetMinute, stock.price)
        return HistResult(daily, fiveDay, intra, intra.first.sumOf { it.volume }, intra.first.sumOf { it.volume * it.price })
    }

    private fun generateIntraday(
        stock: Stock,
        rnd: Random,
        volStep: Double,
        targetMinute: Int,
        endPrice: Double,
    ): Triple<List<PricePoint>, Double, Double> {
        val raw = ArrayList<Double>(targetMinute + 1)
        var p = stock.open
        raw.add(p)
        for (m in 1..targetMinute) {
            val progress = m.toDouble() / (targetMinute + 1.0)
            // Pull curve toward endPrice so the curve terminates naturally at live price.
            val targetPull = (endPrice - p) / (targetMinute - m + 1.0) * 0.85
            val wave = sin(m / 11.0 + stock.symbol.length) * endPrice * volStep * 0.35
            p = p + targetPull + (rnd.nextDouble() - 0.5) * endPrice * volStep * 0.9 + wave * 0.15
            val upper = stock.prevClose * (1.0 + if (stock.hasPriceLimit) stock.limitPct else 0.3)
            val lower = stock.prevClose * (1.0 - if (stock.hasPriceLimit) stock.limitPct else 0.3)
            p = p.coerceIn(lower, upper)
            raw.add(p)
        }
        val scaleAdjust = endPrice - raw.last()
        val points = ArrayList<PricePoint>(targetMinute + 1)
        var cumVol = 0.0
        var cumAmount = 0.0
        var hi = stock.open
        var lo = stock.open
        val baseMinuteVol = stock.floatCapYi * 1e8 / stock.prevClose * 0.000085
        for (m in 0..targetMinute) {
            val factor = (m.toDouble() / (targetMinute + 1)).pow(0.8)
            val price = (raw[m] + scaleAdjust * factor).roundTo(stock.decimals)
            val v = baseMinuteVol * (1.6 - m / 220.0) * (0.5 + rnd.nextDouble())
            cumVol += v
            cumAmount += v * price
            val avg = (cumAmount / cumVol.coerceAtLeast(1.0)).roundTo(stock.decimals)
            if (price > hi) hi = price
            if (price < lo) lo = price
            points.add(PricePoint(m, tradingTimeLabel(m), price, avg, v))
        }
        return Triple(points, hi.roundTo(stock.decimals), lo.roundTo(stock.decimals))
    }

    private fun recentTradingDates(count: Int, y: Int, m: Int, d: Int): List<String> {
        val all = ArrayList<Triple<Int, Int, Int>>()
        var cy = 2025
        var cm = 1
        var cd = 1
        var weekday = 2 // 2025-01-01 is Wednesday (Mon=0 -> 2)
        val target = y * 10000 + m * 100 + d
        while (cy * 10000 + cm * 100 + cd < target) {
            if (weekday < 5) all.add(Triple(cy, cm, cd))
            val nxt = nextCalendarDate(cy, cm, cd)
            cy = nxt.first; cm = nxt.second; cd = nxt.third
            weekday = (weekday + 1) % 7
        }
        return all.takeLast(count).map { formatTradeDate(it.first, it.second, it.third) }
    }

    private fun initialTicks(stock: Stock): List<TradingTick> {
        val rnd = Random(stock.code.hashCode() + 7)
        val base = ArrayList<TradingTick>(16)
        val startMin = (simMinute - 12).coerceAtLeast(0)
        for (i in 0 until 16) {
            val m = (startMin + (i * (simMinute - startMin + 1)) / 16).coerceIn(0, simMinute)
            val p = (stock.price + stock.prevClose * (rnd.nextDouble() - 0.5) * 0.004).roundTo(stock.decimals)
            val rawQty = (rnd.nextDouble(0.5, 12.0) * (if (stock.isAshare) 100 else 200)).toInt()
            base.add(
                TradingTick(
                    time = tradingTimeLabel(m),
                    price = p,
                    volume = if (stock.isAshare) max(100, (rawQty / 100) * 100) else max(1, rawQty),
                    direction = if (p >= stock.prevClose) 1 else -1,
                )
            )
        }
        return base
    }

    private fun seedIndices() {
        val rnd = Random(8848)
        data class IdxDef(val id: String, val name: String, val basePrice: Double, val market: Market)
        val defs = listOf(
            IdxDef("IDX_SH", "上证指数", 3386.42, Market.SH),
            IdxDef("IDX_SZ", "深证成指", 10586.35, Market.SZ),
            IdxDef("IDX_CYB", "创业板指", 2184.67, Market.SZ),
            IdxDef("IDX_KC", "科创50", 986.35, Market.SH),
            IdxDef("IDX_HSI", "恒生指数", 19842.6, Market.HK),
            IdxDef("IDX_HST", "恒生科技", 4456.8, Market.HK),
            IdxDef("IDX_NDX", "纳斯达克", 19468.2, Market.US),
            IdxDef("IDX_SPX", "标普500", 5986.4, Market.US),
        )
        for ((i, def) in defs.withIndex()) {
            val p = def.basePrice
            val realPrev = (p / (1.0 + rnd.nextDouble(-0.003, 0.011)) * 100.0).toInt() / 100.0
            val tempStock = Stock(
                code = def.id, symbol = def.id, name = def.name, market = def.market,
                sector = "指数", lotSize = 100, decimals = 2, fxToCny = 1.0, limitPct = 0.1,
                pe = 15.0, pb = 1.5, totalCapYi = 100000.0, floatCapYi = 100000.0, description = "",
                initialPrice = p, initialPrevClose = realPrev, initialOpen = realPrev * 1.001,
                initialHigh = p, initialLow = realPrev, initialVolume = 1.0, initialTurnoverRate = 1.0,
                initialPoints = emptyList(), initialDaily = emptyList(), initialFiveDay = emptyList(),
            )
            val pts = generateIntraday(tempStock, Random(100 + i), 0.0018, simMinute, p).first
            val iq = IndexQuote(def.id, def.name, def.market, p, realPrev, pts)
            indices.add(iq)
        }
    }

    fun weeklyCandles(stock: Stock, chunkSize: Int = 5): List<Candle> = aggregateCandles(stock.daily, chunkSize)

    private fun aggregateCandles(source: List<Candle>, chunk: Int): List<Candle> {
        if (source.size <= chunk) return source
        val out = ArrayList<Candle>()
        var i = source.size % chunk
        if (i == 0) i = chunk
        while (i <= source.size) {
            val end = min(i, source.size)
            val sub = source.subList(max(0, end - chunk), end)
            if (sub.isNotEmpty()) {
                out.add(
                    Candle(
                        label = sub.last().label,
                        open = sub.first().open,
                        high = sub.maxOf { it.high },
                        low = sub.minOf { it.low },
                        close = sub.last().close,
                        volume = sub.sumOf { it.volume },
                    )
                )
            }
            if (end >= source.size) break
            i += chunk
        }
        return out
    }

    fun fiveDaySeries(stock: Stock): List<PricePoint> {
        val today = stock.points.map { it.copy(minuteIndex = 4 * 241 + it.minuteIndex) }
        return stock.fiveDay + today
    }

    fun sectorSummary(name: String): SectorSummary {
        val list = stocks.values.filter { it.sector == name }
        if (list.isEmpty()) return SectorSummary(name, 0.0, 0.0, 0.0, "--", 0)
        val avgPct = list.map { it.changePct }.average()
        val amountYi = list.sumOf { it.amount * it.fxToCny } / 1e8
        val netInflow = list.sumOf { it.changePct * it.amount * it.fxToCny / 1e8 } * 0.18
        val leader = list.maxByOrNull { it.changePct }
        return SectorSummary(name, avgPct, amountYi, netInflow, leader?.name ?: "--", list.size)
    }

    fun sectorSummaries(): List<SectorSummary> = sectors.map { sectorSummary(it) }

    fun orderBook(stock: Stock): Pair<List<OrderBookLevel>, List<OrderBookLevel>> {
        val tick = stock.tickSize
        val p = stock.price
        val baseQty = (stock.floatCapYi * 1e8 / p * 0.00006).toInt().coerceAtLeast(if (stock.isAshare) 200 else 50)
        val seedOffset = abs(stock.code.hashCode() % 97)

        fun levelQty(idx: Int, salt: Int): Int {
            val h = ((tickCounter * 31 + idx * 17 + salt * 13 + seedOffset) % 97 + 97) % 97
            return (baseQty * (0.45 + (h / 97.0) * 1.8)).toInt().coerceAtLeast(if (stock.isAshare) 100 else 1)
        }

        val bestBid = (floor((p - tick * 0.3) / tick) * tick).roundTo(stock.decimals)
        val bestAsk = (floor((p + tick * 0.7) / tick) * tick).roundTo(stock.decimals)
        val bids = (0 until 5).map { i ->
            OrderBookLevel(((bestBid - i * tick).coerceAtLeast(0.01)).roundTo(stock.decimals), levelQty(i, 3))
        }
        val asks = (0 until 5).map { i ->
            OrderBookLevel(((bestAsk + i * tick).coerceAtLeast(tick)).roundTo(stock.decimals), levelQty(i, 9))
        }
        return bids to asks
    }

    fun toggleWatchlist(code: String): Boolean {
        return if (watchlist.contains(code)) {
            watchlist.remove(code)
            false
        } else {
            watchlist.add(code)
            true
        }
    }

    fun injectNews(item: NewsItem) {
        val stamped = item.copy(id = ++newsSeq, timeLabel = tradingTimeLabel(simMinute))
        newsFeed.add(0, stamped)
        if (newsFeed.size > 60) newsFeed.removeAt(newsFeed.lastIndex)
        val targets = stocks.values.filter {
            if (stamped.sector != null) it.sector == stamped.sector else it.code.hashCode() % 7 == 0
        }
        if (!realConnected) {
            targets.forEach { s ->
                s.newsBias += stamped.direction * if (stamped.important) 0.0075 else 0.0042
                val bump = s.price * stamped.direction * if (stamped.important) 0.0032 else 0.0018
                updateStockPrice(s, bump, recordVolumeFactor = 2.4)
            }
            sectorDrift[stamped.sector ?: ""] = (sectorDrift[stamped.sector] ?: 0.0) + stamped.direction * 0.0025
        }
    }

    fun triggerManualNews(positive: Boolean): NewsItem {
        val candidates = newsPool.filter { if (positive) it.direction >= 0 else it.direction < 0 }
        val fresh = candidates.filter { c -> newsFeed.take(8).none { it.title == c.title } }
        val base = (if (fresh.isNotEmpty()) fresh else candidates).random(random)
        val item = base.copy(id = ++newsSeq, timeLabel = tradingTimeLabel(simMinute))
        injectNews(item)
        return item.copy(id = newsSeq, timeLabel = tradingTimeLabel(simMinute))
    }

    private fun updateStockPrice(stock: Stock, delta: Double, recordVolumeFactor: Double = 1.0) {
        val old = stock.price
        var next = (old + delta).roundTo(stock.decimals)
        if (stock.hasPriceLimit) {
            next = next.coerceIn(stock.limitDown, stock.limitUp)
        }
        next = next.coerceAtLeast(stock.tickSize)
        val dir = when {
            next > old + 1e-9 -> 1
            next < old - 1e-9 -> -1
            else -> 0
        }
        if (stock.lastTickDir != dir) stock.lastTickDir = dir
        if (stock.price != next) stock.price = next
        if (next > stock.high) stock.high = next
        if (next < stock.low) stock.low = next
        val v = (stock.floatCapYi * 1e8 / next * 0.000042 * (0.3 + random.nextDouble(1.4)) * recordVolumeFactor)
        stock.volume += v
        stock.amount += v * next
        stock.turnoverRate += v / (stock.floatCapYi * 1e8 / next) * 100.0

        val curMin = simMinute
        val pts = stock.points
        if (pts.isNotEmpty()) {
            val avgPrice = (stock.amount / stock.volume.coerceAtLeast(1.0)).roundTo(stock.decimals)
            val newPoint = PricePoint(curMin, labelFor(curMin), next, avgPrice, v * 0.55)
            stock.points = if (pts.last().minuteIndex >= curMin) {
                replaceLastItem(pts, newPoint)
            } else {
                appendCapped(pts, newPoint, 242)
            }
        }
        // 日K只服务详情页图表：仅当前聚焦标的逐 tick 更新，其余标的在打开详情时由 focusChart 补正
        if (stock.code == chartFocusCode && stock.daily.isNotEmpty()) {
            val last = stock.daily.last()
            stock.daily = replaceLastItem(stock.daily, last.copy(
                close = next,
                high = max(last.high, stock.high),
                low = if (last.low > 0) min(last.low, stock.low) else stock.low,
                volume = stock.volume,
            ))
        }
    }

    fun tick() {
        tickCounter++
        if (simMinute >= 241) {
            onAutoNextDay?.invoke()
            return
        }
        simMinute += 1

        // Decay sector shocks & add slow rotation wave
        sectorDrift.keys.toList().forEach { k ->
            val wave = sin(tickCounter / 36.0 + k.length * 1.3) * 0.00009
            sectorDrift[k] = (sectorDrift[k] ?: 0.0) * 0.975 + wave
        }

        // 单次遍历完成个股更新并按市场累计涨跌幅，替代指数循环内 8 次全市场 filter/map
        var shSum = 0.0; var shCount = 0
        var szSum = 0.0; var szCount = 0
        var hkSum = 0.0; var hkCount = 0
        var usSum = 0.0; var usCount = 0
        for (s in stocks.values) {
            s.newsBias *= 0.92
            val sectorMove = sectorDrift[s.sector] ?: 0.0
            val volScale = if (s.pe > 60 || s.sector == "半导体" || s.sector == "人工智能") 1.35 else 1.0
            val noise = (random.nextDouble() - 0.5) * 0.0028 * volScale
            val reversion = (s.prevClose - s.price) / s.prevClose * 0.006
            val shock = sectorMove * 0.22 + s.newsBias * 0.16 + noise + reversion
            updateStockPrice(s, s.price * shock)
            val pct = s.changePct
            when (s.market) {
                Market.SH -> { shSum += pct; shCount++ }
                Market.SZ -> { szSum += pct; szCount++ }
                Market.HK -> { hkSum += pct; hkCount++ }
                Market.US -> { usSum += pct; usCount++ }
            }
        }
        val shAvg = if (shCount > 0) shSum / shCount else 0.0
        val szAvg = if (szCount > 0) szSum / szCount else 0.0
        val hkAvg = if (hkCount > 0) hkSum / hkCount else 0.0
        val usAvg = if (usCount > 0) usSum / usCount else 0.0
        val minuteText = labelFor(simMinute)

        for ((idx, iq) in indices.withIndex()) {
            val avgPct = when (idx) {
                0, 3 -> shAvg
                1, 2 -> szAvg
                4, 5 -> hkAvg
                else -> usAvg
            }
            val prev = iq.price
            val targetDelta = iq.prevClose * (avgPct / 100.0 * 0.015 + (random.nextDouble() - 0.5) * 0.0005)
            val next = (prev + targetDelta).coerceAtLeast(1.0).roundTo(2)
            if (iq.price != next) iq.price = next
            val lastPts = iq.points
            if (lastPts.isNotEmpty()) {
                val newP = lastPts.last().copy(minuteIndex = simMinute, label = minuteText, price = next)
                iq.points = if (lastPts.last().minuteIndex >= simMinute) replaceLastItem(lastPts, newP) else appendCapped(lastPts, newP, 242)
            }
        }

        // 逐笔成交流只在详情页可见：仅维护当前聚焦标的，避免每 tick 重建 10 份列表
        val focusCode = chartFocusCode
        if (focusCode != null) {
            val s = stocks[focusCode]
            if (s != null) {
                val dir = if (s.lastTickDir != 0) s.lastTickDir else if (random.nextBoolean()) 1 else -1
                val tickObj = TradingTick(
                    time = minuteText,
                    price = s.price,
                    volume = (random.nextInt(1, 60) * if (s.isAshare) 100 else 20).coerceAtLeast(1),
                    direction = dir,
                )
                val oldTicks = ticksFeed[s.code]
                val nextTicks = ArrayList<TradingTick>(25)
                nextTicks.add(tickObj)
                if (oldTicks != null) {
                    val keep = min(24, oldTicks.size)
                    for (i in 0 until keep) nextTicks.add(oldTicks[i])
                }
                ticksFeed[s.code] = nextTicks
            }
        }

        if (tickCounter % 12L == 0L) {
            val fresh = newsPool.filter { candidate -> newsFeed.take(10).none { it.title == candidate.title } }
            val poolToUse = if (fresh.isNotEmpty()) fresh else newsPool
            val nextNews = poolToUse[(tickCounter / 12L % poolToUse.size).toInt()]
            injectNews(nextNews)
        }
    }

    fun restorePricesAndClock(savedMinute: Int, savedDay: Int, prices: Map<String, Double>) {
        simMinute = savedMinute.coerceIn(0, 241)
        dayIndex = savedDay
        for ((code, savedPrice) in prices) {
            val s = stocks[code] ?: continue
            val ratio = savedPrice / s.price
            val openP = (s.open * ratio).roundTo(s.decimals)
            val prevP = (s.prevClose * ratio).roundTo(s.decimals)
            val highP = (s.high * ratio).roundTo(s.decimals)
            val lowP = (s.low * ratio).roundTo(s.decimals)
            s.price = savedPrice
            s.prevClose = prevP
            s.open = openP
            s.high = max(highP, savedPrice).roundTo(s.decimals)
            s.low = min(lowP, savedPrice).roundTo(s.decimals)
            val intra = generateIntraday(s, Random(code.hashCode() + savedDay), 0.0014, simMinute, savedPrice)
            s.points = intra.first
            s.high = max(s.high, intra.second).roundTo(s.decimals)
            s.low = min(s.low, intra.third).roundTo(s.decimals)
            if (s.daily.isNotEmpty()) {
                val last = s.daily.last()
                s.daily = s.daily.dropLast(1) + last.copy(open = openP, close = savedPrice, high = s.high, low = s.low)
            }
        }
        indices.forEach { iq ->
            val intra = generateIntraday(
                Stock(
                    code = iq.id, symbol = iq.id, name = iq.name, market = iq.market, sector = "指数",
                    lotSize = 100, decimals = 2, fxToCny = 1.0, limitPct = 0.1, pe = 15.0, pb = 1.5,
                    totalCapYi = 1e5, floatCapYi = 1e5, description = "", initialPrice = iq.price,
                    initialPrevClose = iq.prevClose, initialOpen = iq.prevClose, initialHigh = iq.price,
                    initialLow = iq.prevClose, initialVolume = 1.0, initialTurnoverRate = 1.0,
                    initialPoints = emptyList(), initialDaily = emptyList(), initialFiveDay = emptyList(),
                ),
                Random(iq.id.hashCode()), 0.0016, simMinute, iq.price
            )
            iq.points = intra.first
        }
    }

    fun rolloverIntradayToNextDay(newCalendar: Triple<Int, Int, Int>) {
        val prevDateLabel = formatTradeDate(calendarM, calendarD)
        val fullTodayByStock = stocks.mapValues { it.value.points }
        calendarY = newCalendar.first
        calendarM = newCalendar.second
        calendarD = newCalendar.third
        dayIndex += 1
        simMinute = 0
        // 日结后清空真实图表缓存标记，待联网时由行情循环重新拉取当前真实交易日数据
        realIntradayLoaded.clear()
        realFiveDayLoaded.clear()
        realKlineLoaded.clear()
        for (s in stocks.values) {
            val fullToday = fullTodayByStock[s.code] ?: emptyList()
            // 保留最近 3 个完整交易日（槽位 1..3）并前移到槽位 0..2，把今日完整分时放到槽位 3
            val prevDays = s.fiveDay
                .filter { it.minuteIndex in 241 until 4 * 241 }
                .map { it.copy(minuteIndex = it.minuteIndex - 241) }
            val shifted = fullToday
                .filter { it.minuteIndex in 0..240 }
                .map { it.copy(minuteIndex = 3 * 241 + it.minuteIndex) }
            s.fiveDay = (prevDays + shifted).takeLast(964)
            val oldClose = s.price
            val completedCandle = Candle(prevDateLabel, s.open, s.high, s.low, oldClose, s.volume)
            s.prevClose = oldClose
            s.open = oldClose
            s.price = oldClose
            s.high = oldClose
            s.low = oldClose
            s.volume = 0.0
            s.amount = 0.0
            s.turnoverRate = 0.0
            s.newsBias = 0.0
            s.points = listOf(PricePoint(0, tradingTimeLabel(0), oldClose, oldClose, 0.0))
            s.daily = appendCapped(s.daily.dropLast(1), completedCandle, 119) + listOf(
                Candle("今日", oldClose, oldClose, oldClose, oldClose, 0.0)
            )
            ticksFeed[s.code] = emptyList()
        }
        indices.forEach { iq ->
            iq.prevClose = iq.price
            iq.points = listOf(PricePoint(0, tradingTimeLabel(0), iq.price, iq.price, 0.0))
        }
        resetSectorDrift()
    }
}

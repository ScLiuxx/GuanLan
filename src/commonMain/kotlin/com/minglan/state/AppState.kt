package com.minglan.state

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.minglan.data.TencentDataSource
import com.minglan.engine.MarketEngine
import com.minglan.engine.TradingEngine
import com.minglan.model.AccountSnapshot
import com.minglan.model.AppSettingsData
import com.minglan.model.OrderSide
import com.minglan.model.OrderType
import com.minglan.platform.PlatformBridge
import com.minglan.util.formatTradeDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import top.yukonga.miuix.kmp.basic.SnackbarHostState

enum class MainTab(val label: String) {
    MARKET("行情"),
    WATCHLIST("自选"),
    TRADE("交易"),
    PORTFOLIO("资产"),
    INSIGHTS("复盘"),
}

enum class PickerMode {
    SELECT_FOR_TRADE,
    MANAGE_WATCHLIST,
    SELECT_DETAIL,
}

data class TicketRequest(
    val code: String,
    val side: OrderSide,
    val price: Double? = null,
    val type: OrderType = OrderType.LIMIT,
    val seq: Long = 0L,
)

data class PendingConfirmOrder(
    val code: String,
    val side: OrderSide,
    val type: OrderType,
    val price: Double,
    val qty: Int,
)

@Serializable
data class SavedBundle(
    val account: AccountSnapshot,
    val watchlist: List<String>,
    val settings: AppSettingsData,
    val prices: Map<String, Double>,
)

@Stable
class AppState private constructor(
    val market: MarketEngine,
    val trading: TradingEngine,
    initialSettings: AppSettingsData,
) {
    var settings by mutableStateOf(initialSettings)
    var currentTab by mutableIntStateOf(0)
    var detailCode by mutableStateOf<String?>(null)
    var selectedIndexId by mutableStateOf<String?>(null)
    var pickerMode by mutableStateOf<PickerMode?>(null)
    var pickerSourceQuick by mutableStateOf(false)
    var lastTradeSide by mutableStateOf(OrderSide.BUY)
    var showSettings by mutableStateOf(false)
    var showResetDialog by mutableStateOf(false)
    var showSettleDialog by mutableStateOf(false)

    // Quick trade sheet (used from detail page / watchlist / market)
    var quickTradeRequest by mutableStateOf<TicketRequest?>(null)
    var ticketRequest by mutableStateOf<TicketRequest?>(null)
    var orderConfirm by mutableStateOf<PendingConfirmOrder?>(null)
    var screenerPrefillSector by mutableStateOf<String?>(null)

    val snackbarHostState = SnackbarHostState()
    val pendingToasts = mutableStateListOf<String>()
    var marketRefreshing by mutableStateOf(false)
        private set

    private var ticketSeq = 1L
    private var saveTickCounter = 0
    private var realWarmupDone = false
    private var lastRealDetailCode: String? = null
    private var lastDetailSyncCycle = -1000

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    init {
        market.liveEnabled = initialSettings.liveEnabled
        market.speedIndex = initialSettings.speedIndex
        market.onAutoNextDay = { settleNextDay(auto = true) }
    }

    fun notify(message: String) {
        if (message.isNotBlank()) pendingToasts.add(message)
    }

    fun updateSettings(transform: (AppSettingsData) -> AppSettingsData) {
        val prev = settings
        settings = transform(settings)
        market.liveEnabled = settings.liveEnabled
        market.speedIndex = settings.speedIndex
        // 关闭真实行情时立即同步断开状态，避免主循环在轮询循环清理前先调用 doTick 触发误日结
        if (prev.useRealData && !settings.useRealData) detachRealData()
        save()
    }

    /** 断开真实行情并回退本地模拟：清理真实图表缓存并把收盘时刻回拨到可继续模拟的时段。 */
    private fun detachRealData() {
        if (market.realConnected || market.realOrderBook.isNotEmpty()) {
            market.realConnected = false
            market.realFetching = false
            market.realOrderBook.clear()
            market.realKlineLoaded.clear()
            market.realIntradayLoaded.clear()
            market.realFiveDayLoaded.clear()
            market.simMinute = market.simMinute.coerceIn(20, 180)
        }
        realWarmupDone = false
        lastRealDetailCode = null
    }

    fun openDetail(code: String) {
        detailCode = code
    }

    fun toggleWatch(code: String) {
        val added = market.toggleWatchlist(code)
        val s = market.stocks[code]
        notify(if (added) "已加入自选：${s?.name ?: code}" else "已移出自选：${s?.name ?: code}")
        save()
    }

    fun openQuickTrade(code: String, side: OrderSide, price: Double? = null, type: OrderType = OrderType.LIMIT) {
        lastTradeSide = side
        quickTradeRequest = TicketRequest(code, side, price, type, ++ticketSeq)
    }

    fun goTradeTab(code: String, side: OrderSide, price: Double? = null, type: OrderType = OrderType.LIMIT) {
        ticketRequest = TicketRequest(code, side, price, type, ++ticketSeq)
        lastTradeSide = side
        currentTab = MainTab.TRADE.ordinal
        detailCode = null
    }

    fun fillTradeTicket(code: String, side: OrderSide = lastTradeSide, price: Double? = null, type: OrderType = OrderType.LIMIT) {
        lastTradeSide = side
        ticketRequest = TicketRequest(code, side, price, type, ++ticketSeq)
    }

    fun updateQuickTrade(code: String, side: OrderSide, price: Double? = null, type: OrderType = OrderType.LIMIT) {
        lastTradeSide = side
        quickTradeRequest = TicketRequest(code, side, price, type, ++ticketSeq)
    }

    fun requestOrder(code: String, side: OrderSide, type: OrderType, price: Double, qty: Int, closeSheetOnSuccess: Boolean = false) {
        if (settings.confirmOrder) {
            orderConfirm = PendingConfirmOrder(code, side, type, price, qty)
        } else {
            val r = executeOrder(code, side, type, price, qty)
            if (r && closeSheetOnSuccess) quickTradeRequest = null
        }
    }

    fun executeOrder(code: String, side: OrderSide, type: OrderType, price: Double, qty: Int): Boolean {
        val s = market.stocks[code] ?: run {
            notify("未找到标的：$code")
            return false
        }
        val result = trading.placeOrder(s, side, type, price, qty, market, settings.tPlusOne)
        notify(result.message)
        if (result.success) save()
        return result.success
    }

    fun cancelOrder(orderId: String) {
        val r = trading.cancelOrder(orderId)
        notify(r.message)
        save()
    }

    fun doTick() {
        market.tick()
        val filled = trading.onMarketTick(market, settings.tPlusOne)
        notifyFills(filled)
        saveTickCounter++
        if (saveTickCounter % 20 == 0) save()
    }

    fun doRealMarketTick() {
        val filled = trading.onMarketTick(market, settings.tPlusOne)
        notifyFills(filled)
        saveTickCounter++
        if (saveTickCounter % 20 == 0) save()
    }

    /**
     * 下拉刷新：立即向腾讯财经拉取全市场最新报价，并同步当前详情标的的分时 / 五档 / K线。
     * 本地模拟模式不联网，仅给出提示；刷新期间由 [marketRefreshing] 驱动 Miuix PullToRefresh 指示器。
     */
    suspend fun refreshMarketNow() {
        if (marketRefreshing) return
        marketRefreshing = true
        try {
            if (!settings.useRealData) {
                notify("当前为本地多因子模拟行情；在设置中开启「真实行情数据」后可下拉联网刷新")
                return
            }
            val mapping = LinkedHashMap<String, String>()
            for (st in market.stocks.values) mapping[TencentDataSource.quoteCodeOf(st)] = st.code
            for (iq in market.indices) TencentDataSource.indexTcodes[iq.id]?.let { mapping[it] = iq.id }
            val quotes = try {
                TencentDataSource.fetchQuotes(mapping)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                emptyMap()
            }
            if (quotes.size >= 5) {
                applyQuotesSnapshot(quotes)
                market.realConnected = true
                market.realFetching = false
                market.realStatusText = "腾讯财经实时行情 · 已连接"
                val cur = detailCode
                if (cur != null) {
                    try {
                        TencentDataSource.syncStockCharts(market, cur, force = true)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                    }
                }
                notify("已刷新 ${quotes.size} 只标的实时行情")
            } else {
                notify("腾讯行情暂不可达，请稍后重试或使用本地模拟行情")
            }
        } finally {
            // 保留最短指示时长，避免网络极快时指示器一闪而过；页面切换取消协程时也必须复位状态
            withContext(NonCancellable) {
                delay(280)
                marketRefreshing = false
            }
        }
    }

    /**
     * 单次快照提交应用全市场报价：当前详情与自选股优先写入，
     * 一次提交完成全部状态更新，避免多次分帧提交带来多余整屏重绘。
     */
    private fun applyQuotesSnapshot(quotes: Map<String, TencentDataSource.QuoteSnap>) {
        if (quotes.isEmpty()) return
        TencentDataSource.syncCalendarFromQuotes(market, quotes.values)
        val ordered = LinkedHashMap<String, TencentDataSource.QuoteSnap>(quotes.size)
        val focus = market.chartFocusCode
        if (focus != null) quotes[focus]?.let { ordered[focus] = it }
        for (code in market.watchlist) {
            if (!ordered.containsKey(code)) quotes[code]?.let { ordered[code] = it }
        }
        for ((k, v) in quotes) {
            if (!ordered.containsKey(k)) ordered[k] = v
        }
        // 单次快照提交应用全部报价：当前详情/自选优先写入，但避免多次分帧提交带来多余整屏重绘
        TencentDataSource.applyQuotesBatch(market, ordered)
        market.tickCounter++
        market.lastRealSyncLabel = PlatformBridge.currentTimeLabel()
    }

    private fun notifyFills(filled: List<com.minglan.model.OrderRecord>) {
        if (filled.isEmpty()) return
        for (o in filled.take(2)) {
            val s = market.stocks[o.code]
            notify("限价委托成交：${o.side.label} ${s?.name ?: o.code} ${o.filledQty}股 @ ${o.avgFillPrice}")
        }
        if (filled.size > 2) notify("另有 ${filled.size - 2} 笔挂单同步成交")
    }

    /**
     * 腾讯真实行情轮询循环（每 3 秒批量刷新全市场报价，每 15 秒刷新当前详情分时，K线/五日按需同步）。
     * 连续失败 3 次自动回退本地模拟，并在后续轮询中尝试自动恢复真实连接。
     */
    suspend fun runRealDataLoop() = coroutineScope {
        var cycle = 0
        var failStreak = 0
        var lastWarmupCycle = -1000
        var warmUpJob: Job? = null
        var detailJob: Job? = null

        while (true) {
            val s = settings
            if (!s.useRealData) {
                detachRealData()
                market.realStatusText = "本地多因子模拟行情"
                failStreak = 0
                detailJob?.cancel()
                warmUpJob?.cancel()
                delay(600)
                continue
            }

            if (!s.liveEnabled) {
                detailJob?.cancel()
                detailJob = null
                warmUpJob?.cancel()
                warmUpJob = null
                realWarmupDone = false
                lastRealDetailCode = null
                market.realStatusText = if (market.realConnected) "腾讯实时行情已暂停刷新" else "行情推送已暂停"
                delay(500)
                continue
            }

            val shouldPollQuotes = when {
                market.realConnected -> cycle % 6 == 0
                failStreak in 1..2 -> cycle % 5 == 0
                failStreak >= 3 -> cycle % 20 == 0
                else -> true
            }
            if (shouldPollQuotes) {
                val mapping = LinkedHashMap<String, String>()
                for (st in market.stocks.values) mapping[TencentDataSource.quoteCodeOf(st)] = st.code
                for (iq in market.indices) TencentDataSource.indexTcodes[iq.id]?.let { mapping[it] = iq.id }

                val quotes = runCatching { TencentDataSource.fetchQuotes(mapping) }.getOrDefault(emptyMap())
                if (quotes.size >= 5) {
                    applyQuotesSnapshot(quotes)
                    market.realConnected = true
                    market.realStatusText = "腾讯财经实时行情 · 已连接"
                    market.realFetching = false
                    failStreak = 0
                } else {
                    failStreak++
                    if (failStreak < 3) {
                        market.realFetching = true
                        market.realStatusText = "正在连接腾讯行情（重试 $failStreak/3）…"
                    } else {
                        market.realOrderBook.clear()
                        market.realConnected = false
                        market.realFetching = false
                        market.realStatusText = "腾讯行情暂不可达，已回退本地模拟"
                    }
                }
            }

            if (market.realConnected) {
                val curDetail = detailCode
                if (curDetail == null) {
                    if (lastRealDetailCode != null) {
                        detailJob?.cancel()
                        detailJob = null
                        lastRealDetailCode = null
                    }
                } else {
                    val detailDue = curDetail != lastRealDetailCode || cycle - lastDetailSyncCycle >= 30
                    if (detailDue && !(detailJob?.isActive == true && lastRealDetailCode == curDetail)) {
                        // 切换标的时取消旧请求，立即同步新标的，避免被上一只股票的慢请求阻塞
                        detailJob?.cancel()
                        lastRealDetailCode = curDetail
                        lastDetailSyncCycle = cycle
                        detailJob = launch {
                            try {
                                TencentDataSource.syncStockCharts(market, curDetail)
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (_: Throwable) {
                            }
                        }
                    }
                }
                // 日K / 五日按需在打开详情时拉取，后台只预热迷你走势所需的分时数据
                val hasMissingCharts = market.stocks.values.any { st ->
                    !market.realIntradayLoaded.contains(st.code)
                }
                // 首次全量预热；若个别标的因网络抖动拉取失败，每 60 秒（120 个轮询周期）仅补拉缺失分时
                val shouldWarmUp = !realWarmupDone || (hasMissingCharts && cycle - lastWarmupCycle >= 120)
                if (shouldWarmUp && warmUpJob?.isActive != true) {
                    realWarmupDone = true
                    lastWarmupCycle = cycle
                    warmUpJob = launch {
                        try {
                            TencentDataSource.warmUpUniverse(market, detailCode ?: market.watchlist.firstOrNull())
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            realWarmupDone = false
                            throw e
                        } catch (_: Throwable) {
                            // 异常后保持已完成标记，等待下一轮定时补拉，避免失败时高频重试
                        }
                    }
                }
            }
            // 注：离线回退时的模拟撮合统一由 App.kt 主循环调用 doTick() 驱动，此处不再重复 tick

            cycle = (cycle + 1) % 1000000
            delay(if (!market.realConnected && failStreak >= 3) 900L else 500L)
        }
    }

    fun settleNextDay(auto: Boolean = false) {
        val r = trading.settleNextDay(market)
        notify(if (auto) "交易时段已结束，自动进入下一交易日（T+1 已解冻）" else r.message)
        orderConfirm = null
        // 日结后真实图表缓存已失效，重新预热并立即同步当前详情
        realWarmupDone = false
        lastRealDetailCode = null
        lastDetailSyncCycle = -1000
        save()
    }

    fun resetAccount(capital: Double, seedPositions: Boolean) {
        trading.resetToDemo(market, capital, seedPositions)
        orderConfirm = null
        showResetDialog = false
        lastRealDetailCode = null
        lastDetailSyncCycle = -1000
        notify(if (seedPositions) "账户已重置：${(capital / 10000).toInt()}万初始资金并注入示例组合" else "账户已重置为纯现金 ${(capital / 10000).toInt()}万")
        save()
    }

    fun exportCsv() {
        val name = "MingLan_Statement_${market.calendarY}-${formatTradeDate(market.calendarM, market.calendarD)}.csv"
        val hint = PlatformBridge.downloadTextFile(name, trading.exportCsv(market))
        notify(hint)
    }

    fun save() {
        try {
            val bundle = SavedBundle(
                account = trading.toSnapshot(market),
                watchlist = market.watchlist.toList(),
                settings = settings,
                prices = market.stocks.mapValues { it.value.price },
            )
            PlatformBridge.saveLocal(STORAGE_KEY, json.encodeToString(SavedBundle.serializer(), bundle))
        } catch (_: Exception) {
        }
    }

    companion object {
        const val STORAGE_KEY = "minglan_pro_saved_v1"

        fun createInitial(): AppState {
            val market = MarketEngine()
            val raw = PlatformBridge.loadLocal(STORAGE_KEY)
            if (!raw.isNullOrBlank()) {
                val parsed = runCatching {
                    val j = Json { ignoreUnknownKeys = true }
                    j.decodeFromString(SavedBundle.serializer(), raw)
                }.getOrNull()
                if (parsed != null) {
                    val trading = runCatching {
                        TradingEngine.fromSnapshot(
                            parsed.account,
                            market,
                            parsed.prices,
                        )
                    }.getOrNull()
                    if (trading != null) {
                        if (parsed.watchlist.isNotEmpty()) {
                            market.watchlist.clear()
                            market.watchlist.addAll(parsed.watchlist.filter { market.stocks.containsKey(it) })
                        }
                        return AppState(market, trading, parsed.settings)
                    }
                }
            }
            val trading = TradingEngine.createDemo(market, 1_000_000.0, true)
            return AppState(market, trading, AppSettingsData())
        }
    }
}

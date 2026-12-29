package com.minglan.state

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.minglan.engine.MarketEngine
import com.minglan.engine.TradingEngine
import com.minglan.model.AccountSnapshot
import com.minglan.model.AppSettingsData
import com.minglan.model.OrderSide
import com.minglan.model.OrderType
import com.minglan.platform.PlatformBridge
import com.minglan.util.formatTradeDate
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

    private var ticketSeq = 1L
    private var saveTickCounter = 0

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
        settings = transform(settings)
        market.liveEnabled = settings.liveEnabled
        market.speedIndex = settings.speedIndex
        save()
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
        for (o in filled.take(2)) {
            val s = market.stocks[o.code]
            notify("限价委托成交：${o.side.label} ${s?.name ?: o.code} ${o.filledQty}股 @ ${o.avgFillPrice}")
        }
        if (filled.size > 2) notify("另有 ${filled.size - 2} 笔挂单同步成交")
        saveTickCounter++
        if (saveTickCounter % 8 == 0) save()
    }

    fun settleNextDay(auto: Boolean = false) {
        val r = trading.settleNextDay(market)
        notify(if (auto) "交易时段已结束，自动进入下一交易日（T+1 已解冻）" else r.message)
        save()
    }

    fun resetAccount(capital: Double, seedPositions: Boolean) {
        trading.resetToDemo(market, capital, seedPositions)
        orderConfirm = null
        showResetDialog = false
        notify(if (seedPositions) "账户已重置：${(capital / 10000).toInt()}万初始资金并注入示例组合" else "账户已重置为纯现金 ${(capital / 10000).toInt()}万")
        save()
    }

    fun exportCsv() {
        val name = "MingLan_Statement_${market.calendarY}-${formatTradeDate(market.calendarM, market.calendarD)}.csv"
        PlatformBridge.downloadTextFile(name, trading.exportCsv(market))
        notify("交割单 CSV 已生成，请在浏览器下载记录中查看")
    }

    fun save() {
        runCatching {
            val bundle = SavedBundle(
                account = trading.toSnapshot(market),
                watchlist = market.watchlist.toList(),
                settings = settings,
                prices = market.stocks.mapValues { it.value.price },
            )
            PlatformBridge.saveLocal(STORAGE_KEY, json.encodeToString(SavedBundle.serializer(), bundle))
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
                    val trading = runCatching { TradingEngine.fromSnapshot(parsed.account, market, parsed.prices) }.getOrNull()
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

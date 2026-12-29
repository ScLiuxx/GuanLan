package com.minglan.model

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable

enum class Market(val label: String, val shortLabel: String, val currencySymbol: String) {
    SH("沪市", "沪", "¥"),
    SZ("深市", "深", "¥"),
    HK("港股", "港", "HK$"),
    US("美股", "美", "$");
}

enum class OrderSide(val label: String) {
    BUY("买入"),
    SELL("卖出")
}

enum class OrderType(val label: String) {
    LIMIT("限价委托"),
    MARKET("市价委托")
}

enum class OrderStatus(val label: String) {
    PENDING("挂单中"),
    FILLED("已成交"),
    CANCELLED("已撤单"),
    REJECTED("已废单")
}

data class PricePoint(
    val minuteIndex: Int,
    val label: String,
    val price: Double,
    val avg: Double,
    val volume: Double,
)

data class Candle(
    val label: String,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
)

data class OrderBookLevel(
    val price: Double,
    val volume: Int,
)

data class TradingTick(
    val time: String,
    val price: Double,
    val volume: Int,
    val direction: Int,
)

@Serializable
data class NewsItem(
    val id: Long,
    val timeLabel: String,
    val title: String,
    val summary: String,
    val sector: String?,
    val direction: Int,
    val important: Boolean = false,
)

@Serializable
data class OrderRecord(
    val id: String,
    val code: String,
    val side: OrderSide,
    val type: OrderType,
    val limitPrice: Double,
    val quantity: Int,
    val filledQty: Int,
    val avgFillPrice: Double,
    val status: OrderStatus,
    val timeLabel: String,
    val dayIndex: Int,
    val feeCny: Double,
    val note: String = "",
)

@Serializable
data class TradeRecord(
    val id: String,
    val orderId: String,
    val code: String,
    val side: OrderSide,
    val price: Double,
    val quantity: Int,
    val amountCny: Double,
    val feeCny: Double,
    val timeLabel: String,
    val dayIndex: Int,
    val realizedPnlCny: Double = 0.0,
)

@Serializable
data class Position(
    val code: String,
    val shares: Int,
    val todayBought: Int = 0,
    val avgCostCny: Double,
)

@Serializable
data class EquityPoint(
    val label: String,
    val equity: Double,
    val benchmark: Double,
)

@Serializable
data class AccountSnapshot(
    val initialCapital: Double,
    val cashCny: Double,
    val positions: List<Position>,
    val orders: List<OrderRecord>,
    val trades: List<TradeRecord>,
    val equityCurve: List<EquityPoint>,
    val intradayEquity: List<Double>,
    val prevDayEquity: Double,
    val benchmarkAnchor: Double,
    val dayIndex: Int,
    val calendarY: Int,
    val calendarM: Int,
    val calendarD: Int,
    val simMinute: Int,
    val realizedTodayCny: Double,
    val totalFeesCny: Double,
    val closedWins: Int,
    val closedTotal: Int,
    val closedProfitSum: Double,
    val closedLossSum: Double,
    val lastTickTimestamp: String,
    val benchmarkDayStartPct: Double = 0.0,
)

@Serializable
data class AppSettingsData(
    val darkMode: Int = 0,
    val useMonet: Boolean = false,
    val seedColorIndex: Int = 0,
    val redUp: Boolean = true,
    val tPlusOne: Boolean = true,
    val confirmOrder: Boolean = false,
    val hideAssets: Boolean = false,
    val liveEnabled: Boolean = true,
    val speedIndex: Int = 0,
    val showSparklines: Boolean = true,
    val showCandleMA: Boolean = true,
    val predictiveBack: Boolean = true,
    val useRealData: Boolean = true,
)

data class OrderResult(
    val success: Boolean,
    val message: String,
    val filled: Boolean = false,
    val orderId: String = "",
)

data class FeeBreakdown(
    val commission: Double,
    val stampDuty: Double,
    val transferFee: Double,
) {
    val total: Double get() = commission + stampDuty + transferFee
}

@Stable
class Stock(
    val code: String,
    val symbol: String,
    val name: String,
    val market: Market,
    val sector: String,
    val lotSize: Int,
    val decimals: Int,
    val fxToCny: Double,
    val limitPct: Double,
    val pe: Double,
    val pb: Double,
    val totalCapYi: Double,
    val floatCapYi: Double,
    val description: String,
    initialPrice: Double,
    initialPrevClose: Double,
    initialOpen: Double,
    initialHigh: Double,
    initialLow: Double,
    initialVolume: Double,
    initialTurnoverRate: Double,
    initialPoints: List<PricePoint>,
    initialDaily: List<Candle>,
    initialFiveDay: List<PricePoint>,
) {
    var price by mutableDoubleStateOf(initialPrice)
    var prevClose by mutableDoubleStateOf(initialPrevClose)
    var open by mutableDoubleStateOf(initialOpen)
    var high by mutableDoubleStateOf(initialHigh)
    var low by mutableDoubleStateOf(initialLow)
    var volume by mutableDoubleStateOf(initialVolume)
    var amount by mutableDoubleStateOf(initialVolume * initialPrice)
    var turnoverRate by mutableDoubleStateOf(initialTurnoverRate)
    var points by mutableStateOf(initialPoints)
    var daily by mutableStateOf(initialDaily)
    var fiveDay by mutableStateOf(initialFiveDay)
    var lastTickDir by mutableIntStateOf(0)
    var newsBias by mutableDoubleStateOf(0.0)

    val isAshare: Boolean get() = market == Market.SH || market == Market.SZ
    val hasPriceLimit: Boolean get() = isAshare
    val currency: String get() = market.currencySymbol
    val changeAmount: Double get() = price - prevClose
    val changePct: Double get() = if (prevClose == 0.0) 0.0 else (price - prevClose) / prevClose * 100.0
    val amplitudePct: Double get() = if (prevClose == 0.0) 0.0 else (high - low) / prevClose * 100.0
    val marketCapYi: Double get() = totalCapYi * (if (prevClose == 0.0) 1.0 else price / prevClose)
    val limitUp: Double get() = (prevClose * (1.0 + limitPct) * 100.0 + 0.5).toInt() / 100.0
    val limitDown: Double get() = (prevClose * (1.0 - limitPct) * 100.0 + 0.5).toInt() / 100.0
    val tickSize: Double get() = when (market) {
        // 港交所价位表（按价格区间递增的最小变动单位）
        Market.HK -> when {
            price >= 500.0 -> 0.5
            price >= 200.0 -> 0.2
            price >= 100.0 -> 0.1
            price >= 20.0 -> 0.05
            price >= 10.0 -> 0.02
            price >= 5.0 -> 0.01
            price >= 1.0 -> 0.005
            price >= 0.5 -> 0.002
            else -> 0.001
        }
        else -> 0.01
    }
}

@Stable
class IndexQuote(
    val id: String,
    val name: String,
    val market: Market,
    initialPrice: Double,
    initialPrevClose: Double,
    initialPoints: List<PricePoint>,
) {
    var price by mutableDoubleStateOf(initialPrice)
    var prevClose by mutableDoubleStateOf(initialPrevClose)
    var points by mutableStateOf(initialPoints)
    val changePct: Double get() = if (prevClose == 0.0) 0.0 else (price - prevClose) / prevClose * 100.0
    val changeAmount: Double get() = price - prevClose
}

package com.minglan.engine

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import com.minglan.model.AccountSnapshot
import com.minglan.model.EquityPoint
import com.minglan.model.FeeBreakdown
import com.minglan.model.Market
import com.minglan.model.OrderRecord
import com.minglan.model.OrderResult
import com.minglan.model.OrderSide
import com.minglan.model.OrderStatus
import com.minglan.model.OrderType
import com.minglan.model.Position
import com.minglan.model.Stock
import com.minglan.model.TradeRecord
import com.minglan.util.fixed
import com.minglan.util.formatCny
import com.minglan.util.formatTradeDate
import com.minglan.util.nextCalendarDate
import com.minglan.util.roundTo
import com.minglan.util.tradingTimeLabel
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

@Stable
class TradingEngine private constructor(
    initialCapitalValue: Double,
    initialCashCny: Double,
) {
    var initialCapital by mutableDoubleStateOf(initialCapitalValue)
    var cashCny by mutableDoubleStateOf(initialCashCny)
    val positions = mutableStateMapOf<String, Position>()
    val orders = mutableStateListOf<OrderRecord>()
    val trades = mutableStateListOf<TradeRecord>()
    val equityCurve = mutableStateListOf<EquityPoint>()
    val intradayEquity = mutableStateListOf<Double>()

    var prevDayEquity by mutableDoubleStateOf(initialCapitalValue)
    var benchmarkCumPct by mutableDoubleStateOf(0.0)
    var realizedTodayCny by mutableDoubleStateOf(0.0)
    var totalFeesCny by mutableDoubleStateOf(0.0)
    var closedWins by mutableIntStateOf(0)
    var closedTotal by mutableIntStateOf(0)
    var closedProfitSum by mutableDoubleStateOf(0.0)
    var closedLossSum by mutableDoubleStateOf(0.0)

    private var orderSeq = 1L
    private var tradeSeq = 1L
    private var benchmarkDayStartPct = 0.0
    private var lastBenchmarkTick = -1L

    fun marketValueCny(market: MarketEngine): Double = positions.values.sumOf { pos ->
        val s = market.stocks[pos.code]
        if (s != null) s.price * pos.shares * s.fxToCny else 0.0
    }

    fun frozenBuyCny(market: MarketEngine): Double = orders.asSequence()
        .filter { it.status == OrderStatus.PENDING && it.side == OrderSide.BUY }
        .sumOf { o ->
            val s = market.stocks[o.code] ?: return@sumOf 0.0
            val remain = o.quantity - o.filledQty
            o.limitPrice * remain * s.fxToCny + feeBreakdown(s, OrderSide.BUY, o.limitPrice, remain).total
        }

    fun availableCashCny(market: MarketEngine): Double = (cashCny - frozenBuyCny(market)).coerceAtLeast(0.0)

    fun pendingSellShares(code: String): Int = orders.asSequence()
        .filter { it.status == OrderStatus.PENDING && it.side == OrderSide.SELL && it.code == code }
        .sumOf { it.quantity - it.filledQty }

    fun baseSellable(code: String, market: MarketEngine, tPlusOne: Boolean): Int {
        val pos = positions[code] ?: return 0
        val s = market.stocks[code] ?: return 0
        return if (tPlusOne && s.isAshare) (pos.shares - pos.todayBought).coerceAtLeast(0) else pos.shares
    }

    fun sellableShares(code: String, market: MarketEngine, tPlusOne: Boolean): Int =
        (baseSellable(code, market, tPlusOne) - pendingSellShares(code)).coerceAtLeast(0)

    fun totalEquityCny(market: MarketEngine): Double = cashCny + marketValueCny(market)
    fun todayPnlCny(market: MarketEngine): Double = totalEquityCny(market) - prevDayEquity
    fun todayPnlPct(market: MarketEngine): Double = if (prevDayEquity == 0.0) 0.0 else todayPnlCny(market) / prevDayEquity * 100.0
    fun totalPnlCny(market: MarketEngine): Double = totalEquityCny(market) - initialCapital
    fun totalPnlPct(market: MarketEngine): Double = if (initialCapital == 0.0) 0.0 else totalPnlCny(market) / initialCapital * 100.0

    /** 当日市场基准涨跌幅（由日初累计基准与当前累计基准反推），用于分时收益对比。 */
    fun benchmarkTodayPct(): Double {
        val start = 1.0 + benchmarkDayStartPct / 100.0
        if (start <= 0.0001) return 0.0
        return ((1.0 + benchmarkCumPct / 100.0) / start - 1.0) * 100.0
    }

    fun positionPnlCny(pos: Position, stock: Stock): Double = (stock.price * stock.fxToCny - pos.avgCostCny) * pos.shares
    fun positionPnlPct(pos: Position, stock: Stock): Double =
        if (pos.avgCostCny <= 0.0) 0.0 else (stock.price * stock.fxToCny - pos.avgCostCny) / pos.avgCostCny * 100.0

    fun positionDayPnlCny(pos: Position, stock: Stock): Double =
        (stock.price - stock.prevClose) * pos.shares * stock.fxToCny

    fun feeBreakdown(stock: Stock, side: OrderSide, priceLocal: Double, qty: Int): FeeBreakdown {
        if (qty <= 0 || priceLocal <= 0.0) return FeeBreakdown(0.0, 0.0, 0.0)
        val amountCny = priceLocal * qty * stock.fxToCny
        val minComm = if (stock.isAshare) 5.0 else 1.0
        val commission = max(minComm, amountCny * 0.00025).roundTo(2)
        val stamp = when (stock.market) {
            Market.SH, Market.SZ -> if (side == OrderSide.SELL) amountCny * 0.0005 else 0.0
            Market.HK -> amountCny * 0.001
            Market.US -> 0.0
        }.roundTo(2)
        val transfer = if (stock.isAshare) (amountCny * 0.00001).roundTo(2) else 0.0
        return FeeBreakdown(commission, stamp, transfer)
    }

    fun maxBuyQuantity(stock: Stock, priceLocal: Double, market: MarketEngine): Int {
        val lot = stock.lotSize.coerceAtLeast(1)
        val avail = availableCashCny(market)
        if (priceLocal <= 0.0 || avail <= 0.0) return 0
        val approxLots = (avail / (priceLocal * stock.fxToCny * lot)).toInt() + 2
        var low = 0
        var high = max(0, approxLots)
        fun fits(lots: Int): Boolean {
            val q = lots * lot
            val amt = priceLocal * q * stock.fxToCny
            val fee = feeBreakdown(stock, OrderSide.BUY, priceLocal, q).total
            return amt + fee <= avail + 0.01
        }
        if (!fits(1)) return 0
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (fits(mid)) low = mid else high = mid - 1
        }
        return low * lot
    }

    fun placeOrder(
        stock: Stock,
        side: OrderSide,
        type: OrderType,
        limitPriceLocal: Double,
        qty: Int,
        market: MarketEngine,
        tPlusOne: Boolean,
    ): OrderResult {
        trimHistory()
        val timeLabel = tradingTimeLabel(market.simMinute)
        val orderId = "ML${(orderSeq++).toString().padStart(7, '0')}"

        if (qty <= 0) return OrderResult(false, "委托数量必须大于 0")

        if (type == OrderType.LIMIT) {
            if (!limitPriceLocal.isFinite() || limitPriceLocal <= 0.0) {
                return OrderResult(false, "请输入有效的委托价格")
            }
            if (stock.hasPriceLimit &&
                (limitPriceLocal < stock.limitDown - 0.0005 || limitPriceLocal > stock.limitUp + 0.0005)
            ) {
                return OrderResult(
                    false,
                    "委托价超出涨跌停限制：${stock.limitDown.fixed(stock.decimals)} ~ ${stock.limitUp.fixed(stock.decimals)}"
                )
            }
        }

        if (side == OrderSide.BUY) {
            if (qty % stock.lotSize != 0) {
                return OrderResult(false, "买入数量须为 ${stock.lotSize} 股整手的整数倍")
            }
            val checkPrice = when {
                type == OrderType.MARKET -> stock.price * 1.0005
                else -> limitPriceLocal
            }
            val estTotal = checkPrice * qty * stock.fxToCny + feeBreakdown(stock, side, checkPrice, qty).total
            val avail = availableCashCny(market)
            if (estTotal > avail + 0.01) {
                return OrderResult(false, "可用资金不足：委托约需 ${formatCny(estTotal)}（含税费），可用 ${formatCny(avail)}")
            }

            val immediate = type == OrderType.MARKET || limitPriceLocal >= stock.price - 1e-9
            if (immediate) {
                val rawExec = if (type == OrderType.MARKET) stock.price * 1.0004 else min(limitPriceLocal, stock.price)
                val execPrice = (if (stock.hasPriceLimit) rawExec.coerceIn(stock.limitDown, stock.limitUp) else rawExec)
                    .coerceAtLeast(0.01).roundTo(stock.decimals)
                val fee = feeBreakdown(stock, side, execPrice, qty).total
                applyBuyFill(stock, execPrice, qty, fee)
                orders.add(0, OrderRecord(orderId, stock.code, side, type, limitPriceLocal, qty, qty, execPrice, OrderStatus.FILLED, timeLabel, market.dayIndex, fee))
                trades.add(0, TradeRecord("T${(tradeSeq++).toString().padStart(7, '0')}", orderId, stock.code, side, execPrice, qty, execPrice * qty * stock.fxToCny, fee, timeLabel, market.dayIndex))
                refreshIntradayEquity(market)
                return OrderResult(true, "已成交：买入 ${stock.name} ${qty}股 @ ${execPrice.fixed(stock.decimals)}", filled = true, orderId = orderId)
            } else {
                orders.add(0, OrderRecord(orderId, stock.code, side, type, limitPriceLocal, qty, 0, 0.0, OrderStatus.PENDING, timeLabel, market.dayIndex, 0.0, "已冻结资金等待价格触及"))
                refreshIntradayEquity(market)
                return OrderResult(true, "已提交限价买单：${stock.name} @ ${limitPriceLocal.fixed(stock.decimals)}，成交后资金自动划转", filled = false, orderId = orderId)
            }
        } else {
            val sellable = sellableShares(stock.code, market, tPlusOne)
            if (qty > sellable) {
                val pos = positions[stock.code]
                val msg = when {
                    pos == null || pos.shares == 0 -> "当前未持有 ${stock.name}，无法卖出"
                    pendingSellShares(stock.code) > 0 && baseSellable(stock.code, market, tPlusOne) >= qty ->
                        "可卖数量不足（部分股份已被挂单冻结），剩余可卖 $sellable 股"
                    tPlusOne && stock.isAshare && pos.todayBought >= qty ->
                        "受 A股 T+1 规则限制，今日买入股份不可卖出（当前可卖 $sellable 股）"
                    else -> "可卖数量不足：当前最多可卖 $sellable 股"
                }
                return OrderResult(false, msg)
            }
            val immediate = type == OrderType.MARKET || limitPriceLocal <= stock.price + 1e-9
            if (immediate) {
                val rawExec = if (type == OrderType.MARKET) stock.price * 0.9996 else max(limitPriceLocal, stock.price)
                val execPrice = (if (stock.hasPriceLimit) rawExec.coerceIn(stock.limitDown, stock.limitUp) else rawExec)
                    .coerceAtLeast(0.01).roundTo(stock.decimals)
                val fee = feeBreakdown(stock, side, execPrice, qty).total
                applySellFill(stock, execPrice, qty, fee)
                orders.add(0, OrderRecord(orderId, stock.code, side, type, limitPriceLocal, qty, qty, execPrice, OrderStatus.FILLED, timeLabel, market.dayIndex, fee))
                trades.add(0, TradeRecord("T${(tradeSeq++).toString().padStart(7, '0')}", orderId, stock.code, side, execPrice, qty, execPrice * qty * stock.fxToCny, fee, timeLabel, market.dayIndex))
                refreshIntradayEquity(market)
                return OrderResult(true, "已成交：卖出 ${stock.name} ${qty}股 @ ${execPrice.fixed(stock.decimals)}", filled = true, orderId = orderId)
            } else {
                orders.add(0, OrderRecord(orderId, stock.code, side, type, limitPriceLocal, qty, 0, 0.0, OrderStatus.PENDING, timeLabel, market.dayIndex, 0.0, "股份已冻结等待价格触及"))
                refreshIntradayEquity(market)
                return OrderResult(true, "已提交限价卖单：${stock.name} @ ${limitPriceLocal.fixed(stock.decimals)}", filled = false, orderId = orderId)
            }
        }
    }

    private fun applyBuyFill(stock: Stock, execPrice: Double, qty: Int, feeCny: Double) {
        val amountCny = execPrice * qty * stock.fxToCny
        cashCny -= (amountCny + feeCny)
        if (abs(cashCny) < 0.005) cashCny = 0.0
        val old = positions[stock.code] ?: Position(stock.code, 0, 0, 0.0)
        val newShares = old.shares + qty
        val newAvg = (old.avgCostCny * old.shares + amountCny + feeCny) / newShares
        positions[stock.code] = Position(stock.code, newShares, old.todayBought + qty, newAvg)
        totalFeesCny += feeCny
    }

    private fun applySellFill(stock: Stock, execPrice: Double, qty: Int, feeCny: Double) {
        val amountCny = execPrice * qty * stock.fxToCny
        val netProceeds = amountCny - feeCny
        cashCny += netProceeds
        val old = positions[stock.code] ?: return
        val realized = netProceeds - old.avgCostCny * qty
        realizedTodayCny += realized
        closedTotal += 1
        if (realized > 0) {
            closedWins += 1
            closedProfitSum += realized
        } else {
            closedLossSum += -realized
        }
        val newShares = old.shares - qty
        val newTodayBought = min(old.todayBought, newShares)
        if (newShares <= 0) {
            positions.remove(stock.code)
        } else {
            positions[stock.code] = old.copy(shares = newShares, todayBought = newTodayBought)
        }
        totalFeesCny += feeCny
    }

    /** Called after each market tick; returns orders that got filled during this tick. */
    fun matchPendingOrders(market: MarketEngine): List<OrderRecord> {
        val filledNow = mutableListOf<OrderRecord>()
        val pendingSnapshot = orders.filter { it.status == OrderStatus.PENDING }
        for (o in pendingSnapshot) {
            val s = market.stocks[o.code] ?: continue
            val remain = o.quantity - o.filledQty
            if (remain <= 0) continue
            val shouldFill = when (o.side) {
                OrderSide.BUY -> s.price <= o.limitPrice + 1e-9
                OrderSide.SELL -> s.price >= o.limitPrice - 1e-9
            }
            if (!shouldFill) continue

            val execPrice = when (o.side) {
                OrderSide.BUY -> min(o.limitPrice, s.price).roundTo(s.decimals)
                OrderSide.SELL -> max(o.limitPrice, s.price).roundTo(s.decimals)
            }.coerceAtLeast(0.01)

            if (o.side == OrderSide.BUY) {
                val fee = feeBreakdown(s, OrderSide.BUY, execPrice, remain).total
                val cost = execPrice * remain * s.fxToCny + fee
                if (cashCny + 0.02 < cost) continue
                applyBuyFill(s, execPrice, remain, fee)
                val updated = o.copy(
                    filledQty = o.quantity,
                    avgFillPrice = execPrice,
                    status = OrderStatus.FILLED,
                    feeCny = fee,
                    note = "价格触及限价成交",
                )
                val idx = orders.indexOfFirst { it.id == o.id }
                if (idx >= 0) orders[idx] = updated
                trades.add(0, TradeRecord("T${(tradeSeq++).toString().padStart(7, '0')}", o.id, s.code, o.side, execPrice, remain, execPrice * remain * s.fxToCny, fee, tradingTimeLabel(market.simMinute), market.dayIndex))
                filledNow.add(updated)
            } else {
                val pos = positions[o.code] ?: continue
                if (pos.shares < remain) continue
                val fee = feeBreakdown(s, OrderSide.SELL, execPrice, remain).total
                applySellFill(s, execPrice, remain, fee)
                val updated = o.copy(
                    filledQty = o.quantity,
                    avgFillPrice = execPrice,
                    status = OrderStatus.FILLED,
                    feeCny = fee,
                    note = "价格触及限价成交",
                )
                val idx = orders.indexOfFirst { it.id == o.id }
                if (idx >= 0) orders[idx] = updated
                val realized = (execPrice * remain * s.fxToCny - fee) - pos.avgCostCny * remain
                trades.add(0, TradeRecord("T${(tradeSeq++).toString().padStart(7, '0')}", o.id, s.code, o.side, execPrice, remain, execPrice * remain * s.fxToCny, fee, tradingTimeLabel(market.simMinute), market.dayIndex, realized))
                filledNow.add(updated)
            }
        }
        trimHistory()
        if (filledNow.isNotEmpty()) refreshIntradayEquity(market)
        return filledNow
    }

    /** 仅保留最近 500 条委托与成交记录，防止长时间运行后内存与本地存档无限膨胀。 */
    private fun trimHistory() {
        while (orders.size > 500) orders.removeAt(orders.lastIndex)
        while (trades.size > 500) trades.removeAt(trades.lastIndex)
    }

    fun cancelOrder(orderId: String): OrderResult {
        val idx = orders.indexOfFirst { it.id == orderId }
        if (idx < 0) return OrderResult(false, "未找到该笔委托")
        val o = orders[idx]
        if (o.status != OrderStatus.PENDING) return OrderResult(false, "该委托已非挂单状态，无法撤销")
        orders[idx] = o.copy(status = OrderStatus.CANCELLED, note = "手动撤单成功")
        return OrderResult(true, "已撤销委托 ${o.id.takeLast(5)}，冻结资金/股份已释放")
    }

    fun onMarketTick(market: MarketEngine, tPlusOne: Boolean): List<OrderRecord> {
        val matched = matchPendingOrders(market)
        // 基准收益按“日初累计 × (1 + 当日 A 股等权涨幅)”计算，避免随行情轮询频率漂移
        if (market.tickCounter != lastBenchmarkTick) {
            lastBenchmarkTick = market.tickCounter
            var sumPct = 0.0
            var count = 0
            for (s in market.stocks.values) {
                if (s.isAshare && s.prevClose > 0.0) {
                    sumPct += (s.price - s.prevClose) / s.prevClose * 100.0
                    count++
                }
            }
            if (count > 0) {
                val avgMovePct = sumPct / count
                benchmarkCumPct = ((1.0 + benchmarkDayStartPct / 100.0) * (1.0 + avgMovePct / 100.0) - 1.0) * 100.0
            }
        }
        refreshIntradayEquity(market)
        return matched
    }

    private fun refreshIntradayEquity(market: MarketEngine) {
        val eq = totalEquityCny(market)
        val targetSize = market.simMinute + 1
        if (intradayEquity.isEmpty()) {
            intradayEquity.add(prevDayEquity)
            intradayEquity.add(eq)
            return
        }
        while (intradayEquity.size < targetSize) {
            intradayEquity.add(intradayEquity.last())
        }
        if (intradayEquity.last() != eq) intradayEquity[intradayEquity.lastIndex] = eq
        if (intradayEquity.size > 242) {
            while (intradayEquity.size > 242) intradayEquity.removeAt(0)
        }
    }

    fun settleNextDay(market: MarketEngine): OrderResult {
        val eqNow = totalEquityCny(market)
        val dateLabel = formatTradeDate(market.calendarM, market.calendarD)
        equityCurve.add(EquityPoint(dateLabel, eqNow, initialCapital * (1.0 + benchmarkCumPct / 100.0)))
        while (equityCurve.size > 180) equityCurve.removeAt(0)
        prevDayEquity = eqNow
        realizedTodayCny = 0.0
        benchmarkDayStartPct = benchmarkCumPct
        lastBenchmarkTick = -1L

        for (i in 0 until orders.size) {
            val o = orders[i]
            if (o.status == OrderStatus.PENDING) {
                orders[i] = o.copy(status = OrderStatus.CANCELLED, note = "收盘未成交自动撤单")
            }
        }
        positions.keys.toList().forEach { code ->
            positions[code]?.let { p -> positions[code] = p.copy(todayBought = 0) }
        }

        // 推进到下一个工作日（周一至周五）
        var date = Triple(market.calendarY, market.calendarM, market.calendarD)
        repeat(4) {
            date = nextCalendarDate(date.first, date.second, date.third)
            if (weekdayOf(date.first, date.second, date.third) < 5) {
                market.rolloverIntradayToNextDay(date)
                intradayEquity.clear()
                intradayEquity.add(prevDayEquity)
                return OrderResult(true, "已完成日结进入下一交易日（${formatTradeDate(date.second, date.third)}）：T+1 股份已解冻，未成交委托已自动撤单")
            }
        }
        return OrderResult(false, "结算失败")
    }

    private fun weekdayOf(y: Int, m: Int, d: Int): Int {
        // Sakamoto's algorithm, Mon = 0 .. Sun = 6
        val t = intArrayOf(0, 3, 2, 5, 0, 3, 5, 1, 4, 6, 2, 4)
        var year = y
        if (m < 3) year -= 1
        val sunZero = (year + year / 4 - year / 100 + year / 400 + t[m - 1] + d) % 7 // 0=Sunday
        return (sunZero + 6) % 7
    }

    fun maxDrawdownPct(currentEquity: Double): Double {
        val series = equityCurve.map { it.equity } + currentEquity
        if (series.size < 2) return 0.0
        var peak = series.first()
        var maxDd = 0.0
        for (v in series) {
            if (v > peak) peak = v
            if (peak > 0) {
                val dd = (peak - v) / peak * 100.0
                if (dd > maxDd) maxDd = dd
            }
        }
        return maxDd
    }

    fun winRatePct(): Double? = if (closedTotal == 0) null else closedWins * 100.0 / closedTotal

    fun profitLossRatio(): Double? {
        if (closedWins == 0 || closedTotal - closedWins == 0) return null
        val avgWin = closedProfitSum / closedWins
        val avgLoss = closedLossSum / (closedTotal - closedWins)
        return if (avgLoss <= 0.0001) null else avgWin / avgLoss
    }

    fun sharpeRatio(currentEquity: Double): Double {
        val series = equityCurve.map { it.equity } + currentEquity
        if (series.size < 3) return 0.0
        val rets = ArrayList<Double>()
        for (i in 1 until series.size) {
            if (series[i - 1] > 0) rets.add((series[i] - series[i - 1]) / series[i - 1])
        }
        if (rets.size < 2) return 0.0
        val mean = rets.average()
        val variance = rets.sumOf { (it - mean) * (it - mean) } / (rets.size - 1)
        val sd = sqrt(variance)
        if (sd <= 1e-8) return 0.0
        return (mean / sd) * sqrt(252.0)
    }

    fun exportCsv(market: MarketEngine): String {
        val sb = StringBuilder()
        sb.appendLine("明澜智投 Pro 模拟交易交割单,导出日期,${formatTradeDate(market.calendarM, market.calendarD)},交易日,${market.dayIndex}")
        sb.appendLine("初始资金(元),${initialCapital.fixed(2)},总资产(元),${totalEquityCny(market).fixed(2)},可用资金(元),${availableCashCny(market).fixed(2)}")
        sb.appendLine()
        sb.appendLine("成交编号,委托编号,证券代码,证券名称,方向,成交价格(原币),成交数量,成交金额(人民币),税费(人民币),平仓盈亏(人民币),时间,交易日")
        for (t in trades) {
            val s = market.stocks[t.code]
            val name = s?.name ?: t.code
            sb.appendLine("${t.id},${t.orderId},${t.code},$name,${t.side.label},${t.price.fixed(s?.decimals ?: 2)},${t.quantity},${t.amountCny.fixed(2)},${t.feeCny.fixed(2)},${t.realizedPnlCny.fixed(2)},${t.timeLabel},D${t.dayIndex}")
        }
        sb.appendLine()
        sb.appendLine("委托编号,证券代码,方向,委托类型,委托价格,委托数量,已成交数量,委托状态,备注")
        for (o in orders) {
            sb.appendLine("${o.id},${o.code},${o.side.label},${o.type.label},${o.limitPrice.fixed(2)},${o.quantity},${o.filledQty},${o.status.label},${o.note}")
        }
        return sb.toString()
    }

    fun toSnapshot(market: MarketEngine): AccountSnapshot {
        val prices = market.stocks.mapValues { it.value.price }
        return AccountSnapshot(
            initialCapital = initialCapital,
            cashCny = cashCny,
            positions = positions.values.toList(),
            orders = orders.toList(),
            trades = trades.toList(),
            equityCurve = equityCurve.toList(),
            intradayEquity = intradayEquity.toList(),
            prevDayEquity = prevDayEquity,
            benchmarkAnchor = benchmarkCumPct,
            dayIndex = market.dayIndex,
            calendarY = market.calendarY,
            calendarM = market.calendarM,
            calendarD = market.calendarD,
            simMinute = market.simMinute,
            realizedTodayCny = realizedTodayCny,
            totalFeesCny = totalFeesCny,
            closedWins = closedWins,
            closedTotal = closedTotal,
            closedProfitSum = closedProfitSum,
            closedLossSum = closedLossSum,
            lastTickTimestamp = tradingTimeLabel(market.simMinute),
            benchmarkDayStartPct = benchmarkDayStartPct,
        )
    }

    fun resetToDemo(market: MarketEngine, capital: Double, seedPositions: Boolean) {
        cashCny = capital
        initialCapital = capital
        positions.clear()
        orders.clear()
        trades.clear()
        equityCurve.clear()
        intradayEquity.clear()
        prevDayEquity = capital
        benchmarkCumPct = 0.0
        benchmarkDayStartPct = 0.0
        lastBenchmarkTick = -1L
        realizedTodayCny = 0.0
        totalFeesCny = 0.0
        closedWins = 0
        closedTotal = 0
        closedProfitSum = 0.0
        closedLossSum = 0.0
        if (seedPositions) {
            seedPortfolioData(market, capital)
        } else {
            prevDayEquity = capital
            for (m in 0..market.simMinute) intradayEquity.add(capital)
            equityCurve.add(EquityPoint("初始", capital, capital))
        }
    }

    private fun seedPortfolioData(market: MarketEngine, capital: Double) {
        data class SeedPos(val code: String, val shares: Int, val costFactor: Double)
        val list = listOf(
            SeedPos("600519.SH", 100, 0.982),
            SeedPos("300750.SZ", 500, 0.965),
            SeedPos("688981.SH", 1000, 1.032),
            SeedPos("00700.HK", 200, 0.988),
        )
        var costSum = 0.0
        val scale = capital / 1_000_000.0
        var remainingBudget = capital
        for (sp in list) {
            val s = market.stocks[sp.code] ?: continue
            var shares = if (scale < 1.0) max(s.lotSize, ((sp.shares * scale) / s.lotSize).toInt() * s.lotSize) else sp.shares
            val avgCostCny = s.price * s.fxToCny * sp.costFactor
            // 小本金（如 10 万）下若整手成本超出剩余本金则逐手缩减/跳过，避免注入后现金为负
            while (shares > 0 && avgCostCny * shares > remainingBudget + 0.01) {
                shares -= s.lotSize
            }
            if (shares <= 0) continue
            positions[sp.code] = Position(sp.code, shares, 0, avgCostCny)
            costSum += avgCostCny * shares
            remainingBudget -= avgCostCny * shares
        }

        // 3 closed round-trip trades for realistic closed-trade statistics
        val closed = listOf(
            Triple("002594.SZ", 200, 4100.0),
            Triple("600036.SH", 1000, -1820.0),
            Triple("01810.HK", 500, 6930.0),
        )
        var netRealized = 0.0
        val histDates = listOf("12-18", "12-19", "12-23", "12-24", "12-26")
        for ((idx, item) in closed.withIndex()) {
            val (code, qty, pnl) = item
            val s = market.stocks[code] ?: continue
            val sellP = s.price * 0.99
            val buyP = (sellP * qty * s.fxToCny - pnl) / (qty * s.fxToCny)
            val bOrder = "ML${(orderSeq++).toString().padStart(7, '0')}"
            val sOrder = "ML${(orderSeq++).toString().padStart(7, '0')}"
            // 示例历史成交全部落在当前交易日（第 21 日）之前，避免未来日期记录污染“当日委托”
            val histDay = 14 + idx * 2
            orders.add(OrderRecord(sOrder, code, OrderSide.SELL, OrderType.LIMIT, sellP.roundTo(2), qty, qty, sellP.roundTo(2), OrderStatus.FILLED, "14:26", histDay, pnl * 0.02))
            orders.add(OrderRecord(bOrder, code, OrderSide.BUY, OrderType.LIMIT, buyP.roundTo(2), qty, qty, buyP.roundTo(2), OrderStatus.FILLED, "10:12", histDay, pnl * 0.01))
            val fee = (qty * sellP * s.fxToCny * 0.0008)
            trades.add(0, TradeRecord("T${(tradeSeq++).toString().padStart(7, '0')}", sOrder, code, OrderSide.SELL, sellP.roundTo(2), qty, sellP * qty * s.fxToCny, fee, "14:26", histDay, pnl))
            trades.add(0, TradeRecord("T${(tradeSeq++).toString().padStart(7, '0')}", bOrder, code, OrderSide.BUY, buyP.roundTo(2), qty, buyP * qty * s.fxToCny, fee * 0.4, "10:12", histDay, 0.0))
            closedTotal += 1
            if (pnl > 0) { closedWins += 1; closedProfitSum += pnl } else closedLossSum += -pnl
            netRealized += pnl
            totalFeesCny += fee * 1.4
        }
        trades.sortByDescending { it.dayIndex }
        orders.sortByDescending { it.dayIndex }
        cashCny = capital - costSum + netRealized
        totalFeesCny += costSum * 0.0003

        // Historical equity curve (18 trading days ending yesterday's close)
        val eqNow = totalEquityCny(market)
        val startEq = capital * 0.974
        val prevDay = eqNow / 1.0068
        prevDayEquity = prevDay
        val rnd = Random(202612)
        val dates = listOf("11-26", "11-27", "11-28", "12-01", "12-02", "12-03", "12-04", "12-05", "12-08", "12-09", "12-10", "12-11", "12-12", "12-15", "12-16", "12-17", "12-18", "12-19", "12-22", "12-23", "12-24", "12-26")
        val n = dates.size
        for (i in 0 until n) {
            val t = i.toDouble() / (n - 1)
            val linear = startEq + (prevDay - startEq) * t
            val wave = sinWave(i * 0.62) * capital * 0.008 * (1.0 - t * 0.6) + (rnd.nextDouble() - 0.5) * capital * 0.004
            val eq = if (i == n - 1) prevDay else linear + wave
            val bench = capital * (0.992 + 0.011 * t + sinWave(i * 0.5) * 0.004)
            equityCurve.add(EquityPoint(dates[i], eq, bench))
            if (i == n - 1) benchmarkCumPct = (bench / capital - 1.0) * 100.0
        }
        benchmarkDayStartPct = benchmarkCumPct
        lastBenchmarkTick = -1L

        // Intraday equity up to current minute, matching live equity
        for (m in 0..market.simMinute) {
            val f = m.toDouble() / market.simMinute.coerceAtLeast(1)
            val valM = prevDayEquity + (eqNow - prevDayEquity) * f + sinWave(m * 0.16) * capital * 0.0009
            intradayEquity.add(if (m == market.simMinute) eqNow else valM)
        }
    }

    private fun sinWave(x: Double): Double = kotlin.math.sin(x)

    fun restoreFrom(snap: AccountSnapshot) {
        initialCapital = snap.initialCapital
        cashCny = snap.cashCny
        positions.clear()
        snap.positions.forEach { positions[it.code] = it }
        orders.clear(); orders.addAll(snap.orders.take(500))
        trades.clear(); trades.addAll(snap.trades.take(500))
        equityCurve.clear(); equityCurve.addAll(snap.equityCurve)
        intradayEquity.clear(); intradayEquity.addAll(snap.intradayEquity)
        prevDayEquity = snap.prevDayEquity
        benchmarkCumPct = snap.benchmarkAnchor
        benchmarkDayStartPct = if (snap.benchmarkDayStartPct != 0.0 || snap.benchmarkAnchor == 0.0) {
            snap.benchmarkDayStartPct
        } else {
            snap.benchmarkAnchor
        }
        lastBenchmarkTick = -1L
        realizedTodayCny = snap.realizedTodayCny
        totalFeesCny = snap.totalFeesCny
        closedWins = snap.closedWins
        closedTotal = snap.closedTotal
        closedProfitSum = snap.closedProfitSum
        closedLossSum = snap.closedLossSum
        var maxOrder = orderSeq
        for (o in snap.orders) {
            val digits = o.id.filter { it.isDigit() }.toLongOrNull() ?: 0L
            if (digits >= maxOrder) maxOrder = digits + 1
        }
        orderSeq = maxOrder
        var maxTrade = tradeSeq
        for (t in snap.trades) {
            val digits = t.id.filter { it.isDigit() }.toLongOrNull() ?: 0L
            if (digits >= maxTrade) maxTrade = digits + 1
        }
        tradeSeq = max(maxOrder + 100, maxTrade)
    }

    companion object {
        fun createDemo(market: MarketEngine, capital: Double = 1_000_000.0, seedPositions: Boolean = true): TradingEngine {
            val engine = TradingEngine(capital, capital)
            if (seedPositions) {
                engine.seedPortfolioData(market, capital)
            } else {
                engine.equityCurve.add(EquityPoint("初始", capital, capital))
                for (m in 0..market.simMinute) engine.intradayEquity.add(capital)
            }
            return engine
        }

        fun fromSnapshot(
            snap: AccountSnapshot,
            market: MarketEngine,
            prices: Map<String, Double> = emptyMap(),
        ): TradingEngine {
            // 过滤已下架的持仓标的，避免旧存档产生无法估值/无法交易的幽灵持仓
            val validSnap = snap.copy(positions = snap.positions.filter { market.stocks.containsKey(it.code) })
            market.restorePricesAndClock(validSnap.simMinute, validSnap.dayIndex, prices)
            market.calendarY = validSnap.calendarY
            market.calendarM = validSnap.calendarM
            market.calendarD = validSnap.calendarD
            val engine = TradingEngine(validSnap.initialCapital, validSnap.cashCny)
            engine.restoreFrom(validSnap)
            return engine
        }
    }
}

package com.minglan.data

import com.minglan.engine.MarketEngine
import com.minglan.model.Candle
import com.minglan.model.Market
import com.minglan.model.OrderBookLevel
import com.minglan.model.PricePoint
import com.minglan.model.Stock
import com.minglan.platform.PlatformBridge
import com.minglan.util.roundTo
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.math.max
import kotlin.math.min

/**
 * 腾讯财经公开行情接口数据源：
 * - 批量实时报价（GBK 编码文本，支持 A股 / 港股 / 美股 / 指数，含五档盘口）
 * - 分时（A股/港股 minute/query，美股 usMinute/query）
 * - 五日分时（day/query，美股免费接口不提供五日分钟序列）
 * - 日K（kline/kline，美股代码需附加 .OQ）
 */
object TencentDataSource {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    // 主域名使用腾讯金融行情网关（CORS 稳定且不触发 web.ifzq WAF 限流），失败时回退 web.ifzq.gtimg.cn
    private val chartHosts = listOf(
        "https://proxy.finance.qq.com/ifzqgtimg",
        "https://web.ifzq.gtimg.cn",
    )
    private var reqSeq = 0L

    private suspend fun fetchChartJson(pathAndQuery: String): String? {
        val bust = "${if (pathAndQuery.contains('?')) '&' else '?'}_r=${++reqSeq}"
        for (host in chartHosts) {
            val raw = runCatching {
                PlatformBridge.httpGetString("$host$pathAndQuery$bust", gbk = false, timeoutMs = 9000)
            }.getOrNull()
            if (!raw.isNullOrBlank() && raw.trimStart().startsWith("{")) {
                val ok = runCatching { (json.parseToJsonElement(raw) as? JsonObject)?.get("code")?.toString() == "0" }.getOrDefault(false)
                if (ok) return raw
            }
        }
        return null
    }

    val indexTcodes: Map<String, String> = mapOf(
        "IDX_SH" to "sh000001",
        "IDX_SZ" to "sz399001",
        "IDX_CYB" to "sz399006",
        "IDX_KC" to "sh000688",
        "IDX_HSI" to "hkHSI",
        "IDX_HST" to "hkHSTECH",
        "IDX_NDX" to "usIXIC",
        "IDX_SPX" to "usINX",
    )

    data class QuoteSnap(
        val internalId: String,
        val price: Double,
        val prevClose: Double,
        val open: Double,
        val high: Double,
        val low: Double,
        val volumeShares: Double,
        val amountLocal: Double,
        val turnoverRate: Double?,
        val bids: List<OrderBookLevel>,
        val asks: List<OrderBookLevel>,
    )

    fun quoteCodeOf(stock: Stock): String = when (stock.market) {
        Market.SH -> "sh${stock.symbol.substringBefore('.')}"
        Market.SZ -> "sz${stock.symbol.substringBefore('.')}"
        Market.HK -> "hk${stock.symbol.padStart(5, '0')}"
        Market.US -> "us${stock.symbol.substringBefore('.').removeSuffix(".OQ")}"
    }

    fun indexMarket(id: String): Market = when (id) {
        "IDX_HSI", "IDX_HST" -> Market.HK
        "IDX_NDX", "IDX_SPX" -> Market.US
        else -> Market.SH
    }

    private fun String?.toD(): Double = this?.trim()?.toDoubleOrNull() ?: 0.0

    suspend fun fetchQuotes(mapping: Map<String, String>): Map<String, QuoteSnap> {
        if (mapping.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, QuoteSnap>()
        for (chunk in mapping.entries.chunked(50)) {
            val q = chunk.joinToString(",") { it.key }
            val raw = runCatching {
                PlatformBridge.httpGetString("https://qt.gtimg.cn/q=$q", gbk = true, timeoutMs = 8000)
            }.getOrNull() ?: continue
            for (seg in raw.split(';')) {
                val eq = seg.indexOf('=')
                val q1 = seg.indexOf('"')
                val q2 = seg.lastIndexOf('"')
                if (eq < 0 || q1 <= 0 || q2 <= q1) continue
                val tcode = seg.substring(0, eq).trim().removePrefix("v_")
                val internalId = mapping[tcode] ?: continue
                val vals = seg.substring(q1 + 1, q2).split('~')
                if (vals.size < 45) continue
                val price = vals.getOrNull(3).toD()
                if (price <= 0.0) continue
                val isA = tcode.startsWith("sh") || tcode.startsWith("sz")
                val prev = vals.getOrNull(4).toD().let { if (it > 0) it else price }
                val open = vals.getOrNull(5).toD().let { if (it > 0) it else price }
                val high = vals.getOrNull(33).toD().let { if (it > 0) maxOf(it, price) else maxOf(open, price) }
                val low = vals.getOrNull(34).toD().let { if (it > 0) minOf(it, price) else minOf(open, price) }
                val volRaw = vals.getOrNull(36).toD()
                val amountRaw = vals.getOrNull(37).toD()
                // 腾讯成交量单位存在板块差异：沪深主板/创业板按手，科创板(sh688)按股；用成交额/(量*价)自动识别
                val lotFactor = when {
                    !isA -> 1.0
                    volRaw > 0.0 && amountRaw > 0.0 && price > 0.0 -> {
                        val impliedLot = (amountRaw * 10000.0) / (volRaw * price)
                        if (impliedLot < 10.0) 1.0 else 100.0
                    }
                    tcode.startsWith("sh688") -> 1.0
                    else -> 100.0
                }
                val volShares = volRaw * lotFactor
                val amountLocal = if (isA) amountRaw * 10000.0 else amountRaw
                val rawTurn = vals.getOrNull(38).toD()

                val bids = ArrayList<OrderBookLevel>(5)
                val asks = ArrayList<OrderBookLevel>(5)
                for (i in 0 until 5) {
                    val bp = vals.getOrNull(9 + i * 2).toD()
                    val bv = vals.getOrNull(10 + i * 2).toD()
                    val bookLot = if (isA) 100.0 else 1.0
                    if (bp > 0.0 && bv > 0.0) bids.add(OrderBookLevel(bp.roundTo(3), (bv * bookLot).toInt()))
                    val ap = vals.getOrNull(19 + i * 2).toD()
                    val av = vals.getOrNull(20 + i * 2).toD()
                    if (ap > 0.0 && av > 0.0) asks.add(OrderBookLevel(ap.roundTo(3), (av * bookLot).toInt()))
                }
                out[internalId] = QuoteSnap(
                    internalId = internalId,
                    price = price,
                    prevClose = prev,
                    open = open,
                    high = high,
                    low = low,
                    volumeShares = volShares,
                    amountLocal = amountLocal,
                    turnoverRate = if (rawTurn > 0.0) rawTurn else null,
                    bids = bids,
                    asks = asks,
                )
            }
        }
        return out
    }

    fun applyQuotes(market: MarketEngine, quotes: Map<String, QuoteSnap>) {
        for ((internalId, q) in quotes) {
            val s = market.stocks[internalId]
            if (s != null) {
                val old = s.price
                s.prevClose = q.prevClose
                s.open = q.open
                s.price = q.price
                s.high = max(q.high, max(q.open, q.price))
                s.low = min(q.low, min(q.open, q.price)).let { if (it > 0) it else q.price }
                s.volume = q.volumeShares
                s.amount = q.amountLocal
                s.lastTickDir = when {
                    q.price > old + 1e-9 -> 1
                    q.price < old - 1e-9 -> -1
                    else -> s.lastTickDir
                }
                if (q.turnoverRate != null) {
                    s.turnoverRate = q.turnoverRate
                } else if (s.floatCapYi > 0 && q.volumeShares > 0) {
                    s.turnoverRate = (q.volumeShares / (s.floatCapYi * 1e8) * 100.0).roundTo(2)
                }
                market.realOrderBook[s.code] = Pair(q.bids, q.asks)

                if (market.realIntradayLoaded.contains(s.code) && s.points.isNotEmpty()) {
                    s.points = s.points.dropLast(1) + s.points.last().copy(price = q.price)
                }
                if (market.realKlineLoaded.contains(s.code) && s.daily.isNotEmpty()) {
                    val last = s.daily.last()
                    s.daily = s.daily.dropLast(1) + last.copy(
                        close = q.price,
                        high = maxOf(last.high, q.price),
                        low = if (last.low > 0) minOf(last.low, q.price) else q.price,
                    )
                }
                continue
            }
            val iq = market.indices.firstOrNull { it.id == internalId }
            if (iq != null) {
                iq.prevClose = q.prevClose
                iq.price = q.price
                if (iq.points.isNotEmpty()) {
                    iq.points = iq.points.dropLast(1) + iq.points.last().copy(price = q.price)
                }
            }
        }
        market.tickCounter++
        market.lastRealSyncLabel = PlatformBridge.currentTimeLabel()
    }

    private fun sessionMinuteIndex(hhmm: String, market: Market): Pair<Int, String>? {
        if (hhmm.length < 4 || !hhmm.take(4).all { it.isDigit() }) return null
        val h = hhmm.substring(0, 2).toIntOrNull() ?: return null
        val m = hhmm.substring(2, 4).toIntOrNull() ?: return null
        if (m >= 60) return null
        val t = h * 60 + m
        val label = "${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}"
        return when (market) {
            Market.SH, Market.SZ -> when {
                t in 570..690 -> Pair(t - 570, label)
                t in 780..900 -> Pair(121 + (t - 780), label)
                else -> null
            }
            Market.HK -> {
                val tm = when {
                    t in 570..720 -> t - 570
                    t in 780..960 -> 150 + (t - 780)
                    else -> return null
                }
                Pair((tm * 241.0 / 330.0).toInt().coerceIn(0, 241), label)
            }
            Market.US -> {
                if (t !in 570..960) return null
                Pair(((t - 570) * 241.0 / 390.0).toInt().coerceIn(0, 241), label)
            }
        }
    }

    private fun parseDayRows(arr: JsonArray, market: Market, decimals: Int, isStarMarket: Boolean = false): List<PricePoint> {
        val isA = market == Market.SH || market == Market.SZ
        val map = LinkedHashMap<Int, PricePoint>()
        var prevCumShares = 0.0
        var runPV = 0.0
        var runV = 0.0
        for (el in arr) {
            val str = (el as? JsonPrimitive)?.contentOrNull ?: continue
            val parts = str.trim().split(Regex("\\s+"))
            if (parts.size < 2) continue
            val p = parts[1].toDoubleOrNull() ?: continue
            if (p <= 0.0) continue
            val mapped = sessionMinuteIndex(parts[0], market) ?: continue
            val cumVolRaw = parts.getOrNull(2)?.toDoubleOrNull() ?: 0.0
            val cumAmt = parts.getOrNull(3)?.toDoubleOrNull()
            val lotFactor = when {
                !isA -> 1.0
                cumVolRaw > 0.0 && cumAmt != null && cumAmt > 0.0 -> {
                    if (cumAmt / (cumVolRaw * p) < 10.0) 1.0 else 100.0
                }
                isStarMarket -> 1.0
                else -> 100.0
            }
            val cumShares = cumVolRaw * lotFactor
            val barV = (cumShares - prevCumShares).coerceAtLeast(0.0)
            prevCumShares = max(prevCumShares, cumShares)
            runV += barV
            runPV += barV * p
            val rp = p.roundTo(decimals)
            val avg = when {
                cumAmt != null && cumAmt > 0.0 && cumShares > 0.0 -> (cumAmt / cumShares).roundTo(decimals)
                runV > 0.0 -> (runPV / runV).roundTo(decimals)
                else -> rp
            }
            map[mapped.first] = PricePoint(mapped.first, mapped.second, rp, avg, barV)
        }
        return map.values.toList()
    }

    suspend fun fetchIntraday(tcode: String, market: Market, decimals: Int, isStarMarket: Boolean = tcode.startsWith("sh688")): List<PricePoint>? {
        val base = if (market == Market.US) "usMinute/query" else "minute/query"
        val raw = fetchChartJson("/appstock/app/$base?code=$tcode") ?: return null
        return runCatching {
            val root = json.parseToJsonElement(raw) as? JsonObject ?: return null
            val dataObj = root["data"] as? JsonObject ?: return null
            val arr = dataObj.values.firstNotNullOfOrNull { v ->
                val n = v as? JsonObject ?: return@firstNotNullOfOrNull null
                (n["data"] as? JsonObject)?.get("data") as? JsonArray
            } ?: return null
            parseDayRows(arr, market, decimals, isStarMarket).takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    suspend fun fetchFiveDay(tcode: String, market: Market, decimals: Int, isStarMarket: Boolean = tcode.startsWith("sh688")): List<PricePoint>? {
        if (market == Market.US) return null
        val raw = fetchChartJson("/appstock/app/day/query?code=$tcode") ?: return null
        return runCatching {
            val root = json.parseToJsonElement(raw) as? JsonObject ?: return null
            val dataObj = root["data"] as? JsonObject ?: return null
            val daysArr = dataObj.values.firstNotNullOfOrNull { v ->
                val n = v as? JsonObject ?: return@firstNotNullOfOrNull null
                n["data"] as? JsonArray
            } ?: return null
            val dayObjs = daysArr.mapNotNull { it as? JsonObject }.sortedBy { it["date"]?.toString()?.trim('"') ?: "" }
            if (dayObjs.isEmpty()) return null
            val priorDays = (if (dayObjs.size >= 5) dayObjs.dropLast(1) else dayObjs).takeLast(4)
            val out = ArrayList<PricePoint>(priorDays.size * 240)
            priorDays.forEachIndexed { slot, obj ->
                val arr = obj["data"] as? JsonArray ?: return@forEachIndexed
                val pts = parseDayRows(arr, market, decimals, isStarMarket)
                out.addAll(pts.map { it.copy(minuteIndex = slot * 241 + it.minuteIndex) })
            }
            out.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    suspend fun fetchDailyKline(tcode: String, market: Market): List<Candle>? {
        val pcode = if (market == Market.US) "$tcode.OQ" else tcode
        val raw = fetchChartJson("/appstock/app/kline/kline?param=$pcode,day,,,120") ?: return null
        return runCatching {
            val root = json.parseToJsonElement(raw) as? JsonObject ?: return null
            val dataObj = root["data"] as? JsonObject ?: return null
            val node = (dataObj[pcode] as? JsonObject) ?: dataObj.values.filterIsInstance<JsonObject>().firstOrNull() ?: return null
            val arr = (node["day"] as? JsonArray) ?: (node["qfqday"] as? JsonArray) ?: return null
            val out = ArrayList<Candle>(arr.size)
            for (el in arr) {
                val row = el as? JsonArray ?: continue
                if (row.size < 6) continue
                val dateStr = (row[0] as? JsonPrimitive)?.contentOrNull ?: continue
                val o = (row[1] as? JsonPrimitive)?.contentOrNull.toD()
                val c = (row[2] as? JsonPrimitive)?.contentOrNull.toD()
                val h = (row[3] as? JsonPrimitive)?.contentOrNull.toD()
                val l = (row[4] as? JsonPrimitive)?.contentOrNull.toD()
                val v = (row[5] as? JsonPrimitive)?.contentOrNull.toD()
                if (o <= 0.0 || c <= 0.0 || h <= 0.0 || l <= 0.0) continue
                out.add(
                    Candle(
                        label = if (dateStr.length >= 10) dateStr.substring(5, 10) else dateStr,
                        open = o,
                        high = h,
                        low = l,
                        close = c,
                        volume = v,
                    )
                )
            }
            out.takeLast(120).takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    suspend fun syncStockCharts(market: MarketEngine, code: String) = coroutineScope {
        val s = market.stocks[code] ?: return@coroutineScope
        val tc = quoteCodeOf(s)
        val minuteDef = async { fetchIntraday(tc, s.market, s.decimals) }
        val klineDef = async { fetchDailyKline(tc, s.market) }
        val fiveDef = if (s.market != Market.US) async { fetchFiveDay(tc, s.market, s.decimals) } else null

        val m = minuteDef.await()
        if (!m.isNullOrEmpty() && market.realConnected) {
            s.points = m
            market.realIntradayLoaded.add(code)
            if (s.isAshare) market.simMinute = m.last().minuteIndex.coerceIn(0, 241)
        }
        val k = klineDef.await()
        if (!k.isNullOrEmpty() && market.realConnected) {
            s.daily = k
            market.realKlineLoaded.add(code)
        }
        val f = fiveDef?.await()
        if (!f.isNullOrEmpty() && market.realConnected) {
            s.fiveDay = f
            market.realFiveDayLoaded.add(code)
        }
    }

    suspend fun warmUpUniverse(market: MarketEngine, preferredFirstCode: String?) = coroutineScope {
        // 1. 指数分时（4 并发小批量，已加载的指数跳过，便于暂停后断点续传）
        val idxEntries = market.indices.mapNotNull { iq ->
            if (market.realIntradayLoaded.contains(iq.id)) return@mapNotNull null
            val tc = indexTcodes[iq.id] ?: return@mapNotNull null
            Triple(iq.id, tc, iq.market)
        }
        for (batch in idxEntries.chunked(4)) {
            val results = batch.map { (id, tc, mkt) -> async { Triple(id, mkt, fetchIntraday(tc, mkt, 2)) } }.awaitAll()
            if (!market.realConnected) return@coroutineScope
            for ((id, _, pts) in results) {
                if (!pts.isNullOrEmpty()) {
                    market.indices.firstOrNull { it.id == id }?.let { iq ->
                        iq.points = pts
                        market.realIntradayLoaded.add(id)
                    }
                }
            }
        }

        // 2. 个股分时（5 并发，优先当前详情与自选股），立即应用到迷你走势与分时图
        val ordered = market.stocks.values.sortedByDescending { st ->
            (if (st.code == preferredFirstCode) 2 else 0) + (if (market.watchlist.contains(st.code)) 1 else 0)
        }
        val needIntraday = ordered.filterNot { market.realIntradayLoaded.contains(it.code) }
        for (batch in needIntraday.chunked(5)) {
            val results = batch.map { st ->
                async { Triple(st.code, st.isAshare, fetchIntraday(quoteCodeOf(st), st.market, st.decimals)) }
            }.awaitAll()
            if (!market.realConnected) return@coroutineScope
            for ((code, isA, pts) in results) {
                if (!pts.isNullOrEmpty()) {
                    market.stocks[code]?.let { st ->
                        st.points = pts
                        market.realIntradayLoaded.add(code)
                        if (isA) market.simMinute = pts.last().minuteIndex.coerceIn(0, 241)
                    }
                }
            }
        }

        // 3. 日K 与 五日（每只股票内部串行请求，保持全局最多 5 个并发连接；已加载的跳过）
        for (batch in ordered.chunked(5)) {
            val results = batch.map { st ->
                async {
                    val tc = quoteCodeOf(st)
                    val k = if (!market.realKlineLoaded.contains(st.code)) fetchDailyKline(tc, st.market) else null
                    val f = if (st.market != Market.US && !market.realFiveDayLoaded.contains(st.code)) {
                        fetchFiveDay(tc, st.market, st.decimals)
                    } else {
                        null
                    }
                    Triple(st.code, k, f)
                }
            }.awaitAll()
            if (!market.realConnected) return@coroutineScope
            for ((code, k, f) in results) {
                val st = market.stocks[code] ?: continue
                if (!k.isNullOrEmpty()) {
                    st.daily = k
                    market.realKlineLoaded.add(code)
                }
                if (!f.isNullOrEmpty()) {
                    st.fiveDay = f
                    market.realFiveDayLoaded.add(code)
                }
            }
        }
        market.tickCounter++
    }
}

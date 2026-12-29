package com.minglan.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minglan.model.Market
import com.minglan.model.OrderSide
import com.minglan.motion.MingLanMotion
import com.minglan.state.AppState
import com.minglan.theme.LocalFinanceColors
import com.minglan.theme.changeColor
import com.minglan.theme.isAppInDarkTheme
import com.minglan.util.fixed
import com.minglan.util.formatCompactCn
import com.minglan.util.formatPct
import com.minglan.util.formatQty
import com.minglan.util.formatSignedNum
import com.minglan.ui.components.AnimatedNumText
import com.minglan.ui.components.AppCard
import com.minglan.ui.components.CandlestickChart
import com.minglan.ui.components.ChangePill
import com.minglan.ui.components.FilterChip
import com.minglan.ui.components.IntradayChart
import com.minglan.ui.components.MarketTag
import com.minglan.ui.components.MetricCell
import com.minglan.ui.components.RealAwareOrderBook
import com.minglan.ui.components.TabularNums
import com.minglan.ui.components.TagPill
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.verticalScrollBar
import top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.FavoritesFill
import top.yukonga.miuix.kmp.icon.symbol.LightDarkMode
import top.yukonga.miuix.kmp.squircle.rememberSquircleShape
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

@OptIn(ExperimentalScrollBarApi::class)
@Composable
fun StockDetailScreen(
    code: String,
    appState: AppState,
    backdrop: Backdrop,
    onClose: () -> Unit,
) {
    val market = appState.market
    val trading = appState.trading
    val finance = LocalFinanceColors.current
    val stock = market.stocks[code]

    if (stock == null) {
        onClose()
        return
    }

    var chartTab by remember(code) { mutableIntStateOf(0) }
    var subTab by remember(code) { mutableIntStateOf(0) }
    val detailListState = rememberLazyListState()
    var ma5On by remember(code) { mutableStateOf(appState.settings.showCandleMA) }
    var ma10On by remember(code) { mutableStateOf(appState.settings.showCandleMA) }
    var ma20On by remember(code) { mutableStateOf(false) }

    val watched = market.watchlist.contains(code)
    val starWeight by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (watched) 680f else 330f,
        animationSpec = MingLanMotion.Gentle,
        label = "starWeight",
    )

    val baseColor = changeColor(stock.changePct, finance)
    val tickHighlight = remember { mutableStateOf(baseColor) }
    LaunchedEffect(stock.price) {
        tickHighlight.value = if (stock.lastTickDir >= 0) finance.up else finance.down
        kotlinx.coroutines.delay(420)
        tickHighlight.value = baseColor
    }
    val priceColor by animateColorAsState(tickHighlight.value, MingLanMotion.ColorStandard, label = "priceFlash")
    val realActive = appState.settings.useRealData && market.realConnected

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Top App Bar
        Surface(color = MiuixTheme.colorScheme.background, modifier = Modifier.fillMaxWidth()) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Row(
                modifier = Modifier.widthIn(max = 1080.dp).fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onClose,
                    minWidth = 40.dp,
                    minHeight = 40.dp,
                ) {
                    Symbol(
                        symbol = MiuixIcons.Symbol.ChevronBackward,
                        contentDescription = "返回",
                        modifier = Modifier.size(24.dp),
                        tint = MiuixTheme.colorScheme.onBackground,
                    )
                }
                Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stock.name,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.width(8.dp))
                        MarketTag(stock.market.shortLabel, stock.code)
                    }
                    Text(
                        text = "${stock.code} · ${stock.sector}",
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = { appState.toggleWatch(code) },
                    minWidth = 40.dp,
                    minHeight = 40.dp,
                ) {
                    Symbol(
                        symbol = if (watched) MiuixIcons.Symbol.FavoritesFill else MiuixIcons.Symbol.Favorites,
                        contentDescription = if (watched) "移出自选" else "加入自选",
                        modifier = Modifier.size(23.dp),
                        weight = starWeight,
                        tint = if (watched) finance.gold else MiuixTheme.colorScheme.onBackgroundVariant,
                    )
                }
                val isDark = isAppInDarkTheme()
                IconButton(
                    onClick = { appState.updateSettings { s -> s.copy(darkMode = if (isDark) 1 else 2) } },
                    minWidth = 40.dp,
                    minHeight = 40.dp,
                ) {
                    Symbol(
                        symbol = MiuixIcons.Symbol.LightDarkMode,
                        contentDescription = "切换主题",
                        modifier = Modifier.size(22.dp),
                        tint = MiuixTheme.colorScheme.onBackground,
                    )
                }
            }
            }
        }

        LazyColumn(
            state = detailListState,
            modifier = Modifier.widthIn(max = 1080.dp).fillMaxWidth().weight(1f).verticalScrollBar(state = detailListState),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "hero_price") {
                AppCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            AnimatedNumText(
                                text = stock.price.fixed(stock.decimals),
                                numericValue = stock.price,
                                fontSize = 38.sp,
                                fontWeight = FontWeight.Bold,
                                color = priceColor,
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = formatSignedNum(stock.changeAmount, stock.decimals),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = baseColor,
                                )
                                Spacer(Modifier.width(10.dp))
                                ChangePill(stock.changePct, compact = true)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                if (realActive) "腾讯行情 · ${stock.currency}" else "模拟行情 · ${stock.currency}",
                                fontSize = 11.sp,
                                color = if (realActive) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            if (realActive) {
                                Text("同步 ${market.lastRealSyncLabel}", fontSize = 10.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("量 ${formatQty(stock.volume, stock.isAshare)}", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface, style = TabularNums)
                            Text("额 ${formatCompactCn(stock.amount)}", fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, style = TabularNums)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        MetricCell("今开", stock.open.fixed(stock.decimals), valueColor = changeColor(stock.open - stock.prevClose, finance), modifier = Modifier.weight(1f))
                        MetricCell("最高", stock.high.fixed(stock.decimals), valueColor = changeColor(stock.high - stock.prevClose, finance), modifier = Modifier.weight(1f))
                        MetricCell("最低", stock.low.fixed(stock.decimals), valueColor = changeColor(stock.low - stock.prevClose, finance), modifier = Modifier.weight(1f), align = androidx.compose.ui.text.style.TextAlign.End)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        MetricCell("昨收", stock.prevClose.fixed(stock.decimals), modifier = Modifier.weight(1f))
                        if (stock.hasPriceLimit) {
                            MetricCell("涨停", stock.limitUp.fixed(stock.decimals), valueColor = finance.up, modifier = Modifier.weight(1f))
                            MetricCell("跌停", stock.limitDown.fixed(stock.decimals), valueColor = finance.down, modifier = Modifier.weight(1f), align = androidx.compose.ui.text.style.TextAlign.End)
                        } else {
                            MetricCell("换手率", "${stock.turnoverRate.fixed(2)}%", modifier = Modifier.weight(1f))
                            MetricCell("振幅", "${stock.amplitudePct.fixed(2)}%", modifier = Modifier.weight(1f), align = androidx.compose.ui.text.style.TextAlign.End)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    DayRangeIndicator(
                        low = stock.low,
                        high = stock.high,
                        prevClose = stock.prevClose,
                        price = stock.price,
                        decimals = stock.decimals,
                    )
                }
            }

            item(key = "chart_card") {
                AppCard {
                    GlassSegmentedTabRow(
                        tabs = listOf("分时", "五日", "日K", "周K"),
                        selectedIndex = chartTab,
                        onSelect = { chartTab = it },
                        backdrop = backdrop,
                        modifier = Modifier.fillMaxWidth(),
                        height = 38.dp,
                    )
                    Spacer(Modifier.height(12.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(animationSpec = MingLanMotion.SizeStandard),
                    ) {
                        key(chartTab) {
                            when (chartTab) {
                            0 -> {
                                if (realActive && !market.realIntradayLoaded.contains(stock.code)) {
                                    ChartPlaceholder("正在从腾讯财经同步真实分时走势…")
                                } else {
                                    IntradayChart(
                                        points = stock.points,
                                        prevClose = stock.prevClose,
                                        decimals = stock.decimals,
                                        midLabel = when (stock.market) {
                                            Market.HK -> "12:00/13:00"
                                            Market.US -> "12:45 ET"
                                            else -> "11:30/13:00"
                                        },
                                        endLabel = when (stock.market) {
                                            Market.HK -> "16:00"
                                            Market.US -> "16:00 ET"
                                            else -> "15:00"
                                        },
                                    )
                                }
                            }
                            1 -> {
                                when {
                                    realActive && stock.market == Market.US -> ChartPlaceholder("美股免费公开接口不提供历史五日分钟序列，可在「分时」或「日K」查看真实行情")
                                    realActive && !market.realFiveDayLoaded.contains(stock.code) -> ChartPlaceholder("正在从腾讯财经同步真实五日分时…")
                                    else -> {
                                        val five = market.fiveDaySeries(stock)
                                        // 五日分时涨跌幅基准为上一交易日收盘价（前 4 日序列的最后一点）
                                        IntradayChart(
                                            points = five,
                                            prevClose = stock.fiveDay.lastOrNull()?.price ?: stock.prevClose,
                                            decimals = stock.decimals,
                                            domainMaxMinute = 1204f,
                                        )
                                    }
                                }
                            }
                            2, 3 -> {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(bottom = 10.dp),
                                    ) {
                                        FilterChip("MA5", ma5On, { ma5On = !ma5On }, accentColor = finance.ma5, fontSize = 11, soft = true)
                                        FilterChip("MA10", ma10On, { ma10On = !ma10On }, accentColor = finance.ma10, fontSize = 11, soft = true)
                                        FilterChip("MA20", ma20On, { ma20On = !ma20On }, accentColor = finance.ma20, fontSize = 11, soft = true)
                                    }
                                    if (realActive && !market.realKlineLoaded.contains(stock.code)) {
                                        ChartPlaceholder("正在从腾讯财经同步真实K线数据…")
                                    } else {
                                        CandlestickChart(
                                            candles = if (chartTab == 2) stock.daily else market.weeklyCandles(stock, 5),
                                            decimals = stock.decimals,
                                            showMA5 = ma5On,
                                            showMA10 = ma10On,
                                            showMA20 = ma20On,
                                            visibleCount = if (chartTab == 2) 60 else 28,
                                        )
                                    }
                                }
                            }
                            }
                        }
                    }
                }
            }

            item(key = "sub_tabs") {
                TabRow(
                    tabs = listOf("盘口", "逐笔", "简况", "资讯"),
                    selectedTabIndex = subTab,
                    onTabSelected = { subTab = it },
                )
            }

            item(key = "sub_content") {
                AnimatedContent(
                    targetState = subTab,
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        (fadeIn(MingLanMotion.Standard) +
                            slideInHorizontally(MingLanMotion.OffsetStandard, initialOffsetX = { (it * 0.08f * dir).toInt() })) togetherWith
                            fadeOut(MingLanMotion.Snappy)
                    },
                    label = "subTabContent",
                ) { tab ->
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        when (tab) {
                            0 -> AppCard {
                                RealAwareOrderBook(
                                    stock = stock,
                                    market = market,
                                    realEnabled = appState.settings.useRealData,
                                    onPriceClick = { price ->
                                        appState.openQuickTrade(stock.code, OrderSide.BUY, price)
                                    },
                                )
                            }
                            1 -> {
                                if (realActive) {
                                    AppCard {
                                        Text(
                                            "免费公开行情接口不提供逐笔成交流（需 Level-2 授权）。当前最新价、分时走势、日K/周K与五档盘口均来自腾讯财经真实行情；如需体验模拟逐笔推送，可在右上角设置中关闭「真实行情数据」。",
                                            fontSize = 13.sp,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            lineHeight = 19.sp,
                                        )
                                    }
                                } else {
                                    val ticks = market.ticksFeed[stock.code].orEmpty()
                                    if (ticks.isEmpty()) {
                                        AppCard {
                                            Text("开盘竞价结束后生成逐笔成交明细，当前时段 ${stock.open.fixed(stock.decimals)}", fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                        }
                                    } else {
                                        AppCard(insideMargin = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                                            val shownTicks = ticks.take(24)
                                            shownTicks.forEachIndexed { idx, t ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(t.time, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, modifier = Modifier.width(52.dp), style = TabularNums)
                                                    Text(
                                                        t.price.fixed(stock.decimals),
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = if (t.direction > 0) finance.up else finance.down,
                                                        modifier = Modifier.weight(1f),
                                                        style = TabularNums,
                                                    )
                                                    TagPill(
                                                        text = if (t.direction > 0) "主动买" else "主动卖",
                                                        color = if (t.direction > 0) finance.up else finance.down,
                                                    )
                                                    Text(
                                                        if (stock.isAshare) "${t.volume / 100}手" else "${t.volume}股",
                                                        fontSize = 12.sp,
                                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                        modifier = Modifier.width(58.dp),
                                                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                                                        style = TabularNums,
                                                    )
                                                }
                                                if (idx != shownTicks.lastIndex) {
                                                    HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            2 -> AppCard {
                                Text("公司简介", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
                                Spacer(Modifier.height(8.dp))
                                Text(stock.description, fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurfaceSecondary, lineHeight = 20.sp)
                                Spacer(Modifier.height(14.dp))
                                HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                                Spacer(Modifier.height(12.dp))
                                ProfileRow("所属板块", stock.sector, "交易市场", stock.market.label)
                                Spacer(Modifier.height(10.dp))
                                ProfileRow("交易币种", stock.currency, "折算汇率", "1${stock.currency} = ${stock.fxToCny.fixed(2)}元")
                                Spacer(Modifier.height(10.dp))
                                ProfileRow("每手单位", "${stock.lotSize} 股/手", "交易制度", if (stock.isAshare && appState.settings.tPlusOne) "T+1" else "T+0")
                                Spacer(Modifier.height(10.dp))
                                ProfileRow("总市值", "${stock.marketCapYi.fixed(0)} 亿元", "市盈率 / 市净率", "${if (stock.pe <= 0) "亏损" else stock.pe.fixed(1)} / ${stock.pb.fixed(2)}")
                            }
                            else -> {
                                val related = market.newsFeed.filter { it.sector == stock.sector }
                                if (related.isEmpty()) {
                                    AppCard {
                                        Text("该板块暂无最新资讯，可在「复盘 - 财经快讯」推送消息", fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                    }
                                } else {
                                    related.take(10).forEach { n ->
                                        AppCard {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                TagPill(
                                                    if (n.direction > 0) "利好" else if (n.direction < 0) "利空" else "资讯",
                                                    color = if (n.direction > 0) finance.up else if (n.direction < 0) finance.down else finance.flat,
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(n.timeLabel, fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, style = TabularNums)
                                            }
                                            Spacer(Modifier.height(6.dp))
                                            Text(n.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
                                            Spacer(Modifier.height(4.dp))
                                            Text(n.summary, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceSecondary, lineHeight = 18.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom trade action bar
        val pos = trading.positions[stock.code]
        val sellable = trading.sellableShares(stock.code, market, appState.settings.tPlusOne)
        Surface(color = MiuixTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier.widthIn(max = 1080.dp).fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    if (pos != null) {
                        Text(
                            text = "持有 ${pos.shares} 股（可卖 $sellable 股）· 浮动盈亏 ${formatPct(trading.positionPnlPct(pos, stock))}",
                            fontSize = 11.sp,
                            color = changeColor(trading.positionPnlCny(pos, stock), finance),
                            modifier = Modifier.padding(bottom = 8.dp),
                            style = TabularNums,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { appState.openQuickTrade(stock.code, OrderSide.BUY) },
                            modifier = Modifier.weight(1f),
                            minHeight = 48.dp,
                            cornerRadius = 14.dp,
                            colors = ButtonDefaults.buttonColors(color = finance.up, contentColor = Color.White),
                        ) {
                            Text("买入", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        Button(
                            onClick = { appState.openQuickTrade(stock.code, OrderSide.SELL) },
                            modifier = Modifier.weight(1f),
                            minHeight = 48.dp,
                            cornerRadius = 14.dp,
                            colors = ButtonDefaults.buttonColors(color = finance.down, contentColor = Color.White),
                        ) {
                            Text("卖出", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun DayRangeIndicator(
    low: Double,
    high: Double,
    prevClose: Double,
    price: Double,
    decimals: Int,
) {
    val finance = LocalFinanceColors.current
    val span = (high - low).takeIf { it > 1e-6 } ?: 1.0
    val posTarget = ((price - low) / span).coerceIn(0.0, 1.0).toFloat()
    val refTarget = ((prevClose - low) / span).coerceIn(0.0, 1.0).toFloat()
    val pos by animateFloatAsState(posTarget, animationSpec = MingLanMotion.Gauge, label = "dayRangePos")
    val refPos by animateFloatAsState(refTarget, animationSpec = MingLanMotion.Gauge, label = "dayRangeRef")
    val dotColor = changeColor(price - prevClose, finance)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("低 ${low.fixed(decimals)}", fontSize = 11.sp, color = finance.down, style = TabularNums)
            Text(
                text = if (high > low && prevClose in low..high) "日内价格位置 · 刻度为昨收" else "日内价格位置 · 昨收在今日区间外",
                fontSize = 10.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
            )
            Text("高 ${high.fixed(decimals)}", fontSize = 11.sp, color = finance.up, style = TabularNums)
        }
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().height(16.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            val travel = (maxWidth - 14.dp).coerceAtLeast(0.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(rememberSquircleShape(RoundedCornerShape(3.dp)))
                    .background(
                        Brush.horizontalGradient(
                            listOf(finance.down.copy(alpha = 0.32f), MiuixTheme.colorScheme.surfaceContainerHigh, finance.up.copy(alpha = 0.32f)),
                        )
                    ),
            )
            if (high > low && prevClose in low..high) {
                Box(
                    modifier = Modifier
                        .padding(start = ((travel + 12.dp) * refPos).coerceAtLeast(0.dp))
                        .width(2.dp)
                        .height(12.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.6f)),
                )
            }
            Box(
                modifier = Modifier
                    .padding(start = (travel * pos).coerceAtLeast(0.dp))
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(MiuixTheme.colorScheme.surfaceContainer)
                    .padding(2.5.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
        }
    }
}

@Composable
private fun ChartPlaceholder(text: String) {
    Box(
        modifier = Modifier.fillMaxWidth().height(212.dp).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(size = 24.dp)
            Spacer(Modifier.height(10.dp))
            Text(
                text = text,
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                lineHeight = 20.sp,
            )
        }
    }
}

@Composable
private fun ProfileRow(l1: String, v1: String, l2: String, v2: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text(l1, fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            Text(v1, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 2.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(l2, fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            Text(v2, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

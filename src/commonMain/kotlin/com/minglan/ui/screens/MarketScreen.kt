package com.minglan.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minglan.model.Market
import com.minglan.motion.MingLanMotion
import com.minglan.state.AppState
import com.minglan.state.MainTab
import com.minglan.state.PickerMode
import com.minglan.theme.LocalFinanceColors
import com.minglan.theme.changeColor
import com.minglan.theme.isAppInDarkTheme
import com.minglan.ui.components.AnimatedNumText
import com.minglan.ui.components.AppCard
import com.minglan.ui.components.EmptyState
import com.minglan.ui.components.FilterChip
import com.minglan.ui.components.LiveStatusDot
import com.minglan.ui.components.MetricCell
import com.minglan.ui.components.Sparkline
import com.minglan.ui.components.StockRow
import com.minglan.ui.components.TabularNums
import com.minglan.ui.components.TagPill
import com.minglan.util.fixed
import com.minglan.util.formatCompactCn
import com.minglan.util.formatPct
import com.minglan.util.formatSignedNum
import com.minglan.util.formatTradeDate
import com.minglan.util.tradingTimeLabel
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow
import top.yukonga.miuix.kmp.glass.GlassTabRow
import top.yukonga.miuix.kmp.glass.GlassTabRowDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Financial
import top.yukonga.miuix.kmp.icon.symbol.LightDarkMode
import top.yukonga.miuix.kmp.icon.symbol.Pause
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi
import top.yukonga.miuix.kmp.basic.verticalScrollBar
import top.yukonga.miuix.kmp.squircle.rememberSquircleShape
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs

@OptIn(ExperimentalScrollBarApi::class)
@Composable
fun MarketScreen(
    appState: AppState,
    backdrop: Backdrop,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val market = appState.market
    var viewMode by remember { mutableIntStateOf(0) }
    var marketFilter by remember { mutableStateOf("全部") }
    var sortIndex by remember { mutableIntStateOf(0) }

    val filters = remember { listOf("全部", "沪A", "深A", "港股", "美股") }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // 排行仅在列表内容作用域读取：行情 tick 只触发列表与可见行刷新，不额外产生独立定时重排帧
    val rankingState = remember(market, marketFilter, sortIndex) {
        androidx.compose.runtime.derivedStateOf {
            val base = when (marketFilter) {
                "沪A" -> market.stocks.values.filter { it.market == Market.SH }
                "深A" -> market.stocks.values.filter { it.market == Market.SZ }
                "港股" -> market.stocks.values.filter { it.market == Market.HK }
                "美股" -> market.stocks.values.filter { it.market == Market.US }
                else -> market.stocks.values
            }.toList()
            when (sortIndex) {
                0 -> base.sortedByDescending { it.changePct }
                1 -> base.sortedBy { it.changePct }
                2 -> base.sortedByDescending { it.amount * it.fxToCny }
                else -> base.sortedByDescending { it.turnoverRate }
            }
        }
    }

    PullToRefresh(
        isRefreshing = appState.marketRefreshing,
        onRefresh = { scope.launch { appState.refreshMarketNow() } },
        contentPadding = contentPadding,
        modifier = modifier.fillMaxSize(),
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        refreshTexts = listOf("下拉刷新行情", "松开立即刷新", "正在同步腾讯行情…", "行情已更新"),
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .widthIn(max = 1240.dp)
                    .fillMaxWidth()
                    .verticalScrollBar(state = listState),
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "topbar") { MarketTopBar(appState) }

                item(key = "indices") { MarketIndicesStrip(appState) }

                item(key = "breadth") { MarketBreadthCard(appState) }

                item(key = "segment") {
                    GlassSegmentedTabRow(
                        tabs = listOf("个股排行", "板块热力"),
                        selectedIndex = viewMode,
                        onSelect = { viewMode = it },
                        backdrop = backdrop,
                        modifier = Modifier.fillMaxWidth(),
                        height = 38.dp,
                    )
                }

                if (viewMode == 0) {
                    item(key = "filters") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                filters.forEach { f ->
                                    FilterChip(label = f, selected = marketFilter == f, onClick = { marketFilter = f })
                                }
                            }
                            GlassTabRow(
                                tabs = listOf("涨幅", "跌幅", "成交额", "换手率"),
                                selectedIndex = sortIndex,
                                onSelect = { sortIndex = it },
                                backdrop = backdrop,
                                modifier = Modifier.fillMaxWidth(),
                                height = 36.dp,
                                colors = GlassTabRowDefaults.primaryColors(containerColor = MiuixTheme.colorScheme.surfaceContainerHigh),
                            )
                        }
                    }

                    val filteredStocks = rankingState.value
                    if (filteredStocks.isEmpty()) {
                        item(key = "filtered_empty") {
                            AppCard {
                                EmptyState(
                                    symbol = MiuixIcons.Symbol.Search,
                                    title = "该市场暂无符合条件的标的",
                                    description = "切换上方市场筛选或调整排序方式后再看看",
                                )
                            }
                        }
                    } else {
                        items(filteredStocks, key = { it.code }, contentType = { "stock_row" }) { stock ->
                            StockRow(
                                stock = stock,
                                appState = appState,
                                modifier = Modifier.animateItem(
                                    fadeInSpec = MingLanMotion.Standard,
                                    // 实时榜单按涨跌幅排序时每个 tick 都可能换位，禁用位移动画避免持续排布抖动
                                    placementSpec = null,
                                    fadeOutSpec = MingLanMotion.Snappy,
                                ),
                            )
                        }
                    }
                } else {
                    item(key = "sector_hint") {
                        Text(
                            "板块色温随实时涨跌幅平滑渐变 · 点击色块进入该板块筛选",
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onBackgroundVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }

                    item(key = "sector_grid") { MarketSectorGrid(appState) }
                }
            }
        }
    }
}

@Composable
private fun MarketTopBar(appState: AppState) {
    val market = appState.market
    val isDark = isAppInDarkTheme()
    val realActive = appState.settings.useRealData && market.realConnected

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val compactTop = maxWidth < 560.dp
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(if (compactTop) 38.dp else 42.dp)
                    .clip(rememberSquircleShape(RoundedCornerShape(13.dp)))
                    .background(Brush.linearGradient(listOf(MiuixTheme.colorScheme.primary, MiuixTheme.colorScheme.primary.copy(alpha = 0.65f)))),
                contentAlignment = Alignment.Center,
            ) {
                Symbol(
                    symbol = MiuixIcons.Symbol.Financial,
                    contentDescription = "明澜智投",
                    modifier = Modifier.size(25.dp),
                    tint = Color.White,
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("明澜智投", fontSize = if (compactTop) 19.sp else 21.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onBackground, maxLines = 1)
                    if (!compactTop) {
                        Spacer(Modifier.width(8.dp))
                        TagPill(text = if (realActive) "腾讯真实行情" else "PRO 模拟盘", color = MiuixTheme.colorScheme.primary)
                    }
                }
                Text(
                    text = when {
                        realActive && compactTop -> "腾讯行情 · ${formatTradeDate(market.calendarM, market.calendarD)}"
                        realActive -> "MINGLAN PRO · ${formatTradeDate(market.calendarM, market.calendarD)} · 腾讯财经实时行情 · 模拟撮合"
                        compactTop -> "模拟盘 · 第 ${market.dayIndex} 交易日"
                        else -> "MINGLAN PRO  ·  ${formatTradeDate(market.calendarY, market.calendarM, market.calendarD)}  ·  第 ${market.dayIndex} 交易日"
                    },
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    maxLines = 1,
                )
            }

            MarketClock(appState = appState, realActive = realActive)
            Spacer(Modifier.width(4.dp))
            IconButton(
                onClick = { appState.updateSettings { s -> s.copy(liveEnabled = !s.liveEnabled) } },
                minWidth = 36.dp,
                minHeight = 36.dp,
            ) {
                Symbol(
                    symbol = if (market.liveEnabled) MiuixIcons.Symbol.Pause else MiuixIcons.Symbol.Play,
                    contentDescription = if (market.liveEnabled) "暂停行情" else "恢复行情",
                    modifier = Modifier.size(20.dp),
                    tint = MiuixTheme.colorScheme.primary,
                )
            }
            IconButton(
                onClick = { appState.pickerMode = PickerMode.SELECT_DETAIL },
                minWidth = 36.dp,
                minHeight = 36.dp,
            ) {
                Symbol(
                    symbol = MiuixIcons.Symbol.Search,
                    contentDescription = "搜索标的",
                    modifier = Modifier.size(20.dp),
                    tint = MiuixTheme.colorScheme.onBackground,
                )
            }
            if (!compactTop) {
                IconButton(
                    onClick = { appState.updateSettings { s -> s.copy(darkMode = if (isDark) 1 else 2) } },
                    minWidth = 36.dp,
                    minHeight = 36.dp,
                ) {
                    Symbol(
                        symbol = MiuixIcons.Symbol.LightDarkMode,
                        contentDescription = "切换深浅色",
                        modifier = Modifier.size(20.dp),
                        tint = MiuixTheme.colorScheme.onBackground,
                    )
                }
            }
            IconButton(
                onClick = { appState.showSettings = true },
                minWidth = 36.dp,
                minHeight = 36.dp,
            ) {
                Symbol(
                    symbol = MiuixIcons.Symbol.Settings,
                    contentDescription = "偏好设置",
                    modifier = Modifier.size(20.dp),
                    tint = MiuixTheme.colorScheme.onBackground,
                )
            }
        }
    }
}

/** 顶部状态点与交易时钟：独立子组合，tick 只重组这一小块而不重建整条顶栏。 */
@Composable
private fun MarketClock(appState: AppState, realActive: Boolean) {
    val market = appState.market
    LiveStatusDot(active = market.liveEnabled)
    Spacer(Modifier.width(5.dp))
    Text(
        text = if (realActive) market.lastRealSyncLabel else tradingTimeLabel(market.simMinute),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = MiuixTheme.colorScheme.onBackground,
        style = TabularNums,
    )
}

@Composable
private fun MarketIndicesStrip(appState: AppState) {
    val market = appState.market
    val finance = LocalFinanceColors.current
    val realActive = appState.settings.useRealData && market.realConnected

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(horizontal = 1.dp, vertical = 2.dp),
    ) {
        items(market.indices, key = { it.id }) { idx ->
            val col = changeColor(idx.changePct, finance)
            val pending = realActive && !market.realIntradayLoaded.contains(idx.id)
            val sparkPrices = remember(idx.points, pending) {
                if (pending) emptyList() else idx.points.takeLast(40).map { it.price }
            }
            AppCard(
                modifier = Modifier.width(164.dp),
                cornerRadius = 20.dp,
                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                onClick = { appState.selectedIndexId = idx.id },
            ) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = idx.name,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurfaceSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(4.dp))
                    TagPill(text = idx.market.shortLabel, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 9)
                }
                Spacer(Modifier.height(6.dp))
                AnimatedNumText(
                    text = idx.price.fixed(2),
                    numericValue = idx.price,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = col,
                    modifier = Modifier.fillMaxWidth(),
                    animate = false,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(formatSignedNum(idx.changeAmount), fontSize = 11.sp, color = col, style = TabularNums)
                    Text(formatPct(idx.changePct), fontSize = 11.sp, fontWeight = FontWeight.Medium, color = col, style = TabularNums)
                }
                Spacer(Modifier.height(7.dp))
                Sparkline(
                    prices = sparkPrices,
                    color = col,
                    modifier = Modifier.fillMaxWidth().height(24.dp),
                )
            }
        }
    }
}

@Composable
private fun MarketBreadthCard(appState: AppState) {
    val market = appState.market
    val finance = LocalFinanceColors.current
    val realActive = appState.settings.useRealData && market.realConnected

    // 样本列表只在成分变化时重建；涨跌统计随 tick 更新，仅驱动本卡片重组
    val aShareStocks = remember(market.stocks.size) { market.stocks.values.filter { it.isAshare } }
    val upCount = aShareStocks.count { it.changePct > 0.0001 }
    val downCount = aShareStocks.count { it.changePct < -0.0001 }
    val flatCount = aShareStocks.size - upCount - downCount
    val totalCount = aShareStocks.size.coerceAtLeast(1)
    // 涨跌家数随 tick 高频变化，直接使用目标比例，避免数据刷新持续驱动弹簧帧循环
    val upW = upCount.toFloat() / totalCount
    val downW = downCount.toFloat() / totalCount
    val totalAmount = aShareStocks.sumOf { it.amount }
    val medianPct = remember(aShareStocks, market.tickCounter) {
        val sortedP = aShareStocks.map { it.changePct }.sorted()
        if (sortedP.isEmpty()) 0.0 else sortedP[sortedP.size / 2]
    }
    val limitUpCount = aShareStocks.count { it.price >= it.limitUp - 0.005 }
    val limitDownCount = aShareStocks.count { it.price <= it.limitDown + 0.005 }

    AppCard(insideMargin = PaddingValues(16.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("市场温度 · A股样本（${aShareStocks.size}只）", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
            val mood = when {
                upCount.toFloat() / totalCount > 0.62f -> "强势普涨"
                upCount.toFloat() / totalCount > 0.50f -> "震荡偏强"
                downCount.toFloat() / totalCount > 0.62f -> "弱势调整"
                downCount.toFloat() / totalCount > 0.50f -> "跌多涨少"
                else -> "结构分化"
            }
            TagPill(
                text = mood,
                color = if (upCount >= downCount) finance.up else finance.down,
            )
        }
        Spacer(Modifier.height(12.dp))
        val barShape = rememberSquircleShape(RoundedCornerShape(5.dp))
        val flatFraction = flatCount.toFloat() / totalCount
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(barShape)
                .graphicsLayer(),
        ) {
            val u = upW.coerceAtLeast(0f)
            val d = downW.coerceAtLeast(0f)
            val f = if (flatCount > 0) flatFraction.coerceAtLeast(0.02f) else 0f
            val gap = 2.dp.toPx()
            val segments = (if (upCount > 0) 1 else 0) + (if (flatCount > 0) 1 else 0) + (if (downCount > 0) 1 else 0)
            val usable = (size.width - gap * (segments - 1).coerceAtLeast(0)).coerceAtLeast(0f)
            val sum = (u + d + f).coerceAtLeast(0.0001f)
            var x = 0f
            if (upCount > 0) {
                val w = usable * u / sum
                drawRect(finance.up, Offset(x, 0f), Size(w, size.height))
                x += w + gap
            }
            if (flatCount > 0) {
                val w = usable * f / sum
                drawRect(finance.flat.copy(alpha = 0.35f), Offset(x, 0f), Size(w, size.height))
                x += w + gap
            }
            if (downCount > 0) {
                val w = usable * d / sum
                drawRect(finance.down, Offset(x, 0f), Size(w, size.height))
            }
        }
        Spacer(Modifier.height(12.dp))
        val limitColor = when {
            limitUpCount > limitDownCount -> finance.up
            limitDownCount > limitUpCount -> finance.down
            else -> finance.flat
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MetricCell("上涨家数", "${upCount} 家", valueColor = finance.up, modifier = Modifier.weight(1f))
            MetricCell("平盘", "${flatCount} 家", valueColor = finance.flat, modifier = Modifier.weight(0.8f))
            MetricCell("下跌家数", "${downCount} 家", valueColor = finance.down, modifier = Modifier.weight(1f))
            MetricCell("涨停 / 跌停", "$limitUpCount / $limitDownCount", valueColor = limitColor, align = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1.2f))
        }
        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (realActive) "A股样本成交额 ${formatCompactCn(totalAmount)}" else "模拟样本成交额 ${formatCompactCn(totalAmount)}",
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = TabularNums,
            )
            Text(
                "涨跌中位 ${formatPct(medianPct)}",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = changeColor(medianPct, finance),
                style = TabularNums,
            )
        }
    }
}

@Composable
private fun MarketSectorGrid(appState: AppState) {
    val market = appState.market
    val finance = LocalFinanceColors.current
    val isDark = isAppInDarkTheme()
    val summaries = market.sectorSummaries().filter { it.count > 0 }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val cols = if (maxWidth < 560.dp) 2 else if (maxWidth < 920.dp) 3 else 4
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            summaries.chunked(cols).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowItems.forEach { s ->
                        val intensity = (abs(s.changePct) / 3.2).coerceIn(0.12, 0.92).toFloat()
                        val baseCol = if (s.changePct >= 0) finance.up else finance.down
                        // 板块热力色随行情 tick 连续变化，直接使用目标色避免颜色弹簧永不停机地逐帧重组
                        val sectorBg = baseCol.copy(alpha = intensity * (if (isDark) 0.55f else 0.46f))
                        // 浅色模式色块为浅底，统一使用深色文字与加深强调色保证对比度；深色模式高热度切换白字
                        val solidText = isDark && intensity > 0.42f
                        val accentText = when {
                            solidText -> Color.White
                            isDark -> baseCol
                            else -> Color(baseCol.red * 0.62f, baseCol.green * 0.62f, baseCol.blue * 0.62f, 1f)
                        }
                        AppCard(
                            modifier = Modifier.weight(1f).heightIn(min = 142.dp),
                            cornerRadius = 18.dp,
                            insideMargin = PaddingValues(14.dp),
                            color = sectorBg,
                            onClick = {
                                appState.screenerPrefillSector = s.name
                                appState.currentTab = MainTab.INSIGHTS.ordinal
                            },
                        ) {
                            Text(
                                text = s.name,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (solidText) Color.White else MiuixTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(5.dp))
                            AnimatedNumText(
                                text = formatPct(s.changePct),
                                numericValue = s.changePct,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold,
                                color = accentText,
                                animate = false,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "领涨 ${s.leaderName}",
                                fontSize = 11.sp,
                                color = if (solidText) Color.White.copy(alpha = 0.9f) else MiuixTheme.colorScheme.onSurfaceSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "净流${if (s.netInflowYi >= 0) "+" else ""}${s.netInflowYi.fixed(1)}亿 · ${s.amountYi.fixed(0)}亿成交",
                                fontSize = 10.sp,
                                color = if (solidText) Color.White.copy(alpha = 0.84f) else MiuixTheme.colorScheme.onSurfaceSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TabularNums,
                            )
                        }
                    }
                    repeat(cols - rowItems.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

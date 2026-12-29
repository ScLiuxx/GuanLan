package com.minglan.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minglan.motion.MingLanMotion
import com.minglan.motion.rememberRustAnimatedSpring
import com.minglan.motion.rememberRustSpring
import com.minglan.state.AppState
import com.minglan.theme.LocalFinanceColors
import com.minglan.theme.changeColor
import com.minglan.util.fixed
import com.minglan.util.formatCny
import com.minglan.util.formatPct
import com.minglan.ui.components.AppCard
import com.minglan.ui.components.EmptyState
import com.minglan.ui.components.FilterChip
import com.minglan.ui.components.SectionHeader
import com.minglan.ui.components.StockRow
import com.minglan.ui.components.TagPill
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.verticalScrollBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AiSummary
import top.yukonga.miuix.kmp.icon.symbol.CheckmarkWithCircleBottom
import top.yukonga.miuix.kmp.icon.symbol.HighRisk
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Notifications
import top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun InsightsScreen(
    appState: AppState,
    backdrop: Backdrop,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    var tab by remember { mutableIntStateOf(0) }

    LaunchedEffect(appState.screenerPrefillSector) {
        if (appState.screenerPrefillSector != null) {
            tab = 1
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(modifier = Modifier.widthIn(max = 1240.dp).fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = contentPadding.calculateTopPadding(), start = 14.dp, end = 14.dp),
            ) {
                Text("资讯 · 选股 · 复盘", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onBackground)
                Text("消息驱动行情模拟引擎与交易者行为诊断", fontSize = 12.sp, color = MiuixTheme.colorScheme.onBackgroundVariant, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
                TabRow(
                    tabs = listOf("财经快讯", "智能选股", "交易复盘"),
                    selectedTabIndex = tab,
                    onTabSelected = { tab = it },
                )
            }

            val bodyPadding = PaddingValues(
                start = contentPadding.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
                end = contentPadding.calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
                top = 14.dp,
                bottom = contentPadding.calculateBottomPadding(),
            )

            when (tab) {
                0 -> NewsFeedContent(appState, bodyPadding)
                1 -> ScreenerContent(appState, bodyPadding)
                else -> ReviewContent(appState, bodyPadding)
            }
        }
    }
}

@OptIn(ExperimentalScrollBarApi::class)
@Composable
private fun NewsFeedContent(appState: AppState, contentPadding: PaddingValues) {
    val market = appState.market
    val finance = LocalFinanceColors.current
    var filter by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()

    val news = market.newsFeed.filter { n ->
        when (filter) {
            1 -> n.important
            2 -> n.direction > 0
            3 -> n.direction < 0
            else -> true
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth().verticalScrollBar(state = listState),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "catalyst") {
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Symbol(
                        symbol = MiuixIcons.Symbol.Notifications,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MiuixTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("事件驱动催化模拟器", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (appState.settings.useRealData && market.realConnected) {
                        "当前已接入腾讯真实行情：推送消息仅加入资讯流供复盘参考，不会篡改真实股价；关闭真实行情后可体验价格冲击模拟。"
                    } else {
                        "推送模拟突发消息，引擎会对对应行业板块施加瞬时价格冲击并持续传导余波，可在行情页观察板块与个股联动。"
                    },
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val realMode = appState.settings.useRealData && market.realConnected
                    Button(
                        onClick = {
                            val n = market.triggerManualNews(true)
                            appState.notify(
                                if (realMode) "利好快讯已加入资讯流：${n.sector ?: "全市场"}（真实行情模式不改变股价）"
                                else "利好快讯已推送：${n.sector ?: "全市场"}板块受催化走强"
                            )
                        },
                        modifier = Modifier.weight(1f),
                        minHeight = 40.dp,
                        colors = ButtonDefaults.buttonColors(color = finance.up, contentColor = Color.White),
                    ) {
                        Text("推送利好催化", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                    Button(
                        onClick = {
                            val n = market.triggerManualNews(false)
                            appState.notify(
                                if (realMode) "利空快讯已加入资讯流：${n.sector ?: "全市场"}（真实行情模式不改变股价）"
                                else "利空快讯已推送：${n.sector ?: "全市场"}板块短线承压"
                            )
                        },
                        modifier = Modifier.weight(1f),
                        minHeight = 40.dp,
                        colors = ButtonDefaults.buttonColors(color = finance.down, contentColor = Color.White),
                    ) {
                        Text("推送利空冲击", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                }
            }
        }

        item(key = "news_filter") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("全部", "重磅", "利好", "利空").forEachIndexed { idx, label ->
                    FilterChip(label = label, selected = filter == idx, onClick = { filter = idx })
                }
            }
        }

        if (news.isEmpty()) {
            item(key = "news_empty") {
                AppCard {
                    EmptyState(
                        symbol = MiuixIcons.Symbol.Notifications,
                        title = "暂无该类型快讯",
                        description = "切换上方筛选查看其他快讯，或在事件驱动催化模拟器中推送一条新消息",
                    )
                }
            }
        }

        items(news, key = { it.id }) { item ->
            val dirColor = when {
                item.direction > 0 -> finance.up
                item.direction < 0 -> finance.down
                else -> finance.flat
            }
            AppCard(
                modifier = Modifier.animateItem(
                    fadeInSpec = MingLanMotion.Standard,
                    placementSpec = null,
                    fadeOutSpec = MingLanMotion.Snappy,
                ),
                // 仅当快讯关联板块时可点击跳转筛选，避免无动作卡片出现按压反馈
                onClick = item.sector?.let { sec -> { appState.screenerPrefillSector = sec } },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TagPill(text = if (item.direction > 0) "利好" else if (item.direction < 0) "利空" else "中性", color = dirColor)
                    if (item.important) {
                        Spacer(Modifier.width(6.dp))
                        TagPill(text = "重磅", color = finance.gold)
                    }
                    if (item.sector != null) {
                        Spacer(Modifier.width(6.dp))
                        TagPill(text = item.sector, color = MiuixTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.weight(1f))
                    Text(item.timeLabel, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, style = com.minglan.ui.components.TabularNums)
                }
                Spacer(Modifier.height(8.dp))
                Text(item.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface, lineHeight = 21.sp)
                Spacer(Modifier.height(6.dp))
                Text(item.summary, fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurfaceSecondary, lineHeight = 19.sp)
                if (item.sector != null) {
                    Spacer(Modifier.height(8.dp))
                    Text("点击卡片筛选「${item.sector}」成分股 →", fontSize = 11.sp, color = MiuixTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@OptIn(ExperimentalScrollBarApi::class)
@Composable
private fun ScreenerContent(appState: AppState, contentPadding: PaddingValues) {
    val market = appState.market
    val finance = LocalFinanceColors.current

    var sector by remember { mutableStateOf("全部") }
    var maxPe by remember { mutableFloatStateOf(240f) }
    var maxChange by remember { mutableFloatStateOf(20f) }
    var minTurnover by remember { mutableFloatStateOf(0f) }
    val listState = rememberLazyListState()

    LaunchedEffect(appState.screenerPrefillSector) {
        appState.screenerPrefillSector?.let {
            sector = it
            appState.screenerPrefillSector = null
        }
    }

    val sectorOptions = remember { listOf("全部") + market.sectors }
    val selectedSectorIdx = sectorOptions.indexOf(sector).coerceAtLeast(0)

    // 筛选结果在列表内容作用域读取：行情 tick 只刷新结果条目，滑块与筛选卡片保持稳定
    val resultsState = remember(market, sector, maxPe, maxChange, minTurnover) {
        derivedStateOf {
            market.stocks.values.filter { s ->
                (sector == "全部" || s.sector == sector) &&
                    (maxPe >= 239f || s.pe in 0.01..maxPe.toDouble()) &&
                    s.changePct <= maxChange.toDouble() &&
                    s.turnoverRate >= minTurnover.toDouble()
            }.sortedByDescending { it.changePct }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth().verticalScrollBar(state = listState),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "filter_card") {
            AppCard(insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                OverlayDropdownPreference(
                    items = sectorOptions,
                    selectedIndex = selectedSectorIdx,
                    title = "行业板块",
                    summary = "限定特定主题赛道或全部市场",
                    onSelectedIndexChange = { sector = sectorOptions[it] },
                    insideMargin = PaddingValues(horizontal = 4.dp, vertical = 12.dp),
                )
                HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                SliderPreference(
                    value = maxPe,
                    onValueChange = { maxPe = it },
                    title = "市盈率 PE 上限",
                    summary = "过滤高估值泡沫标的（PE=0 代表亏损股）",
                    valueText = if (maxPe >= 239f) "不限" else "${maxPe.toInt()} 倍",
                    valueRange = 5f..240f,
                    insideMargin = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                )
                HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                SliderPreference(
                    value = maxChange,
                    onValueChange = { maxChange = it },
                    title = "当日涨幅上限",
                    summary = "避免追高，只选处于温和涨幅区间的标的",
                    valueText = formatPct(maxChange.toDouble()),
                    valueRange = -10f..20f,
                    insideMargin = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                )
                HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                SliderPreference(
                    value = minTurnover,
                    onValueChange = { minTurnover = it },
                    title = "最低换手率",
                    summary = "衡量资金交投活跃度",
                    valueText = "${minTurnover.toDouble().fixed(1)}%",
                    valueRange = 0f..5f,
                    insideMargin = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        text = "重置条件",
                        onClick = {
                            sector = "全部"
                            maxPe = 240f
                            maxChange = 20f
                            minTurnover = 0f
                        },
                        colors = ButtonDefaults.textButtonColors(
                            color = MiuixTheme.colorScheme.secondaryVariant,
                            textColor = MiuixTheme.colorScheme.onSurface,
                        ),
                    )
                    Button(
                        onClick = {
                            val results = resultsState.value
                            var added = 0
                            results.forEach { s ->
                                if (!market.watchlist.contains(s.code)) {
                                    market.toggleWatchlist(s.code)
                                    added++
                                }
                            }
                            appState.save()
                            appState.notify(
                                when {
                                    results.isEmpty() -> "当前筛选条件没有可加入自选的标的"
                                    added > 0 -> "已将 $added 只新标的加入自选（共 ${results.size} 只符合）"
                                    else -> "符合条件标的已全部在自选中"
                                }
                            )
                        },
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        minHeight = 36.dp,
                        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        Text("一键加入自选", fontSize = 13.sp)
                    }
                }
            }
        }

        val results = resultsState.value
        item(key = "result_header") {
            SectionHeader(
                title = "筛选结果（${results.size}）",
                subtitle = "按实时涨跌幅降序排列",
            )
        }

        if (results.isEmpty()) {
            item(key = "no_result") {
                AppCard {
                    EmptyState(
                        symbol = MiuixIcons.Symbol.AiSummary,
                        title = "没有符合当前条件的标的",
                        description = "尝试放宽市盈率上限或换手率阈值",
                        actionLabel = "重置筛选条件",
                        onAction = {
                            sector = "全部"
                            maxPe = 240f
                            maxChange = 20f
                            minTurnover = 0f
                        },
                    )
                }
            }
        } else {
            items(results, key = { it.code }) { s ->
                StockRow(
                    stock = s,
                    appState = appState,
                    extraInfo = "PE ${if (s.pe == 0.0) "亏损" else s.pe.fixed(1)} · 换手 ${s.turnoverRate.fixed(1)}%",
                    modifier = Modifier.animateItem(
                        fadeInSpec = MingLanMotion.Standard,
                        placementSpec = null,
                        fadeOutSpec = MingLanMotion.Snappy,
                    ),
                )
            }
        }
    }
}

@OptIn(ExperimentalScrollBarApi::class)
@Composable
private fun ReviewContent(appState: AppState, contentPadding: PaddingValues) {
    val market = appState.market
    val trading = appState.trading
    val finance = LocalFinanceColors.current
    val listState = rememberLazyListState()

    val equity = trading.totalEquityCny(market)
    val hasSamples = trading.trades.isNotEmpty() || trading.positions.isNotEmpty()
    val winRateRaw = trading.winRatePct()
    val plRatioRaw = trading.profitLossRatio()
    // 尚无平仓样本时按中性分计入，避免用虚构的胜率 / 盈亏比误导用户
    val winRate = winRateRaw ?: 50.0
    val plRatio = plRatioRaw ?: 1.0
    val mdd = trading.maxDrawdownPct(equity)

    val maxPosRatio = trading.positions.values.maxOfOrNull { pos ->
        val s = market.stocks[pos.code]
        if (s != null && equity > 0) (s.price * pos.shares * s.fxToCny) / equity else 0.0
    } ?: 0.0

    val winScore = if (winRateRaw == null) 50 else (((winRate - 30.0) / 40.0).coerceIn(0.0, 1.0) * 100).toInt()
    val plScore = if (plRatioRaw == null) 40 else ((plRatio / 2.5).coerceIn(0.0, 1.0) * 100).toInt()
    val riskScore = ((1.0 - mdd / 20.0).coerceIn(0.0, 1.0) * 100).toInt()
    val concScore = ((1.0 - ((maxPosRatio - 0.2) / 0.45).coerceIn(0.0, 1.0)) * 100).toInt()
    val totalScore = ((winScore * 0.25 + plScore * 0.25 + riskScore * 0.25 + concScore * 0.25)).toInt().coerceIn(0, 100)

    val rating = when {
        totalScore >= 80 -> "稳健大师级"
        totalScore >= 65 -> "纪律优良"
        totalScore >= 50 -> "进阶修炼中"
        else -> "需强化风控"
    }

    val ringAnim = rememberRustSpring(0f)
    LaunchedEffect(totalScore) {
        ringAnim.animateTo(totalScore / 100f, MingLanMotion.GentleSpec)
    }

    val suggestions = remember(winRateRaw, plRatioRaw, mdd, maxPosRatio, trading.totalFeesCny, trading.trades.size, appState.settings.tPlusOne) {
        buildList<Triple<String, String, Int>> {
            if (maxPosRatio > 0.35) {
                add(Triple("控制单一标的集中度", "第一大重仓股占总资产 ${(maxPosRatio * 100).fixed(1)}%，单一黑天鹅冲击较大，建议单票仓位上限控制在 25%~30%。", 0))
            } else {
                add(Triple("持仓分散度良好", "第一大重仓股仓位占比 ${(maxPosRatio * 100).fixed(1)}%，组合分散风险意识较好，继续坚持均衡配置。", 1))
            }
            if (winRateRaw == null) {
                add(Triple("尚无平仓样本", "完成至少一轮完整的买入与卖出后，系统将统计真实平仓胜率；当前该项按中性 50 分计入。", 3))
            } else if (winRateRaw < 48.0) {
                add(Triple("胜率低于 48%，审视入场时机", "当前平仓胜率 ${winRateRaw.fixed(1)}%。建议结合分时均线回踩、板块消息催化确认后再出手，减少追涨杀跌。", 2))
            } else {
                add(Triple("开仓胜率达标", "当前平仓胜率 ${winRateRaw.fixed(1)}%，入场逻辑执行有效；继续保持「先计划、后下单」的交易纪律。", 1))
            }
            if (plRatioRaw == null) {
                add(Triple("盈亏比样本不足", "需要同时存在盈利与亏损的平仓记录才能计算平均盈亏比；当前该项按中性 40 分计入，建议继续积累交易样本。", 3))
            } else if (plRatioRaw < 1.2) {
                add(Triple("盈亏比偏低，学会让利润奔跑", "当前平均盈亏比 ${plRatioRaw.fixed(2)}。建议亏损达 -4%~-5% 坚决止损，盈利标的可沿 MA10 分批止盈。", 0))
            } else {
                add(Triple("盈亏比结构健康", "平均盈亏比 ${plRatioRaw.fixed(2)}，截断亏损、放大盈利的策略正在发挥作用。", 1))
            }
            val feeRatio = if (trading.initialCapital > 0) trading.totalFeesCny / trading.initialCapital * 100 else 0.0
            if (feeRatio > 0.25 || trading.trades.size > 45) {
                add(Triple("警惕过度交易磨损本金", "累计交易 ${trading.trades.size} 笔，税费合计 ${formatCny(trading.totalFeesCny)}（占初始本金 ${feeRatio.fixed(2)}%）。频繁短线交易会让佣金与印花税显著侵蚀收益。", 2))
            }
            if (appState.settings.tPlusOne) {
                add(Triple("严守 A股 T+1 纪律", "A股当日买入需次日卖出。对于今日新仓若遇盘中冲高回落无法当日止损，尾盘建仓或分批低吸是更稳妥的 T+1 应对方式。", 3))
            }
            add(Triple("事件驱动联动复盘", "可在「财经快讯」页推送利好/利空模拟消息，观察对应板块的弹性差异，训练消息敏感度与板块轮动直觉。", 3))
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth().verticalScrollBar(state = listState),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!hasSamples) {
            item(key = "review_empty") {
                AppCard {
                    EmptyState(
                        symbol = MiuixIcons.Symbol.AiSummary,
                        title = "暂无交易复盘样本",
                        description = "完成首笔模拟交易后，系统将基于胜率、盈亏比、最大回撤与仓位集中度生成专属诊断建议",
                        actionLabel = "去行情选股",
                        onAction = { appState.currentTab = 0 },
                    )
                }
            }
        } else {
            item(key = "score_card") {
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(124.dp), contentAlignment = Alignment.Center) {
                            val ringTrackColor = MiuixTheme.colorScheme.secondaryContainer
                            val ringActiveColor = if (totalScore >= 70) finance.up else if (totalScore >= 50) MiuixTheme.colorScheme.primary else finance.gold
                            Canvas(modifier = Modifier.fillMaxSize().graphicsLayer()) {
                                val stroke = 10.dp.toPx()
                                val inset = stroke / 2 + 2.dp.toPx()
                                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                                drawArc(
                                    color = ringTrackColor,
                                    startAngle = -90f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = arcSize,
                                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                                )
                                drawArc(
                                    color = ringActiveColor,
                                    startAngle = -90f,
                                    sweepAngle = 360f * ringAnim.value,
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = arcSize,
                                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("$totalScore", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface)
                                Text("纪律评分", fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                            }
                        }
                        Spacer(Modifier.width(20.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("综合交易评级", fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                Spacer(Modifier.width(8.dp))
                                TagPill(rating, color = MiuixTheme.colorScheme.primary)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "基于胜率、盈亏比、最大回撤与仓位集中度四维模型实时测算，帮助你在无风险模拟环境中养成机构级交易习惯。",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                                lineHeight = 18.sp,
                            )
                        }
                    }

                    Spacer(Modifier.height(18.dp))
                    HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                    Spacer(Modifier.height(14.dp))

                    DimensionBar("开仓胜率贡献", winScore / 100f, finance.up)
                    Spacer(Modifier.height(12.dp))
                    DimensionBar("盈亏比控制", plScore / 100f, MiuixTheme.colorScheme.primary)
                    Spacer(Modifier.height(12.dp))
                    DimensionBar("回撤控制能力", riskScore / 100f, finance.gold)
                    Spacer(Modifier.height(12.dp))
                    DimensionBar("仓位分散健康度", concScore / 100f, finance.down)
                }
            }

            item(key = "advice_title") {
                SectionHeader(title = "专属复盘诊断建议", subtitle = "基于你当前真实模拟交易行为生成")
            }

            items(suggestions, key = { it.first }) { (title, desc, level) ->
                val (tagText, col) = when (level) {
                    1 -> "保持" to finance.down
                    0 -> "风控提醒" to finance.up
                    2 -> "重点改进" to finance.gold
                    else -> "进阶技巧" to MiuixTheme.colorScheme.primary
                }
                AppCard(
                    modifier = Modifier.animateItem(
                        fadeInSpec = MingLanMotion.Standard,
                        placementSpec = MingLanMotion.OffsetPlacement,
                        fadeOutSpec = MingLanMotion.Snappy,
                    ),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Symbol(
                            symbol = if (level == 1) MiuixIcons.Symbol.CheckmarkWithCircleBottom else if (level == 0) MiuixIcons.Symbol.HighRisk else MiuixIcons.Symbol.Info,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = col,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                        TagPill(tagText, color = col)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(desc, fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurfaceSecondary, lineHeight = 20.sp)
                }
            }
        }
    }
}

@Composable
private fun DimensionBar(label: String, value: Float, color: Color) {
    val target = value.coerceIn(0f, 1f)
    val trackColor = MiuixTheme.colorScheme.secondaryContainer
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurfaceSecondary)
            Text("${(target * 100).toInt()}%", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = color)
        }
        Spacer(Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .graphicsLayer(),
        ) {
            val r = CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(color = trackColor, cornerRadius = r)
            val w = size.width * target
            if (w > 0f) {
                drawRoundRect(color = color, size = Size(w, size.height), cornerRadius = r)
            }
        }
    }
}

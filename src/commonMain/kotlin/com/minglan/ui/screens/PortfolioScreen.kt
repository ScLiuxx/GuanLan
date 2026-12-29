package com.minglan.ui.screens

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minglan.model.OrderSide
import com.minglan.nav.AppRoute
import com.minglan.state.AppState
import com.minglan.theme.LocalFinanceColors
import com.minglan.theme.changeColor
import com.minglan.util.fixed
import com.minglan.util.formatCny
import com.minglan.util.formatCompactCn
import com.minglan.util.formatPct
import com.minglan.ui.components.AppCard
import com.minglan.ui.components.EmptyState
import com.minglan.ui.components.EquityCurveChart
import com.minglan.ui.components.MarketTag
import com.minglan.ui.components.MetricCell
import com.minglan.ui.components.SectionHeader
import com.minglan.ui.components.TabularNums
import com.minglan.ui.components.TagPill
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.nav.transition.navTransitionSource
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Hide
import top.yukonga.miuix.kmp.icon.symbol.Show
import top.yukonga.miuix.kmp.icon.symbol.Wallet
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.squircle.rememberSquircleShape
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun PortfolioScreen(
    appState: AppState,
    backdrop: Backdrop,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val market = appState.market
    val trading = appState.trading
    val finance = LocalFinanceColors.current
    val hide = appState.settings.hideAssets

    var rangeIndex by remember { mutableIntStateOf(0) }

    fun money(v: Double, plus: Boolean = false): String = if (hide) "****" else formatCny(v, plus)

    val equity = trading.totalEquityCny(market)
    val totalPnl = trading.totalPnlCny(market)
    val todayPnl = trading.todayPnlCny(market)
    val mktVal = trading.marketValueCny(market)

    val curvePoints = remember(rangeIndex, trading.equityCurve.size, equity, trading.intradayEquity.size) {
        when (rangeIndex) {
            0 -> {
                val intra = trading.intradayEquity.toList()
                val base = trading.prevDayEquity
                val benchToday = trading.benchmarkTodayPct()
                if (intra.size < 2) {
                    listOf(
                        com.minglan.model.EquityPoint("09:30", base, base),
                        com.minglan.model.EquityPoint(
                            com.minglan.util.tradingTimeLabel(market.simMinute),
                            equity,
                            base * (1.0 + benchToday / 100.0),
                        ),
                    )
                } else {
                    intra.mapIndexed { i, v ->
                        val progress = i.toDouble() / intra.lastIndex.coerceAtLeast(1)
                        com.minglan.model.EquityPoint(
                            label = com.minglan.util.tradingTimeLabel(i * 241 / intra.lastIndex.coerceAtLeast(1)),
                            equity = v,
                            benchmark = base * (1.0 + (benchToday / 100.0) * progress),
                        )
                    }
                }
            }
            1 -> trading.equityCurve.takeLast(22).toList() + com.minglan.model.EquityPoint(
                "当前",
                equity,
                trading.initialCapital * (1.0 + trading.benchmarkCumPct / 100.0),
            )
            else -> trading.equityCurve.toList() + com.minglan.model.EquityPoint(
                "当前",
                equity,
                trading.initialCapital * (1.0 + trading.benchmarkCumPct / 100.0),
            )
        }
    }

    val positions = trading.positions.values.toList()
    val sortedPositions = positions.sortedByDescending { pos ->
        (market.stocks[pos.code]?.let { it.price * pos.shares * it.fxToCny } ?: 0.0)
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = 1180.dp).fillMaxWidth(),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("资产总览", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onBackground)
                        Text("模拟账户 · 人民币统一折算（CNY）", fontSize = 12.sp, color = MiuixTheme.colorScheme.onBackgroundVariant)
                    }
                    IconButton(
                        onClick = { appState.updateSettings { it.copy(hideAssets = !it.hideAssets) } },
                        minWidth = 36.dp,
                        minHeight = 36.dp,
                    ) {
                        Symbol(
                            symbol = if (hide) MiuixIcons.Symbol.Hide else MiuixIcons.Symbol.Show,
                            contentDescription = "显隐资产",
                            modifier = Modifier.size(21.dp),
                            tint = MiuixTheme.colorScheme.onBackground,
                        )
                    }
                }
            }

            item(key = "hero") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = rememberSquircleShape(RoundedCornerShape(22.dp)),
                    color = Color.Transparent,
                ) {
                    Box(
                        modifier = Modifier
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MiuixTheme.colorScheme.primary,
                                        MiuixTheme.colorScheme.primary.copy(red = (MiuixTheme.colorScheme.primary.red * 0.55f).coerceAtLeast(0f), blue = (MiuixTheme.colorScheme.primary.blue * 1.08f).coerceAtMost(1f)),
                                    ),
                                ),
                            )
                            .padding(20.dp),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("账户总资产 (CNY)", fontSize = 13.sp, color = Color.White.copy(alpha = 0.82f))
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(rememberSquircleShape(RoundedCornerShape(6.dp)))
                                        .background(Color.White.copy(alpha = 0.18f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                ) {
                                    Text("模拟资金", fontSize = 10.sp, color = Color.White)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = money(equity),
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                style = TabularNums,
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "累计盈亏 ${money(totalPnl, plus = true)} (${formatPct(trading.totalPnlPct(market))})",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White,
                                    style = TabularNums,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "今日盈亏 ${money(todayPnl, plus = true)} (${formatPct(trading.todayPnlPct(market))})",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.88f),
                                style = TabularNums,
                            )

                            Spacer(Modifier.height(18.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(rememberSquircleShape(RoundedCornerShape(14.dp)))
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("持仓市值", fontSize = 11.sp, color = Color.White.copy(alpha = 0.78f))
                                    Spacer(Modifier.height(4.dp))
                                    Text(money(mktVal), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, style = TabularNums)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("可用现金", fontSize = 11.sp, color = Color.White.copy(alpha = 0.78f))
                                    Spacer(Modifier.height(4.dp))
                                    Text(money(trading.availableCashCny(market)), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, style = TabularNums)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("挂单冻结", fontSize = 11.sp, color = Color.White.copy(alpha = 0.78f))
                                    Spacer(Modifier.height(4.dp))
                                    Text(money(trading.frozenBuyCny(market)), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, style = TabularNums)
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            val posRatioTarget = if (equity > 0) (mktVal / equity).coerceIn(0.0, 1.0) else 0.0
                            val posRatio by androidx.compose.animation.core.animateFloatAsState(
                                targetValue = posRatioTarget.toFloat(),
                                animationSpec = top.yukonga.miuix.kmp.glass.GlassMotion.springOf(0.9f, 0.5f),
                                label = "assetAllocBar",
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    "持仓占比 ${(posRatioTarget * 100).fixed(1)}%",
                                    fontSize = 10.sp,
                                    color = Color.White.copy(alpha = 0.78f),
                                    style = TabularNums,
                                )
                                Text(
                                    "现金及冻结 ${((1.0 - posRatioTarget) * 100).fixed(1)}%",
                                    fontSize = 10.sp,
                                    color = Color.White.copy(alpha = 0.78f),
                                    style = TabularNums,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(rememberSquircleShape(RoundedCornerShape(3.dp))).background(Color.White.copy(alpha = 0.16f)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(posRatio)
                                        .height(6.dp)
                                        .clip(rememberSquircleShape(RoundedCornerShape(3.dp)))
                                        .background(Color.White.copy(alpha = 0.92f)),
                                )
                            }
                        }
                    }
                }
            }

            item(key = "curve_card") {
                AppCard {
                    GlassSegmentedTabRow(
                        tabs = listOf("今日分时", "近一月", "累计净值"),
                        selectedIndex = rangeIndex,
                        onSelect = { rangeIndex = it },
                        backdrop = backdrop,
                        modifier = Modifier.fillMaxWidth(),
                        height = 36.dp,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // 今日分时以昨收资产为基准，其余区间以初始本金为基准，保证图例颜色与曲线一致
                            val legendBase = if (rangeIndex == 0) trading.prevDayEquity else trading.initialCapital
                            Box(Modifier.size(8.dp).background(if (equity >= legendBase) finance.up else finance.down, RoundedCornerShape(4.dp)))
                            Spacer(Modifier.width(4.dp))
                            Text("我的资产", fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceSecondary)
                            Spacer(Modifier.width(12.dp))
                            Box(Modifier.size(8.dp).background(MiuixTheme.colorScheme.outline, RoundedCornerShape(4.dp)))
                            Spacer(Modifier.width(4.dp))
                            Text("市场基准参考", fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceSecondary)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    key(rangeIndex) {
                        EquityCurveChart(
                            points = curvePoints,
                            initialCapital = if (rangeIndex == 0) trading.prevDayEquity else trading.initialCapital,
                        )
                    }
                }
            }

            item(key = "metrics") {
                AppCard {
                    Text("核心绩效指标", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(12.dp))
                    val mdd = trading.maxDrawdownPct(equity)
                    val winRate = trading.winRatePct()
                    val plRatio = trading.profitLossRatio()
                    val sharpe = trading.sharpeRatio(equity)
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            MetricCell("累计收益率", formatPct(trading.totalPnlPct(market)), valueColor = changeColor(trading.totalPnlCny(market), finance), modifier = Modifier.weight(1f))
                            MetricCell(
                                "最大回撤",
                                if (mdd <= 0.0001) "0.00%" else "-${mdd.fixed(2)}%",
                                valueColor = if (mdd <= 0.0001) finance.flat else finance.down,
                                modifier = Modifier.weight(1f),
                            )
                            MetricCell("夏普比率(年化)", sharpe.fixed(2), modifier = Modifier.weight(1f), align = TextAlign.End)
                        }
                        Row(modifier = Modifier.fillMaxWidth()) {
                            MetricCell("平仓胜率", winRate?.let { formatPct(it, plus = false) } ?: "--", modifier = Modifier.weight(1f))
                            MetricCell("盈亏比", plRatio?.fixed(2) ?: "--", modifier = Modifier.weight(1f))
                            MetricCell("累计税费", formatCny(trading.totalFeesCny), modifier = Modifier.weight(1f), align = TextAlign.End)
                        }
                    }
                }
            }

            item(key = "position_header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("当前持仓", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onBackground)
                        Spacer(Modifier.width(8.dp))
                        TagPill("${positions.size} 只", color = MiuixTheme.colorScheme.primary)
                    }
                    if (positions.isNotEmpty() && equity > 0) {
                        Text("仓位 ${(mktVal / equity * 100).fixed(1)}%", fontSize = 12.sp, color = MiuixTheme.colorScheme.onBackgroundVariant, style = TabularNums)
                    }
                }
            }

            if (sortedPositions.isEmpty()) {
                item(key = "no_pos") {
                    AppCard {
                        EmptyState(
                            symbol = MiuixIcons.Symbol.Wallet,
                            title = "当前暂无持仓",
                            description = "前往行情榜单挑选心仪标的，或在下方一键买入示例组合",
                            actionLabel = "去行情选股",
                            onAction = { appState.currentTab = 0 },
                        )
                    }
                }
            } else {
                items(sortedPositions, key = { it.code }) { pos ->
                    val s = market.stocks[pos.code]
                    if (s != null) {
                        val mkt = s.price * pos.shares * s.fxToCny
                        val pnl = trading.positionPnlCny(pos, s)
                        val pnlPct = trading.positionPnlPct(pos, s)
                        val dayPnl = trading.positionDayPnlCny(pos, s)
                        val sellable = trading.sellableShares(pos.code, market, appState.settings.tPlusOne)
                        AppCard(
                            modifier = Modifier
                                .animateItem(
                                    fadeInSpec = top.yukonga.miuix.kmp.glass.GlassMotion.springOf(damping = 1f, response = 0.28f),
                                    placementSpec = top.yukonga.miuix.kmp.glass.GlassMotion.springOf(damping = 0.86f, response = 0.38f),
                                    fadeOutSpec = top.yukonga.miuix.kmp.glass.GlassMotion.springOf(damping = 1f, response = 0.22f),
                                )
                                .navTransitionSource(
                                route = AppRoute.StockDetail(pos.code),
                                cornerRadius = 20.dp,
                                containerColor = MiuixTheme.colorScheme.surfaceContainer,
                                sourceKey = "pos_${pos.code}",
                            ),
                            insideMargin = PaddingValues(16.dp),
                            onClick = { appState.openDetail(pos.code) },
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = s.name,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MiuixTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        MarketTag(s.market.shortLabel, s.code)
                                    }
                                    Text("${s.code} · ${s.currency}${s.price.fixed(s.decimals)}", fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, style = TabularNums)
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(money(mkt), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface, style = TabularNums)
                                    Text("持仓市值", fontSize = 10.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                            Spacer(Modifier.height(10.dp))
                            Row(modifier = Modifier.fillMaxWidth()) {
                                MetricCell("持仓 / 可卖", "${pos.shares} / $sellable", modifier = Modifier.weight(1.1f), valueSize = 13)
                                MetricCell("摊薄成本(CNY)", formatCny(pos.avgCostCny), modifier = Modifier.weight(1f), valueSize = 13)
                                MetricCell(
                                    "持仓收益率",
                                    formatPct(pnlPct),
                                    valueColor = changeColor(pnl, finance),
                                    align = TextAlign.End,
                                    modifier = Modifier.weight(1.5f),
                                    valueSize = 13,
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("浮动盈亏 ${money(pnl, plus = true)}", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = changeColor(pnl, finance), style = TabularNums)
                                    Text("今日 ${money(dayPnl, plus = true)}", fontSize = 11.sp, color = changeColor(dayPnl, finance), modifier = Modifier.padding(top = 2.dp), style = TabularNums)
                                }
                                Button(
                                    onClick = { appState.openQuickTrade(pos.code, OrderSide.BUY) },
                                    colors = ButtonDefaults.buttonColors(color = finance.upSoft, contentColor = finance.up),
                                    minHeight = 32.dp,
                                    minWidth = 0.dp,
                                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                ) {
                                    Text("加仓", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                }
                                Button(
                                    onClick = { appState.openQuickTrade(pos.code, OrderSide.SELL) },
                                    colors = ButtonDefaults.buttonColors(color = finance.downSoft, contentColor = finance.down),
                                    minHeight = 32.dp,
                                    minWidth = 0.dp,
                                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                ) {
                                    Text("减仓", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                }
                                Button(
                                    onClick = {
                                        val q = trading.sellableShares(pos.code, market, appState.settings.tPlusOne)
                                        if (q > 0) {
                                            appState.requestOrder(pos.code, OrderSide.SELL, com.minglan.model.OrderType.MARKET, s.price, q)
                                        } else {
                                            appState.notify("当前无可卖数量（T+1 未解冻或已全部挂出）")
                                        }
                                    },
                                    enabled = sellable > 0,
                                    colors = ButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.secondaryVariant, contentColor = MiuixTheme.colorScheme.onSecondaryVariant),
                                    minHeight = 32.dp,
                                    minWidth = 0.dp,
                                    insideMargin = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text("清仓", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }

            item(key = "account_mgmt") {
                AppCard(insideMargin = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                    ArrowPreference(
                        title = "交易日日结（T+1 解冻）",
                        summary = "结束当日交易，推进至下一交易日并解冻今日买入股份",
                        onClick = { appState.showSettleDialog = true },
                        insideMargin = PaddingValues(horizontal = 4.dp, vertical = 12.dp),
                    )
                    HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                    ArrowPreference(
                        title = "导出交割单 CSV",
                        summary = "下载完整委托与成交流水、税费与盈亏明细",
                        onClick = { appState.exportCsv() },
                        insideMargin = PaddingValues(horizontal = 4.dp, vertical = 12.dp),
                    )
                    HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                    ArrowPreference(
                        title = "重置模拟账户",
                        summary = "重新设定初始本金（10万 / 50万 / 100万 / 500万）并选择是否注入示例组合",
                        onClick = { appState.showResetDialog = true },
                        insideMargin = PaddingValues(horizontal = 4.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

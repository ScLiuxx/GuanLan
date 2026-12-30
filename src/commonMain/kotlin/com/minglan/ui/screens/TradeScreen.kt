package com.minglan.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minglan.model.OrderSide
import com.minglan.nav.AppRoute
import com.minglan.model.OrderStatus
import com.minglan.model.OrderType
import com.minglan.motion.MingLanMotion
import com.minglan.state.AppState
import com.minglan.state.PickerMode
import com.minglan.theme.LocalFinanceColors
import com.minglan.theme.changeColor
import com.minglan.util.fixed
import com.minglan.util.formatCny
import com.minglan.util.formatPct
import com.minglan.util.tradingTimeLabel
import com.minglan.ui.components.AppCard
import com.minglan.ui.components.EmptyState
import com.minglan.ui.components.MetricCell
import com.minglan.ui.components.OrderTicketPanel
import com.minglan.ui.components.RealAwareOrderBook
import com.minglan.ui.components.StockOrderRecordRowContent
import com.minglan.ui.components.TabularNums
import com.minglan.ui.components.TagPill
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.verticalScrollBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.BankCard
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.Hide
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.Show
import top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi
import top.yukonga.miuix.kmp.nav.transition.navTransitionSource
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.SinkFeedback

@OptIn(ExperimentalScrollBarApi::class)
@Composable
fun TradeScreen(
    appState: AppState,
    backdrop: Backdrop,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val market = appState.market
    val trading = appState.trading
    val finance = LocalFinanceColors.current

    var currentCode by remember { mutableStateOf(appState.ticketRequest?.code ?: "600519.SH") }
    var currentSide by remember { mutableStateOf(appState.ticketRequest?.side ?: OrderSide.BUY) }
    var prefillPrice by remember { mutableStateOf<Double?>(appState.ticketRequest?.price) }
    var prefillType by remember { mutableStateOf(appState.ticketRequest?.type ?: OrderType.LIMIT) }
    var prefillSeq by remember { mutableLongStateOf(appState.ticketRequest?.seq ?: 0L) }

    LaunchedEffect(appState.ticketRequest?.seq) {
        appState.ticketRequest?.let { req ->
            currentCode = req.code
            currentSide = req.side
            prefillPrice = req.price
            prefillType = req.type
            prefillSeq = req.seq
        }
    }

    var recordTab by remember { mutableIntStateOf(0) }
    val hideAssets = appState.settings.hideAssets
    val listState = rememberLazyListState()

    val selectedStock = market.stocks[currentCode] ?: market.stocks.values.first()

    val todayOrders = trading.orders.filter { it.dayIndex == market.dayIndex }
    val pendingOrders = trading.orders.filter { it.status == OrderStatus.PENDING }
    val tradesList = trading.trades

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWide = maxWidth >= 940.dp

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().verticalScrollBar(state = listState),
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item(key = "trade_header") {
                    Row(
                        modifier = Modifier.widthIn(max = 1280.dp).fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("交易下单", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onBackground, maxLines = 1)
                                Spacer(Modifier.width(8.dp))
                                TagPill(text = if (appState.settings.tPlusOne) "A股 T+1" else "全市场 T+0", color = MiuixTheme.colorScheme.primary)
                            }
                            Text(
                                text = when (selectedStock.market) {
                                    com.minglan.model.Market.HK -> "模拟撮合 · 佣金万2.5 · 印花税0.1%（双边）"
                                    com.minglan.model.Market.US -> "模拟撮合 · 佣金万2.5 · 美股免印花税"
                                    else -> "模拟撮合 · 佣金万2.5 · 印花税0.05%（卖出）"
                                },
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { appState.pickerMode = PickerMode.SELECT_DETAIL },
                            colors = ButtonDefaults.buttonColors(
                                color = MiuixTheme.colorScheme.surfaceContainer,
                                contentColor = MiuixTheme.colorScheme.primary,
                            ),
                            minHeight = 36.dp,
                            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Symbol(
                                symbol = MiuixIcons.Symbol.Search,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                                tint = MiuixTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("搜索标的", fontSize = 12.sp, maxLines = 1, color = MiuixTheme.colorScheme.primary)
                        }
                    }
                }

                if (isWide) {
                    item(key = "workstation") {
                        Row(
                            modifier = Modifier.widthIn(max = 1280.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            AppCard(
                                modifier = Modifier.weight(1.05f),
                                insideMargin = PaddingValues(20.dp),
                            ) {
                                OrderTicketPanel(
                                    appState = appState,
                                    initialCode = currentCode,
                                    initialSide = currentSide,
                                    initialPrice = prefillPrice,
                                    initialType = prefillType,
                                    prefillSeq = prefillSeq,
                                    onSwitchStock = {
                                        appState.lastTradeSide = currentSide
                                        appState.pickerSourceQuick = false
                                        appState.pickerMode = PickerMode.SELECT_FOR_TRADE
                                    },
                                    onSideChange = { currentSide = it },
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AccountBriefCard(appState)
                                AppCard {
                                    Text(
                                        "五档盘口 · ${selectedStock.name}",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(bottom = 8.dp),
                                    )
                                    RealAwareOrderBook(
                                        stock = selectedStock,
                                        market = market,
                                        realEnabled = appState.settings.useRealData,
                                        onPriceClick = { p ->
                                            prefillPrice = p
                                            prefillType = OrderType.LIMIT
                                            prefillSeq += 1
                                        },
                                    )
                                }
                            }
                        }
                    }
                } else {
                    item(key = "brief") {
                        AccountBriefCard(appState, modifier = Modifier.widthIn(max = 1280.dp).fillMaxWidth())
                    }
                    item(key = "ticket") {
                        AppCard(
                            modifier = Modifier.widthIn(max = 1280.dp).fillMaxWidth(),
                            insideMargin = PaddingValues(18.dp),
                        ) {
                            OrderTicketPanel(
                                appState = appState,
                                initialCode = currentCode,
                                initialSide = currentSide,
                                initialPrice = prefillPrice,
                                initialType = prefillType,
                                prefillSeq = prefillSeq,
                                onSwitchStock = {
                                    appState.lastTradeSide = currentSide
                                    appState.pickerSourceQuick = false
                                    appState.pickerMode = PickerMode.SELECT_FOR_TRADE
                                },
                                onSideChange = { currentSide = it },
                            )
                        }
                    }
                    item(key = "book") {
                        AppCard(modifier = Modifier.widthIn(max = 1280.dp).fillMaxWidth()) {
                            Text(
                                "五档盘口 · ${selectedStock.name}（点击价格带入）",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                            RealAwareOrderBook(
                                stock = selectedStock,
                                market = market,
                                realEnabled = appState.settings.useRealData,
                                onPriceClick = { p ->
                                    prefillPrice = p
                                    prefillType = OrderType.LIMIT
                                    prefillSeq += 1
                                },
                            )
                        }
                    }
                }

                item(key = "record_tabs") {
                    Column(modifier = Modifier.widthIn(max = 1280.dp).fillMaxWidth()) {
                        TabRow(
                            tabs = listOf(
                                "当日委托",
                                "挂单(${pendingOrders.size})",
                                "成交(${tradesList.size})",
                                "全部(${trading.orders.size})",
                            ),
                            selectedTabIndex = recordTab,
                            onTabSelected = { recordTab = it },
                        )
                    }
                }

                when (recordTab) {
                    2 -> {
                        if (tradesList.isEmpty()) {
                            item(key = "trades_empty") {
                                AppCard(modifier = Modifier.widthIn(max = 1280.dp).fillMaxWidth()) {
                                    EmptyState(
                                        symbol = MiuixIcons.Symbol.BankCard,
                                        title = "暂无成交记录",
                                        description = "提交市价单或价格合适的限价单即可立即撮合成交",
                                    )
                                }
                            }
                        } else {
                            item(key = "trades_card") {
                                AppCard(
                                    modifier = Modifier
                                        .widthIn(max = 1280.dp)
                                        .fillMaxWidth()
                                        .animateItem(
                                            fadeInSpec = MingLanMotion.Standard,
                                            fadeOutSpec = MingLanMotion.Snappy,
                                        ),
                                    insideMargin = PaddingValues(horizontal = 16.dp),
                                ) {
                                    val shownTrades = tradesList.take(80)
                                    shownTrades.forEachIndexed { idx, t ->
                                        val s = market.stocks[t.code]
                                        val sideCol = if (t.side == OrderSide.BUY) finance.up else finance.down
                                        Column(
                                            modifier = Modifier.fillMaxWidth()
                                                .navTransitionSource(
                                                    route = AppRoute.StockDetail(t.code),
                                                    cornerRadius = 14.dp,
                                                    containerColor = MiuixTheme.colorScheme.surfaceContainer,
                                                    sourceKey = "trade_${t.id}",
                                                )
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = remember { SinkFeedback(sinkAmount = 0.985f) },
                                                ) { appState.openDetail(t.code) }
                                                .padding(vertical = 11.dp),
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                TagPill(text = t.side.label, color = sideCol)
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = s?.name ?: t.code,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MiuixTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    "${t.price.fixed(s?.decimals ?: 2)} × ${t.quantity}股",
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MiuixTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    softWrap = false,
                                                    style = TabularNums,
                                                )
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                                Text(
                                                    "第${t.dayIndex}日 ${t.timeLabel} · 手续费 ${formatCny(t.feeCny)}" +
                                                        (if (t.side == OrderSide.SELL) " · 平仓盈亏 ${formatCny(t.realizedPnlCny, plus = true)}" else ""),
                                                    fontSize = 11.sp,
                                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    style = TabularNums,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text("成交 ${formatCny(t.amountCny)}", fontSize = 11.sp, color = sideCol, maxLines = 1, softWrap = false, style = TabularNums)
                                            }
                                        }
                                        if (idx != shownTrades.lastIndex) {
                                            HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                                        }
                                    }
                                    if (tradesList.size > 80) {
                                        Text(
                                            "仅展示最近 80 笔成交，共 ${tradesList.size} 笔",
                                            fontSize = 11.sp,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            modifier = Modifier.padding(vertical = 10.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        val list = when (recordTab) {
                            0 -> todayOrders
                            1 -> pendingOrders
                            else -> trading.orders
                        }
                        if (list.isEmpty()) {
                            item(key = "orders_empty") {
                                AppCard(modifier = Modifier.widthIn(max = 1280.dp).fillMaxWidth()) {
                                    EmptyState(
                                        symbol = MiuixIcons.Symbol.Document,
                                        title = if (recordTab == 1) "当前没有挂单中的委托" else "暂无委托记录",
                                        description = if (recordTab == 1) "低于现价买入或高于现价卖出的限价单将进入挂单队列" else "在上方交易面板提交你的第一笔模拟委托",
                                    )
                                }
                            }
                        } else {
                            item(key = "orders_card_$recordTab") {
                                AppCard(
                                    modifier = Modifier
                                        .widthIn(max = 1280.dp)
                                        .fillMaxWidth()
                                        .animateItem(
                                            fadeInSpec = MingLanMotion.Standard,
                                            fadeOutSpec = MingLanMotion.Snappy,
                                        ),
                                    insideMargin = PaddingValues(horizontal = 16.dp),
                                ) {
                                    val shownOrders = if (list.size > 80) list.take(80) else list
                                    shownOrders.forEachIndexed { idx, o ->
                                        val s = market.stocks[o.code]
                                        val statusColor = when (o.status) {
                                            OrderStatus.PENDING -> MiuixTheme.colorScheme.primary
                                            OrderStatus.FILLED -> MiuixTheme.colorScheme.onSurfaceSecondary
                                            OrderStatus.CANCELLED -> MiuixTheme.colorScheme.onSurfaceVariantSummary
                                            OrderStatus.REJECTED -> finance.up
                                        }
                                        StockOrderRecordRowContent(
                                            title = "${o.side.label} · ${s?.name ?: o.code}",
                                            subtitle = "第${o.dayIndex}日 ${o.timeLabel} · ${o.type.label} · 已成${o.filledQty}/${o.quantity}股",
                                            priceText = o.limitPrice.fixed(s?.decimals ?: 2),
                                            statusText = o.status.label,
                                            statusColor = statusColor,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .navTransitionSource(
                                                    route = AppRoute.StockDetail(o.code),
                                                    cornerRadius = 14.dp,
                                                    containerColor = MiuixTheme.colorScheme.surfaceContainer,
                                                    sourceKey = "order_${o.id}",
                                                )
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = remember { SinkFeedback(sinkAmount = 0.985f) },
                                                ) { appState.openDetail(o.code) },
                                            trailing = if (o.status == OrderStatus.PENDING) {
                                                {
                                                    TextButton(
                                                        text = "撤单",
                                                        onClick = { appState.cancelOrder(o.id) },
                                                        colors = ButtonDefaults.textButtonColors(
                                                            color = finance.upSoft,
                                                            textColor = finance.up,
                                                        ),
                                                        minWidth = 54.dp,
                                                        minHeight = 32.dp,
                                                        insideMargin = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                    )
                                                }
                                            } else null,
                                        )
                                        if (idx != shownOrders.lastIndex) {
                                            HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine, modifier = Modifier.padding(vertical = 10.dp))
                                        }
                                    }
                                    if (list.size > 80) {
                                        Text(
                                            "仅展示最近 80 笔委托，共 ${list.size} 笔",
                                            fontSize = 11.sp,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            modifier = Modifier.padding(vertical = 10.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun AccountBriefCard(appState: AppState, modifier: Modifier = Modifier) {
    val trading = appState.trading
    val market = appState.market
    val finance = LocalFinanceColors.current
    val hide = appState.settings.hideAssets

    fun maskMoney(v: Double, plus: Boolean = false): String = if (hide) "****" else formatCny(v, plus)

    AppCard(modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("资金概览", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
                Spacer(Modifier.width(8.dp))
                Text(
                    "今日 ${maskMoney(trading.todayPnlCny(market), plus = true)} (${formatPct(trading.todayPnlPct(market))})",
                    fontSize = 11.sp,
                    color = changeColor(trading.todayPnlCny(market), finance),
                    style = TabularNums,
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = { appState.updateSettings { it.copy(hideAssets = !it.hideAssets) } },
                minWidth = 32.dp,
                minHeight = 32.dp,
            ) {
                Symbol(
                    symbol = if (hide) MiuixIcons.Symbol.Hide else MiuixIcons.Symbol.Show,
                    contentDescription = "切换资产显隐",
                    modifier = Modifier.size(19.dp),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            MetricCell("可用资金", maskMoney(trading.availableCashCny(market)), modifier = Modifier.weight(1f), valueSize = 13)
            MetricCell("冻结资金", maskMoney(trading.frozenBuyCny(market)), modifier = Modifier.weight(1f), valueSize = 13)
            MetricCell("持仓市值", maskMoney(trading.marketValueCny(market)), modifier = Modifier.weight(1f), valueSize = 13)
        }
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                "总资产（含冻结） ${maskMoney(trading.totalEquityCny(market))}",
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                style = TabularNums,
            )
            Text("时段 ${tradingTimeLabel(market.simMinute)}", fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, style = TabularNums)
        }
    }
}

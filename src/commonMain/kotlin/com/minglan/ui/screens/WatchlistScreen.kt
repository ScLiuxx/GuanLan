package com.minglan.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minglan.motion.MingLanMotion
import com.minglan.state.AppState
import com.minglan.state.PickerMode
import com.minglan.theme.LocalFinanceColors
import com.minglan.theme.changeColor
import com.minglan.ui.components.AppCard
import com.minglan.ui.components.EmptyState
import com.minglan.ui.components.FilterChip
import com.minglan.ui.components.MetricCell
import com.minglan.ui.components.StockRow
import com.minglan.ui.components.TagPill
import com.minglan.util.formatPct
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.verticalScrollBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

@OptIn(ExperimentalScrollBarApi::class)
@Composable
fun WatchlistScreen(
    appState: AppState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val market = appState.market
    var sortMode by remember { mutableIntStateOf(0) }
    var descending by remember { mutableStateOf(true) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // 自选数量只在关注列表变化时读取；价格 tick 不驱动页面头部重组
    val watchCount = market.watchlist.size

    // 排序结果在列表内容作用域内读取，价格 tick 仅刷新可见行
    val sortedState = remember(market, sortMode, descending) {
        derivedStateOf {
            val list = market.watchlist.mapNotNull { market.stocks[it] }
            when (sortMode) {
                1 -> if (descending) list.sortedByDescending { it.changePct } else list.sortedBy { it.changePct }
                2 -> if (descending) list.sortedByDescending { it.price } else list.sortedBy { it.price }
                3 -> if (descending) list.sortedByDescending { it.amount * it.fxToCny } else list.sortedBy { it.amount * it.fxToCny }
                else -> list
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
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "header") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("我的自选", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onBackground)
                                Spacer(Modifier.width(10.dp))
                                TagPill(text = "$watchCount 只", color = MiuixTheme.colorScheme.primary)
                            }
                            Text(
                                text = "实时跟踪关注标的 · 点击排序标签切换升序 / 降序",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                                maxLines = 1,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Button(
                            onClick = { appState.pickerMode = PickerMode.MANAGE_WATCHLIST },
                            colors = ButtonDefaults.buttonColorsPrimary(),
                            minHeight = 38.dp,
                            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Symbol(
                                symbol = MiuixIcons.Symbol.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MiuixTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("添加自选", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }

                item(key = "summary") { WatchlistSummaryCard(appState) }

                item(key = "sortbar") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val labels = listOf("默认", "涨跌幅", "最新价", "成交额")
                        labels.forEachIndexed { idx, label ->
                            val activeArrow = if (sortMode == idx && idx != 0) (if (descending) " ↓" else " ↑") else ""
                            FilterChip(
                                label = label + activeArrow,
                                selected = sortMode == idx,
                                fontSize = 12,
                                onClick = {
                                    if (sortMode == idx && idx != 0) descending = !descending else {
                                        sortMode = idx
                                        descending = true
                                    }
                                },
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        FilterChip(
                            label = if (appState.settings.showSparklines) "曲线" else "精简",
                            selected = appState.settings.showSparklines,
                            fontSize = 12,
                            onClick = {
                                appState.updateSettings { it.copy(showSparklines = !it.showSparklines) }
                            },
                        )
                    }
                }

                val sorted = sortedState.value
                if (sorted.isEmpty()) {
                    item(key = "empty") {
                        AppCard {
                            EmptyState(
                                symbol = MiuixIcons.Symbol.Favorites,
                                title = "自选列表空空如也",
                                description = "添加感兴趣的 A股 / 港股 / 美股标的，构建你的专属观察池",
                                actionLabel = "立即添加自选",
                                onAction = { appState.pickerMode = PickerMode.MANAGE_WATCHLIST },
                            )
                        }
                    }
                } else {
                    items(sorted, key = { it.code }, contentType = { "stock_row" }) { stock ->
                        StockRow(
                            stock = stock,
                            appState = appState,
                            showStar = true,
                            modifier = Modifier.animateItem(
                                fadeInSpec = MingLanMotion.Standard,
                                placementSpec = null,
                                fadeOutSpec = MingLanMotion.Snappy,
                            ),
                        )
                    }
                }

                item(key = "bottom_hint") { WatchlistBottomHint(appState) }
            }
        }
    }
}

@Composable
private fun WatchlistSummaryCard(appState: AppState) {
    val market = appState.market
    val finance = LocalFinanceColors.current
    val stocks = remember(market.watchlist.size, market.stocks.size) {
        market.watchlist.mapNotNull { market.stocks[it] }
    }
    val avgPct = if (stocks.isEmpty()) 0.0 else stocks.map { it.changePct }.average()
    val upN = stocks.count { it.changePct > 0.0001 }
    val downN = stocks.count { it.changePct < -0.0001 }
    val best = stocks.maxByOrNull { it.changePct }

    AppCard {
        Row(modifier = Modifier.fillMaxWidth()) {
            MetricCell("自选平均涨跌", formatPct(avgPct), valueColor = changeColor(avgPct, finance), modifier = Modifier.weight(1.1f))
            MetricCell("上涨 / 下跌", "$upN / $downN", modifier = Modifier.weight(0.9f))
            MetricCell(
                label = "领涨自选",
                value = best?.name ?: "--",
                valueColor = changeColor(best?.changePct ?: 0.0, finance),
                align = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier.weight(1.1f),
            )
        }
        if (stocks.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = "星标可移出自选 · 点击行查看详情 · 点击排序标签切换升序 / 降序",
                fontSize = 11.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun WatchlistBottomHint(appState: AppState) {
    val market = appState.market
    Spacer(Modifier.height(4.dp))
    Text(
        if (appState.settings.useRealData && market.realConnected) {
            "行情来自腾讯财经公开接口，交易为本地模拟撮合（非实盘），不构成任何投资建议"
        } else {
            "行情数据由本地多因子随机过程引擎模拟生成，不构成任何投资建议"
        },
        fontSize = 11.sp,
        color = MiuixTheme.colorScheme.onBackgroundVariant,
        modifier = Modifier.fillMaxWidth(),
    )
}

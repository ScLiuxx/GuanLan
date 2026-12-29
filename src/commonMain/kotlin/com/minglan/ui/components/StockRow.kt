package com.minglan.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minglan.model.Stock
import com.minglan.nav.AppRoute
import com.minglan.state.AppState
import com.minglan.theme.LocalFinanceColors
import com.minglan.theme.changeColor
import com.minglan.util.fixed
import com.minglan.util.formatSignedNum
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Down
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.FavoritesFill
import top.yukonga.miuix.kmp.icon.symbol.Up
import top.yukonga.miuix.kmp.nav.transition.navTransitionSource
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun StockRow(
    stock: Stock,
    appState: AppState,
    modifier: Modifier = Modifier,
    showSparkline: Boolean = appState.settings.showSparklines,
    showStar: Boolean = false,
    extraInfo: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val finance = LocalFinanceColors.current
    val watched = appState.market.watchlist.contains(stock.code)
    val openDetail = remember(stock.code) { { appState.openDetail(stock.code) } }

    AppCard(
        modifier = modifier.fillMaxWidth().navTransitionSource(
            route = AppRoute.StockDetail(stock.code),
            cornerRadius = 18.dp,
            containerColor = MiuixTheme.colorScheme.surfaceContainer,
            sourceKey = stock.code,
        ),
        cornerRadius = 18.dp,
        insideMargin = PaddingValues(horizontal = 15.dp, vertical = 12.dp),
        onClick = onClick ?: openDetail,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showStar) {
                IconButton(
                    onClick = { appState.toggleWatch(stock.code) },
                    modifier = Modifier.size(32.dp).padding(end = 4.dp),
                    minWidth = 32.dp,
                    minHeight = 32.dp,
                ) {
                    Symbol(
                        symbol = if (watched) MiuixIcons.Symbol.FavoritesFill else MiuixIcons.Symbol.Favorites,
                        contentDescription = if (watched) "取消自选" else "加入自选",
                        modifier = Modifier.size(19.dp),
                        tint = if (watched) finance.gold else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                Spacer(Modifier.width(6.dp))
            }

            StockRowIdentity(stock = stock, extraInfo = extraInfo, modifier = Modifier.weight(1f))

            if (showSparkline) {
                StockRowSparkline(stock = stock, appState = appState, finance = finance)
            }

            StockRowPrice(stock = stock, finance = finance)

            Spacer(Modifier.width(8.dp))
            StockRowChangePill(stock = stock)
        }
    }
}

/** 左侧静态信息：只读取名称/代码/板块等不随行情 tick 变化的字段，可在行情刷新时跳过重组。 */
@Composable
private fun StockRowIdentity(stock: Stock, extraInfo: String?, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stock.name,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(6.dp))
            MarketTag(stock.market.shortLabel, stock.code)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = extraInfo ?: "${stock.code} · ${stock.sector}",
            fontSize = 11.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TabularNums,
        )
    }
}

@Composable
private fun StockRowSparkline(stock: Stock, appState: AppState, finance: com.minglan.theme.FinanceColors) {
    val realPending = appState.settings.useRealData && appState.market.realConnected && !appState.market.realIntradayLoaded.contains(stock.code)
    val sparkPrices = remember(stock.points, realPending) {
        if (realPending) emptyList() else stock.points.takeLast(45).map { it.price }
    }
    val sparkColor = changeColor(stock.changePct, finance)
    Sparkline(
        prices = sparkPrices,
        color = sparkColor,
        modifier = Modifier
            .width(52.dp)
            .height(26.dp),
    )
    Spacer(Modifier.width(8.dp))
}

@Composable
private fun StockRowPrice(stock: Stock, finance: com.minglan.theme.FinanceColors) {
    val upDownColor = changeColor(stock.changePct, finance)
    Column(
        horizontalAlignment = Alignment.End,
        modifier = Modifier.width(66.dp),
    ) {
        AnimatedNumText(
            text = stock.price.fixed(stock.decimals),
            numericValue = stock.price,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = upDownColor,
            textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth(),
            animate = false,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End,
            modifier = Modifier.padding(top = 2.dp),
        ) {
            if (kotlin.math.abs(stock.changeAmount) > 1e-6) {
                Symbol(
                    symbol = if (stock.changeAmount > 0) MiuixIcons.Symbol.Up else MiuixIcons.Symbol.Down,
                    contentDescription = null,
                    modifier = Modifier.size(9.dp),
                    tint = upDownColor,
                )
                Spacer(Modifier.width(2.dp))
            }
            Text(
                text = formatSignedNum(stock.changeAmount, stock.decimals),
                fontSize = 11.sp,
                color = upDownColor,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.End,
                style = TabularNums,
            )
        }
    }
}

@Composable
private fun StockRowChangePill(stock: Stock) {
    ChangePill(
        changePct = stock.changePct,
        modifier = Modifier.width(68.dp),
        compact = true,
    )
}

@Composable
fun StockOrderRecordRowContent(
    title: String,
    subtitle: String,
    priceText: String,
    statusText: String,
    statusColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text(subtitle, fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TabularNums)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(priceText, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurface, maxLines = 1, style = TabularNums)
            Text(statusText, fontSize = 11.sp, color = statusColor, maxLines = 1, textAlign = TextAlign.End)
        }
        if (trailing != null) {
            Spacer(Modifier.width(6.dp))
            trailing()
        }
    }
}

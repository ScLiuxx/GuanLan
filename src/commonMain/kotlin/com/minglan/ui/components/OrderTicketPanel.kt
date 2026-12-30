package com.minglan.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minglan.model.OrderSide
import com.minglan.model.OrderType
import com.minglan.state.AppState
import com.minglan.theme.LocalFinanceColors
import com.minglan.theme.changeColor
import com.minglan.util.fixed
import com.minglan.util.formatCny
import com.minglan.util.formatPct
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import com.minglan.motion.MingLanMotion
import com.minglan.motion.rememberRustColor
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ArrowRight
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.squircle.rememberSquircleShape
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun OrderTicketPanel(
    appState: AppState,
    initialCode: String,
    initialSide: OrderSide,
    initialPrice: Double?,
    initialType: OrderType,
    prefillSeq: Long,
    onSwitchStock: () -> Unit,
    closeSheetOnSuccess: Boolean = false,
    modifier: Modifier = Modifier,
    onSideChange: (OrderSide) -> Unit = {},
) {
    val finance = LocalFinanceColors.current
    val market = appState.market
    val trading = appState.trading
    val stock = market.stocks[initialCode] ?: market.stocks.values.first()

    var side by remember(initialSide, prefillSeq) { mutableStateOf(initialSide) }
    var type by remember(initialType, prefillSeq) { mutableStateOf(initialType) }
    val priceField = remember(stock.code, initialPrice, prefillSeq) {
        TextFieldState((initialPrice ?: stock.price).fixed(stock.decimals, grouping = false))
    }
    val qtyField = remember(stock.code) { TextFieldState(stock.lotSize.toString()) }
    val priceText = priceField.text.toString()
    val qtyText = qtyField.text.toString()

    val realBook = if (appState.settings.useRealData && market.realConnected) market.realOrderBook[stock.code] else null
    val orderBook = if (realBook != null && (realBook.first.isNotEmpty() || realBook.second.isNotEmpty())) realBook else market.orderBook(stock)
    val bid1 = orderBook.first.firstOrNull()?.price ?: stock.price
    val ask1 = orderBook.second.firstOrNull()?.price ?: stock.price

    // 过滤 NaN / Infinity / 负数等非法输入，避免异常数值绕过校验
    val parsedInput = priceText.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
    val inputPrice = if (type == OrderType.MARKET) stock.price else (parsedInput ?: 0.0)
    val stepBasePrice = parsedInput ?: stock.price
    val checkPrice = if (type == OrderType.MARKET) stock.price * 1.0005 else inputPrice.coerceAtLeast(0.0)
    val qty = qtyText.filter { it.isDigit() }.toIntOrNull() ?: 0

    val maxBuy = trading.maxBuyQuantity(stock, checkPrice, market)
    val sellable = trading.sellableShares(stock.code, market, appState.settings.tPlusOne)
    val pos = trading.positions[stock.code]
    val maxAvail = if (side == OrderSide.BUY) maxBuy else sellable

    val sideColor = if (side == OrderSide.BUY) finance.up else finance.down
    val animatedSideColor = rememberRustColor(sideColor, MingLanMotion.ColorStandardSpec)
    val buyBtnBg = rememberRustColor(if (side == OrderSide.BUY) finance.up else MiuixTheme.colorScheme.secondaryVariant, MingLanMotion.ColorStandardSpec)
    val buyBtnFg = rememberRustColor(if (side == OrderSide.BUY) Color.White else MiuixTheme.colorScheme.onSecondaryVariant, MingLanMotion.ColorStandardSpec)
    val sellBtnBg = rememberRustColor(if (side == OrderSide.SELL) finance.down else MiuixTheme.colorScheme.secondaryVariant, MingLanMotion.ColorStandardSpec)
    val sellBtnFg = rememberRustColor(if (side == OrderSide.SELL) Color.White else MiuixTheme.colorScheme.onSecondaryVariant, MingLanMotion.ColorStandardSpec)

    val amountCny = checkPrice * qty * stock.fxToCny
    val fee = trading.feeBreakdown(stock, side, checkPrice, qty)
    val availCash = trading.availableCashCny(market)

    val warning: String? = when {
        qty <= 0 -> "请输入大于 0 的委托数量"
        side == OrderSide.BUY && qty % stock.lotSize != 0 -> "买入数量须为 ${stock.lotSize} 股的整数倍（当前标的每手 ${stock.lotSize} 股）"
        type == OrderType.LIMIT && (inputPrice <= 0.0) -> "请输入有效的委托价格（不能为空）"
        stock.hasPriceLimit && type == OrderType.LIMIT &&
            (inputPrice < stock.limitDown - 0.0005 || inputPrice > stock.limitUp + 0.0005) ->
            "委托价超出今日涨跌停区间：${stock.limitDown.fixed(stock.decimals)} ~ ${stock.limitUp.fixed(stock.decimals)}"
        side == OrderSide.BUY && amountCny + fee.total > availCash + 0.01 ->
            "可用资金不足：含预估税费共需 ${formatCny(amountCny + fee.total)}，可用 ${formatCny(availCash)}"
        side == OrderSide.SELL && qty > sellable ->
            if (appState.settings.tPlusOne && stock.isAshare && (pos?.todayBought ?: 0) > 0)
                "可卖数量不足：A股 T+1 规则下今日买入的 ${pos?.todayBought ?: 0} 股需下一交易日解冻"
            else "可卖数量不足：当前最大可卖 $sellable 股"
        else -> null
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // 买卖切换按钮
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    side = OrderSide.BUY
                    onSideChange(OrderSide.BUY)
                },
                modifier = Modifier.weight(1f),
                minHeight = 44.dp,
                cornerRadius = 14.dp,
                colors = ButtonDefaults.buttonColors(color = buyBtnBg, contentColor = buyBtnFg),
            ) {
                Text("买入", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = buyBtnFg)
            }
            Button(
                onClick = {
                    side = OrderSide.SELL
                    onSideChange(OrderSide.SELL)
                },
                modifier = Modifier.weight(1f),
                minHeight = 44.dp,
                cornerRadius = 14.dp,
                colors = ButtonDefaults.buttonColors(color = sellBtnBg, contentColor = sellBtnFg),
            ) {
                Text("卖出", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = sellBtnFg)
            }
        }

        Spacer(Modifier.height(12.dp))

        // 标的选取卡
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = rememberSquircleShape(RoundedCornerShape(14.dp)),
            color = MiuixTheme.colorScheme.surfaceVariant,
            onClick = onSwitchStock,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stock.name,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MiuixTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.width(6.dp))
                        MarketTag(stock.market.shortLabel, stock.code)
                    }
                    Spacer(Modifier.height(3.dp))
                    Text("${stock.code} · ${stock.sector} · 每手 ${stock.lotSize} 股", fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TabularNums)
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${stock.currency}${stock.price.fixed(stock.decimals)}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = changeColor(stock.changePct, finance),
                        style = TabularNums,
                    )
                    Text(
                        text = formatPct(stock.changePct),
                        fontSize = 11.sp,
                        color = changeColor(stock.changePct, finance),
                        style = TabularNums,
                    )
                }
                Spacer(Modifier.width(6.dp))
                Symbol(
                    symbol = MiuixIcons.Symbol.ArrowRight,
                    contentDescription = "切换标的",
                    modifier = Modifier.size(18.dp),
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // 市价 / 限价
        TabRow(
            tabs = listOf(OrderType.LIMIT.label, OrderType.MARKET.label),
            selectedTabIndex = if (type == OrderType.LIMIT) 0 else 1,
            onTabSelected = { type = if (it == 0) OrderType.LIMIT else OrderType.MARKET },
        )

        Spacer(Modifier.height(12.dp))

        // 价格输入
        if (type == OrderType.LIMIT) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        val next = ((stepBasePrice - stock.tickSize).coerceAtLeast(stock.tickSize))
                        priceField.setTextAndPlaceCursorAtEnd(next.fixed(stock.decimals, grouping = false))
                    },
                    minWidth = 42.dp,
                    minHeight = 46.dp,
                ) {
                    Text("−", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface, modifier = Modifier.semantics { contentDescription = "委托价下调一档" })
                }
                Spacer(Modifier.width(8.dp))
                TextField(
                    state = priceField,
                    modifier = Modifier.weight(1f),
                    insideMargin = DpSize(14.dp, 12.dp),
                    cornerRadius = 12.dp,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    label = "委托价 (${stock.currency})",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        val next = stepBasePrice + stock.tickSize
                        priceField.setTextAndPlaceCursorAtEnd(next.fixed(stock.decimals, grouping = false))
                    },
                    minWidth = 42.dp,
                    minHeight = 46.dp,
                ) {
                    Text("+", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface, modifier = Modifier.semantics { contentDescription = "委托价上调一档" })
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                val quickPrices = buildList<Pair<String, Double>> {
                    add("最新" to stock.price)
                    if (side == OrderSide.BUY) add("卖一" to ask1) else add("买一" to bid1)
                    if (side == OrderSide.BUY) add("买一" to bid1) else add("卖一" to ask1)
                    if (stock.hasPriceLimit) {
                        add("涨停" to stock.limitUp)
                        add("跌停" to stock.limitDown)
                    }
                }
                // 多个快捷价重合时（如最新价恰等于卖一/买一）只高亮优先级最高的一项，避免双选歧义
                val activeQuickLabel = when {
                    parsedInput == null -> null
                    kotlin.math.abs(inputPrice - ask1) < 1e-6 -> "卖一"
                    kotlin.math.abs(inputPrice - bid1) < 1e-6 -> "买一"
                    kotlin.math.abs(inputPrice - stock.price) < 1e-6 -> "最新"
                    stock.hasPriceLimit && kotlin.math.abs(inputPrice - stock.limitUp) < 1e-6 -> "涨停"
                    stock.hasPriceLimit && kotlin.math.abs(inputPrice - stock.limitDown) < 1e-6 -> "跌停"
                    else -> null
                }
                quickPrices.forEach { (label, p) ->
                    FilterChip(
                        label = label,
                        selected = label == activeQuickLabel,
                        onClick = { priceField.setTextAndPlaceCursorAtEnd(p.fixed(stock.decimals, grouping = false)) },
                        modifier = Modifier.weight(1f),
                        accentColor = animatedSideColor,
                        fontSize = 12,
                    )
                }
            }
        } else {
            Surface(
                shape = rememberSquircleShape(RoundedCornerShape(12.dp)),
                color = MiuixTheme.colorScheme.secondaryVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "市价委托将按当前最新价 ${stock.currency}${stock.price.fixed(stock.decimals)} 立即撮合（模拟盘含约 0.04% 滑点）。",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // 数量输入
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = {
                    val next = ((qty - stock.lotSize).coerceAtLeast(0))
                    qtyField.setTextAndPlaceCursorAtEnd(next.toString())
                },
                minWidth = 42.dp,
                minHeight = 46.dp,
            ) {
                Text("−", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface, modifier = Modifier.semantics { contentDescription = "委托数量减少一手" })
            }
            Spacer(Modifier.width(8.dp))
            TextField(
                state = qtyField,
                modifier = Modifier.weight(1f),
                insideMargin = DpSize(14.dp, 12.dp),
                cornerRadius = 12.dp,
                lineLimits = TextFieldLineLimits.SingleLine,
                label = "数量 (股) · ${stock.lotSize}股/手",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = { qtyField.setTextAndPlaceCursorAtEnd((qty + stock.lotSize).toString()) },
                minWidth = 42.dp,
                minHeight = 46.dp,
            ) {
                Text("+", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MiuixTheme.colorScheme.onSurface, modifier = Modifier.semantics { contentDescription = "委托数量增加一手" })
            }
        }

        Spacer(Modifier.height(8.dp))

        val sliderRatio = if (maxAvail > 0) (qty.toFloat() / maxAvail).coerceIn(0f, 1f) else 0f
        Slider(
            value = sliderRatio,
            onValueChange = { v ->
                val raw = (maxAvail * v).toInt()
                // 卖出清仓时允许包含不足一手的零股，其余按整手向下取整
                val nextQty = if (side == OrderSide.SELL && v >= 0.999f) maxAvail else (raw / stock.lotSize) * stock.lotSize
                qtyField.setTextAndPlaceCursorAtEnd(nextQty.toString())
            },
            modifier = Modifier.fillMaxWidth(),
            colors = SliderDefaults.sliderColors(foregroundColor = animatedSideColor),
        )

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("1/4" to 0.25f, "半仓" to 0.5f, "3/4" to 0.75f, (if (side == OrderSide.BUY) "全仓" else "清仓") to 1.0f).forEach { (label, r) ->
                    val targetQty = if (side == OrderSide.SELL && r >= 1f) maxAvail else (((maxAvail * r).toInt() / stock.lotSize) * stock.lotSize)
                    FilterChip(
                        label = label,
                        selected = qty == targetQty && qty > 0,
                        onClick = { qtyField.setTextAndPlaceCursorAtEnd(targetQty.toString()) },
                        accentColor = sideColor,
                        fontSize = 12,
                    )
                }
            }
            Text(
                text = if (side == OrderSide.BUY) "可买 $maxBuy 股" else "可卖 $sellable 股",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurfaceSecondary,
                style = TabularNums,
            )
        }

        if (side == OrderSide.SELL && appState.settings.tPlusOne && stock.isAshare && (pos?.todayBought ?: 0) > 0) {
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = rememberSquircleShape(RoundedCornerShape(10.dp)),
                color = finance.gold.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Symbol(
                        symbol = MiuixIcons.Symbol.Info,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = finance.gold,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "T+1 交易规则：今日买入 ${pos?.todayBought ?: 0} 股需下一交易日方可卖出",
                        fontSize = 12.sp,
                        color = finance.gold,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // 费用明细摘要
        Surface(
            shape = rememberSquircleShape(RoundedCornerShape(14.dp)),
            color = MiuixTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                SummaryLine("预估成交金额", formatCny(amountCny), MiuixTheme.colorScheme.onSurface)
                Spacer(Modifier.height(6.dp))
                SummaryLine(
                    "预估税费合计",
                    formatCny(fee.total),
                    MiuixTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "佣金 ${formatCny(fee.commission)} · 印花税 ${formatCny(fee.stampDuty)} · 过户费 ${formatCny(fee.transferFee)}" +
                        if (stock.market == com.minglan.model.Market.HK || stock.market == com.minglan.model.Market.US) "（已按汇率折算人民币）" else "",
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    style = TabularNums,
                )
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = MiuixTheme.colorScheme.dividerLine)
                Spacer(Modifier.height(8.dp))
                SummaryLine("可用资金", formatCny(availCash), MiuixTheme.colorScheme.onSurfaceSecondary)
            }
        }

        if (warning != null) {
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = rememberSquircleShape(RoundedCornerShape(10.dp)),
                color = finance.up.copy(alpha = 0.11f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = warning,
                    fontSize = 12.sp,
                    color = finance.up,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Button(
            onClick = {
                if (warning != null) {
                    appState.notify(warning)
                } else {
                    val submitPrice = if (type == OrderType.MARKET) stock.price else inputPrice
                    appState.requestOrder(stock.code, side, type, submitPrice, qty, closeSheetOnSuccess = closeSheetOnSuccess)
                }
            },
            modifier = Modifier.fillMaxWidth(),
            minHeight = 50.dp,
            cornerRadius = 16.dp,
            colors = ButtonDefaults.buttonColors(color = animatedSideColor, contentColor = Color.White),
        ) {
            Text(
                text = "确认${side.label} · ${stock.name}",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
        }

        Text(
            text = if (closeSheetOnSuccess) {
                "模拟盘撮合 · 限价单随行情自动成交，可前往「交易」页查看委托与撤单"
            } else {
                "模拟盘撮合 · 限价单随行情自动成交，可在下方委托列表撤单"
            },
            fontSize = 11.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(top = 8.dp, bottom = 6.dp),
        )
    }
}

@Composable
private fun SummaryLine(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceSecondary)
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = valueColor, style = TabularNums)
    }
}

package com.minglan.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minglan.engine.MarketEngine
import com.minglan.model.Candle
import com.minglan.model.EquityPoint
import com.minglan.model.OrderBookLevel
import com.minglan.model.PricePoint
import com.minglan.model.Stock
import com.minglan.motion.LocalPulsePhase
import com.minglan.motion.MingLanMotion
import com.minglan.motion.rememberRustSpring
import com.minglan.theme.LocalFinanceColors
import com.minglan.theme.changeColor
import com.minglan.util.fixed
import com.minglan.util.formatCompactCn
import com.minglan.util.formatPct
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.squircle.rememberSquircleShape
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.SinkFeedback

private fun minuteToFraction(minuteIndex: Int, domainMax: Float): Float {
    return (minuteIndex.toFloat() / domainMax).coerceIn(0f, 1f)
}

@Composable
fun IntradayChart(
    points: List<PricePoint>,
    prevClose: Double,
    modifier: Modifier = Modifier,
    decimals: Int = 2,
    domainMaxMinute: Float = 241f,
    showLegend: Boolean = true,
    midLabel: String = "11:30/13:00",
    endLabel: String = "15:00",
) {
    val finance = LocalFinanceColors.current
    val textMeasurer = rememberTextMeasurer()
    val labelColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val gridColor = MiuixTheme.colorScheme.dividerLine
    val dashedPrevColor = MiuixTheme.colorScheme.outline
    val lineColor = finance.intradayLine
    val avgColor = finance.gold
    val labelStyle = remember(labelColor) {
        TextStyle(color = labelColor, fontSize = 10.sp)
    }
    val crosshairColor = MiuixTheme.colorScheme.onSurfaceVariantSummary

    var selectedIndex by remember { mutableStateOf<Int?>(null) }
    val reveal = rememberRustSpring(0f)
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        reveal.onRest { revealed = true }
        reveal.animateTo(1f, MingLanMotion.GentleSpec)
    }

    val activePoint = selectedIndex?.let { idx -> points.getOrNull(idx) }

    val currentPoints by rememberUpdatedState(points)
    val legendPoint = activePoint ?: points.lastOrNull()
    val legendPct = legendPoint?.let { if (prevClose == 0.0) 0.0 else (it.price - prevClose) / prevClose * 100.0 } ?: 0.0

    if (showLegend) {
        val legendValueColor = changeColor(legendPct, finance)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(lineColor, RoundedCornerShape(4.dp)),
            )
            Spacer(Modifier.width(4.dp))
            Text(text = "价格", fontSize = 11.sp, color = labelColor, maxLines = 1)
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(avgColor, RoundedCornerShape(4.dp)),
            )
            Spacer(Modifier.width(4.dp))
            Text(text = "均价", fontSize = 11.sp, color = labelColor, maxLines = 1)

            Spacer(Modifier.weight(1f))

            if (legendPoint != null) {
                Text(
                    text = legendPoint.label,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = labelColor,
                    maxLines = 1,
                    softWrap = false,
                    style = TabularNums,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = legendPoint.price.fixed(decimals),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = legendValueColor,
                    maxLines = 1,
                    softWrap = false,
                    style = TabularNums,
                )
                Spacer(Modifier.width(8.dp))
                val pillModifier = if (activePoint != null) {
                    Modifier
                        .background(legendValueColor.copy(alpha = if (finance.isDark) 0.24f else 0.12f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                } else {
                    Modifier
                }
                Text(
                    text = formatPct(legendPct),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = legendValueColor,
                    maxLines = 1,
                    softWrap = false,
                    style = TabularNums,
                    modifier = pillModifier,
                )
            }
        }
    }

    val axisWidthDp = 56.dp
    val chartHeight = if (showLegend) 226.dp else 212.dp
    Box(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight)
                .semantics {
                    contentDescription = "分时走势图，最新价 ${legendPoint?.price?.fixed(decimals) ?: "--"}，涨跌幅 ${formatPct(legendPct)}"
                }
                .pointerInput(domainMaxMinute) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            val plotLeft = 8.dp.toPx()
                            val plotRight = size.width.toFloat() - axisWidthDp.toPx()
                            val pts = currentPoints
                            when (event.type) {
                                PointerEventType.Enter, PointerEventType.Move, PointerEventType.Press -> {
                                    val pos = event.changes.firstOrNull()?.position
                                    if (pos != null && pos.x in plotLeft..plotRight && pts.isNotEmpty()) {
                                        val frac = ((pos.x - plotLeft) / (plotRight - plotLeft).coerceAtLeast(1f)).coerceIn(0f, 1f)
                                        val targetMin = (frac * domainMaxMinute).roundToInt()
                                        val nearest = pts.indices.minByOrNull { abs(pts[it].minuteIndex - targetMin) }
                                        if (nearest != null) selectedIndex = nearest
                                    } else {
                                        selectedIndex = null
                                    }
                                }
                                PointerEventType.Exit, PointerEventType.Release -> selectedIndex = null
                            }
                        }
                    }
                }
                // 静态几何（网格、坐标、路径、文字排版、成交量柱）全部在缓存块内构建：
                // 揭示动画与脉冲只读取绘制阶段状态，逐帧仅重放绘制指令，不再逐帧测量文字或重建 Path。
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val left = 8.dp.toPx()
                    val right = w - axisWidthDp.toPx()
                    val plotW = (right - left).coerceAtLeast(1f)
                    val top = 10.dp.toPx()
                    val priceBottom = h * 0.70f
                    val volTop = h * 0.77f
                    val volBottom = h - 18.dp.toPx()
                    val stroke1 = 1.dp.toPx()

                    val prices = points.map { it.price }
                    val highs = prices.maxOrNull() ?: prevClose
                    val lows = prices.minOrNull() ?: prevClose
                    val dev = max(abs(highs - prevClose), abs(prevClose - lows)).coerceAtLeast(prevClose * 0.0035)
                    val upper = prevClose + dev * 1.12
                    val lower = prevClose - dev * 1.12
                    val span = (upper - lower).coerceAtLeast(0.0001)

                    val xOf: (Int) -> Float = { minute -> left + minuteToFraction(minute, domainMaxMinute) * plotW }
                    val yOf: (Double) -> Float = { price -> (priceBottom - ((price - lower) / span).coerceIn(0.0, 1.0) * (priceBottom - top)).toFloat() }

                    // Horizontal grid lines & right axis labels
                    val gridLines = listOf(1.0, 0.5, 0.0, -0.5, -1.0).map { s ->
                        val p = prevClose + dev * 1.12 * s
                        ChartGridLine(
                            y = yOf(p),
                            color = if (s == 0.0) dashedPrevColor else gridColor,
                            dashed = s == 0.0,
                            layout = textMeasurer.measure(
                                p.fixed(decimals),
                                labelStyle.copy(color = if (s == 0.0) labelColor else changeColor(p - prevClose, finance)),
                            ),
                        )
                    }
                    val gridDash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))

                    // Vertical session lines
                    val vTicks = if (domainMaxMinute > 300f) listOf(0f, 0.2f, 0.4f, 0.6f, 0.8f, 1.0f) else listOf(0f, 0.25f, 0.5f, 0.75f, 1.0f)

                    // Time labels bottom
                    val bottomLabels: List<Pair<Float, String>> = if (domainMaxMinute > 300f) {
                        listOf(0.1f to "前4日", 0.3f to "前3日", 0.5f to "前2日", 0.7f to "昨日", 0.9f to "今日")
                    } else {
                        listOf(0.0f to "09:30", 0.5f to midLabel, 1.0f to endLabel)
                    }
                    val bottomLayouts = bottomLabels.map { (frac, txt) ->
                        val layout = textMeasurer.measure(txt, labelStyle)
                        val x = when (frac) {
                            0f -> left - 2.dp.toPx()
                            1f -> right - layout.size.width + 4.dp.toPx()
                            else -> left + plotW * frac - layout.size.width / 2f
                        }
                        x to layout
                    }

                    val hasPoints = points.isNotEmpty()
                    val maxVol = if (hasPoints) points.maxOf { it.volume }.coerceAtLeast(1.0) else 1.0
                    val barW = (plotW / (domainMaxMinute * 0.55f).coerceAtLeast(20f)).coerceIn(1.5.dp.toPx(), 4.dp.toPx())
                    val volumeBars = if (hasPoints) points.map { p ->
                        val x = xOf(p.minuteIndex)
                        val barH = (p.volume / maxVol * (volBottom - volTop)).toFloat()
                        ChartVolumeBar(
                            color = (if (p.price >= prevClose) finance.up else finance.down).copy(alpha = 0.45f),
                            topLeft = Offset((x - barW / 2f).coerceAtLeast(left), volBottom - barH),
                            size = Size(barW, barH),
                        )
                    } else emptyList()

                    val pricePath = Path()
                    val avgPath = Path()
                    val fillPath = Path()
                    if (hasPoints) {
                        points.forEachIndexed { i, p ->
                            val x = xOf(p.minuteIndex)
                            val y = yOf(p.price)
                            val ya = yOf(p.avg)
                            if (i == 0) {
                                pricePath.moveTo(x, y)
                                avgPath.moveTo(x, ya)
                                fillPath.moveTo(x, priceBottom)
                                fillPath.lineTo(x, y)
                            } else {
                                pricePath.lineTo(x, y)
                                avgPath.lineTo(x, ya)
                                fillPath.lineTo(x, y)
                            }
                        }
                        val lastX = xOf(points.last().minuteIndex)
                        fillPath.lineTo(lastX, priceBottom)
                        fillPath.close()
                    }
                    val fillBrush = Brush.verticalGradient(
                        colors = listOf(lineColor.copy(alpha = 0.22f), lineColor.copy(alpha = 0.01f)),
                        startY = top,
                        endY = priceBottom,
                    )
                    val priceStroke = Stroke(width = 1.8.dp.toPx())
                    val avgStroke = Stroke(width = 1.3.dp.toPx())
                    val crossDash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))

                    val lastPt = points.lastOrNull()
                    val lastPtX = lastPt?.let { xOf(it.minuteIndex) } ?: 0f
                    val lastPtY = lastPt?.let { yOf(it.price) } ?: 0f
                    val tagH = 18.dp.toPx()
                    val tagW = axisWidthDp.toPx() - 4.dp.toPx()
                    val tagY = (lastPtY - tagH / 2f).coerceIn(top - 4.dp.toPx(), priceBottom - tagH + 4.dp.toPx())
                    val tagLayout = lastPt?.let {
                        textMeasurer.measure(
                            it.price.fixed(decimals),
                            labelStyle.copy(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                        )
                    }
                    val tagColor = if (lastPt != null && lastPt.price >= prevClose) finance.up else finance.down

                    val selIdx = selectedIndex
                    val selPoint = if (selIdx != null && selIdx in points.indices) points[selIdx] else null
                    val selX = selPoint?.let { xOf(it.minuteIndex) } ?: 0f
                    val selY = selPoint?.let { yOf(it.price) } ?: 0f

                    onDrawBehind {
                        for (g in gridLines) {
                            drawLine(
                                color = g.color,
                                start = Offset(left, g.y),
                                end = Offset(right, g.y),
                                strokeWidth = stroke1,
                                pathEffect = if (g.dashed) gridDash else null,
                            )
                            drawText(g.layout, topLeft = Offset(right + 6.dp.toPx(), g.y - g.layout.size.height / 2f))
                        }
                        for (v in vTicks) {
                            val x = left + plotW * v
                            drawLine(gridColor, Offset(x, top), Offset(x, volBottom), strokeWidth = stroke1)
                        }
                        for ((x, layout) in bottomLayouts) {
                            drawText(layout, topLeft = Offset(x, h - layout.size.height - 2.dp.toPx()))
                        }
                        if (!hasPoints) return@onDrawBehind

                        val revealValue = reveal.value
                        clipRect(right = left + plotW * revealValue) {
                            for (bar in volumeBars) {
                                drawRect(color = bar.color, topLeft = bar.topLeft, size = bar.size)
                            }
                            drawPath(path = fillPath, brush = fillBrush)
                            drawPath(path = pricePath, color = lineColor, style = priceStroke)
                            if (points.size > 2) {
                                drawPath(path = avgPath, color = avgColor, style = avgStroke)
                            }
                        }

                        if (revealValue > 0.95f && lastPt != null) {
                            drawCircle(color = Color.White, radius = 4.dp.toPx(), center = Offset(lastPtX, lastPtY))
                            drawCircle(color = lineColor, radius = 2.6.dp.toPx(), center = Offset(lastPtX, lastPtY))
                            drawRoundRect(
                                color = tagColor,
                                topLeft = Offset(right + 2.dp.toPx(), tagY),
                                size = Size(tagW, tagH),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                            )
                            if (tagLayout != null) {
                                drawText(
                                    tagLayout,
                                    topLeft = Offset(right + 2.dp.toPx() + (tagW - tagLayout.size.width) / 2f, tagY + (tagH - tagLayout.size.height) / 2f),
                                )
                            }
                        }

                        if (selPoint != null) {
                            drawLine(crosshairColor, Offset(selX, top), Offset(selX, volBottom), strokeWidth = stroke1, pathEffect = crossDash)
                            drawLine(crosshairColor, Offset(left, selY), Offset(right, selY), strokeWidth = stroke1, pathEffect = crossDash)
                            drawCircle(color = lineColor, radius = 4.5.dp.toPx(), center = Offset(selX, selY))
                            drawCircle(color = Color.White, radius = 2.2.dp.toPx(), center = Offset(selX, selY))
                        }
                    }
                },
        )
        // 最新价脉冲光晕独立成一层：读取全局共享脉冲相位，仅重绘 O(1) 的光晕圆
        if (revealed && points.isNotEmpty()) {
            IntradayPulseOverlay(
                points = points,
                prevClose = prevClose,
                domainMaxMinute = domainMaxMinute,
                color = lineColor,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

private data class ChartGridLine(
    val y: Float,
    val color: Color,
    val dashed: Boolean,
    val layout: TextLayoutResult,
)

private data class ChartVolumeBar(
    val color: Color,
    val topLeft: Offset,
    val size: Size,
)

@Composable
private fun IntradayPulseOverlay(
    points: List<PricePoint>,
    prevClose: Double,
    domainMaxMinute: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val phase = LocalPulsePhase.current
    Canvas(modifier = modifier) {
        if (points.isEmpty()) return@Canvas
        val w = size.width
        val h = size.height
        val left = 8.dp.toPx()
        val right = w - 56.dp.toPx()
        val plotW = (right - left).coerceAtLeast(1f)
        val top = 10.dp.toPx()
        val priceBottom = h * 0.70f
        val highs = points.maxOf { it.price }
        val lows = points.minOf { it.price }
        val dev = max(abs(highs - prevClose), abs(prevClose - lows)).coerceAtLeast(prevClose * 0.0035)
        val upper = prevClose + dev * 1.12
        val lower = prevClose - dev * 1.12
        val span = (upper - lower).coerceAtLeast(0.0001)
        val last = points.last()
        val x = left + minuteToFraction(last.minuteIndex, domainMaxMinute) * plotW
        val y = (priceBottom - ((last.price - lower) / span).coerceIn(0.0, 1.0) * (priceBottom - top)).toFloat()
        val p = phase?.value ?: 0f
        drawCircle(
            color = color.copy(alpha = (1f - p) * 0.32f),
            radius = (5f + p * 10f).dp.toPx() / 1.4f,
            center = Offset(x, y),
        )
    }
}

private fun computeMA(values: List<Double>, period: Int): List<Double> {
    val out = ArrayList<Double>(values.size)
    var sum = 0.0
    for (i in values.indices) {
        sum += values[i]
        if (i >= period) sum -= values[i - period]
        out.add(if (i + 1 >= period) sum / period else values[i])
    }
    return out
}

@Composable
fun CandlestickChart(
    candles: List<Candle>,
    modifier: Modifier = Modifier,
    decimals: Int = 2,
    showMA5: Boolean = true,
    showMA10: Boolean = true,
    showMA20: Boolean = true,
    visibleCount: Int = 60,
) {
    val finance = LocalFinanceColors.current
    val textMeasurer = rememberTextMeasurer()
    val labelColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val gridColor = MiuixTheme.colorScheme.dividerLine
    val crosshairColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val labelStyle = remember(labelColor) { TextStyle(color = labelColor, fontSize = 10.sp) }

    val ma5 = remember(candles) { computeMA(candles.map { it.close }, 5) }
    val ma10 = remember(candles) { computeMA(candles.map { it.close }, 10) }
    val ma20 = remember(candles) { computeMA(candles.map { it.close }, 20) }

    val shown = remember(candles, visibleCount) {
        if (candles.size <= visibleCount) candles else candles.takeLast(visibleCount)
    }
    val startOffset = candles.size - shown.size
    val s5 = ma5.drop(startOffset)
    val s10 = ma10.drop(startOffset)
    val s20 = ma20.drop(startOffset)

    var selectedIndex by remember { mutableStateOf<Int?>(null) }
    val currentShown by rememberUpdatedState(shown)
    val activeIdx = selectedIndex?.coerceIn(0, (shown.size - 1).coerceAtLeast(0))
    val refCandle = activeIdx?.let { shown.getOrNull(it) } ?: shown.lastOrNull()

    // 切换日K/周K 时从左到右弹簧展开，由 Rust 动画管线求解，与分时图揭示动效保持一致的 Miuix 物理节奏
    val reveal = rememberRustSpring(0f)
    LaunchedEffect(Unit) {
        reveal.animateTo(1f, MingLanMotion.GentleSpec)
    }

    val axisWidthDp = 58.dp

    if (refCandle != null) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${refCandle.label}  开${refCandle.open.fixed(decimals)}  高${refCandle.high.fixed(decimals)}  低${refCandle.low.fixed(decimals)}  收${refCandle.close.fixed(decimals)}",
                    fontSize = 11.sp,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TabularNums,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val i = (activeIdx ?: shown.lastIndex).coerceIn(0, (s5.size - 1).coerceAtLeast(0))
                fun maTextColor(c: Color): Color = if (finance.isDark) c else Color(c.red * 0.68f, c.green * 0.68f, c.blue * 0.68f, 1f)
                if (showMA5 && s5.isNotEmpty()) {
                    Text("MA5 ${s5[i].fixed(decimals)}", color = maTextColor(finance.ma5), fontSize = 11.sp, fontWeight = FontWeight.Medium, style = TabularNums)
                    Spacer(Modifier.width(10.dp))
                }
                if (showMA10 && s10.isNotEmpty()) {
                    Text("MA10 ${s10[i].fixed(decimals)}", color = maTextColor(finance.ma10), fontSize = 11.sp, fontWeight = FontWeight.Medium, style = TabularNums)
                    Spacer(Modifier.width(10.dp))
                }
                if (showMA20 && s20.isNotEmpty()) {
                    Text("MA20 ${s20[i].fixed(decimals)}", color = maTextColor(finance.ma20), fontSize = 11.sp, fontWeight = FontWeight.Medium, style = TabularNums)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }

    Canvas(
        onDraw = {},
        modifier = modifier
            .fillMaxWidth()
            .height(248.dp)
            .semantics {
                contentDescription = "K线图，共 ${shown.size} 根K线，最新收盘 ${refCandle?.close?.fixed(decimals) ?: "--"}"
            }
            .pointerInput(axisWidthDp) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val left = 6.dp.toPx()
                        val right = size.width.toFloat() - axisWidthDp.toPx()
                        val list = currentShown
                        when (event.type) {
                            PointerEventType.Enter, PointerEventType.Move, PointerEventType.Press -> {
                                val pos = event.changes.firstOrNull()?.position
                                if (pos != null && pos.x in left..right && list.isNotEmpty()) {
                                    val idx = (((pos.x - left) / (right - left)) * list.size).toInt().coerceIn(0, list.lastIndex)
                                    selectedIndex = idx
                                } else {
                                    selectedIndex = null
                                }
                            }
                            PointerEventType.Exit, PointerEventType.Release -> selectedIndex = null
                        }
                    }
                }
            }
            // 几何、文字排版与均线路径全部缓存；揭示动画仅在绘制阶段读取 reveal
            .drawWithCache {
                val w = size.width
                val h = size.height
                val left = 6.dp.toPx()
                val right = w - axisWidthDp.toPx()
                val plotW = (right - left).coerceAtLeast(1f)
                val top = 12.dp.toPx()
                val priceBottom = h * 0.72f
                val volTop = h * 0.79f
                val volBottom = h - 20.dp.toPx()
                val stroke1 = 1.dp.toPx()
                val bodyStroke = Stroke(width = 1.3.dp.toPx())
                val maStroke = Stroke(width = 1.3.dp.toPx())

                val hasData = shown.isNotEmpty()
                val maxPrice = if (hasData) shown.maxOf { it.high } else 0.0
                val minPrice = if (hasData) shown.minOf { it.low } else 0.0
                val margin = ((maxPrice - minPrice) * 0.06).coerceAtLeast(maxPrice * 0.002)
                val hi = maxPrice + margin
                val lo = minPrice - margin
                val span = (hi - lo).coerceAtLeast(0.0001)

                val yOf: (Double) -> Float = { p -> (priceBottom - ((p - lo) / span).coerceIn(0.0, 1.0) * (priceBottom - top)).toFloat() }
                val slot = if (hasData) plotW / shown.size else 0f
                val bodyW = (slot * 0.68f).coerceAtLeast(2.dp.toPx())

                // Grid & price labels
                val gridLines = (0..4).map { i ->
                    val p = lo + span * (i / 4.0)
                    val y = yOf(p)
                    y to textMeasurer.measure(p.fixed(decimals), labelStyle)
                }

                val maxVol = if (hasData) shown.maxOf { it.volume }.coerceAtLeast(1.0) else 1.0
                val bars = if (hasData) shown.mapIndexed { i, c ->
                    val cx = left + slot * (i + 0.5f)
                    val bull = c.close >= c.open
                    val col = if (bull) finance.up else finance.down
                    val vh = (c.volume / maxVol * (volBottom - volTop)).toFloat()
                    val yOpen = yOf(c.open)
                    val yClose = yOf(c.close)
                    CandleBar(
                        cx = cx,
                        highY = yOf(c.high),
                        lowY = yOf(c.low),
                        bodyTop = min(yOpen, yClose),
                        bodyH = (abs(yClose - yOpen)).coerceAtLeast(1.dp.toPx()),
                        volH = vh,
                        color = col,
                        bull = bull,
                    )
                } else emptyList()

                fun maPath(series: List<Double>): Path? {
                    if (series.isEmpty() || !hasData) return null
                    val path = Path()
                    series.forEachIndexed { i, v ->
                        val x = left + slot * (i + 0.5f)
                        val y = yOf(v)
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    return path
                }
                val ma5Path = if (showMA5) maPath(s5) else null
                val ma10Path = if (showMA10) maPath(s10) else null
                val ma20Path = if (showMA20) maPath(s20) else null

                // Time axis labels
                val timeLayouts = if (hasData) {
                    listOf(0, shown.size / 2, shown.lastIndex).distinct().map { idx ->
                        val layout = textMeasurer.measure(shown[idx].label, labelStyle)
                        val cx = left + slot * (idx + 0.5f)
                        val tx = (cx - layout.size.width / 2f).coerceIn(0f, w - layout.size.width)
                        tx to layout
                    }
                } else emptyList()

                val crossDash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
                val actIdx = activeIdx
                val cross = if (hasData && actIdx != null && actIdx in shown.indices) {
                    val c = shown[actIdx]
                    val cx = left + slot * (actIdx + 0.5f)
                    val cy = yOf(c.close)
                    CandleCrosshair(
                        cx = cx,
                        cy = cy,
                        tagLayout = textMeasurer.measure(
                            c.close.fixed(decimals),
                            labelStyle.copy(color = Color.White, fontWeight = FontWeight.SemiBold),
                        ),
                        tagColor = if (c.close >= c.open) finance.up else finance.down,
                    )
                } else null

                onDrawBehind {
                    if (!hasData) return@onDrawBehind
                    for ((y, layout) in gridLines) {
                        drawLine(gridColor, Offset(left, y), Offset(right, y), strokeWidth = stroke1)
                        drawText(layout, topLeft = Offset(right + 6.dp.toPx(), y - layout.size.height / 2f))
                    }

                    clipRect(left = left, top = 0f, right = left + plotW * reveal.value.coerceIn(0f, 1f), bottom = h) {
                        for (b in bars) {
                            // Volume bar
                            drawRect(
                                color = b.color.copy(alpha = 0.55f),
                                topLeft = Offset(b.cx - bodyW / 2f, volBottom - b.volH),
                                size = Size(bodyW, b.volH),
                            )
                            // Wick
                            drawLine(b.color, Offset(b.cx, b.highY), Offset(b.cx, b.lowY), strokeWidth = stroke1)
                            // Body
                            drawRect(
                                color = b.color,
                                topLeft = Offset(b.cx - bodyW / 2f, b.bodyTop),
                                size = Size(bodyW, b.bodyH),
                                style = if (b.bull) bodyStroke else Fill,
                            )
                        }
                        if (ma5Path != null) drawPath(ma5Path, color = finance.ma5, style = maStroke)
                        if (ma10Path != null) drawPath(ma10Path, color = finance.ma10, style = maStroke)
                        if (ma20Path != null) drawPath(ma20Path, color = finance.ma20, style = maStroke)
                    }

                    for ((tx, layout) in timeLayouts) {
                        drawText(layout, topLeft = Offset(tx, h - layout.size.height - 2.dp.toPx()))
                    }

                    if (cross != null) {
                        drawLine(crosshairColor, Offset(cross.cx, top), Offset(cross.cx, volBottom), strokeWidth = stroke1, pathEffect = crossDash)
                        drawLine(crosshairColor, Offset(left, cross.cy), Offset(right, cross.cy), strokeWidth = stroke1, pathEffect = crossDash)
                        val tagH = 18.dp.toPx()
                        val tagW = axisWidthDp.toPx() - 4.dp.toPx()
                        val tagY = (cross.cy - tagH / 2f).coerceIn(top, priceBottom - tagH)
                        drawRoundRect(
                            color = cross.tagColor,
                            topLeft = Offset(right + 2.dp.toPx(), tagY),
                            size = Size(tagW, tagH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                        )
                        drawText(
                            cross.tagLayout,
                            topLeft = Offset(right + 2.dp.toPx() + (tagW - cross.tagLayout.size.width) / 2f, tagY + (tagH - cross.tagLayout.size.height) / 2f),
                        )
                    }
                }
            },
    )
}

private data class CandleBar(
    val cx: Float,
    val highY: Float,
    val lowY: Float,
    val bodyTop: Float,
    val bodyH: Float,
    val volH: Float,
    val color: Color,
    val bull: Boolean,
)

private data class CandleCrosshair(
    val cx: Float,
    val cy: Float,
    val tagLayout: TextLayoutResult,
    val tagColor: Color,
)

@Composable
fun Sparkline(
    prices: List<Double>,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(
        onDraw = {},
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            if (prices.size < 2) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(4f, 5f))
                onDrawBehind {
                    // 数据尚未就绪时绘制一条淡色虚线骨架，保持行高稳定并提示正在同步
                    drawLine(
                        color = color.copy(alpha = 0.22f),
                        start = Offset(w * 0.08f, h * 0.55f),
                        end = Offset(w * 0.92f, h * 0.55f),
                        strokeWidth = 1.4.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = dash,
                    )
                }
            } else {
                val minP = prices.minOrNull() ?: 0.0
                val maxP = prices.maxOrNull() ?: 1.0
                val span = (maxP - minP).coerceAtLeast(0.0001)
                val pad = h * 0.12f
                val usableH = h - pad * 2

                val path = Path()
                val fill = Path()
                prices.forEachIndexed { i, p ->
                    val x = w * i / (prices.lastIndex.toFloat().coerceAtLeast(1f))
                    val y = (h - pad - ((p - minP) / span) * usableH).toFloat()
                    if (i == 0) {
                        path.moveTo(x, y)
                        fill.moveTo(x, h)
                        fill.lineTo(x, y)
                    } else {
                        path.lineTo(x, y)
                        fill.lineTo(x, y)
                    }
                }
                fill.lineTo(w, h)
                fill.close()
                val fillBrush = Brush.verticalGradient(listOf(color.copy(alpha = 0.26f), Color.Transparent))
                val lineStroke = Stroke(width = 1.4.dp.toPx())
                val lastY = (h - pad - (((prices.last() - minP) / span) * usableH)).toFloat()
                onDrawBehind {
                    drawPath(fill, brush = fillBrush)
                    drawPath(path, color = color, style = lineStroke)
                    drawCircle(color = color, radius = 1.8.dp.toPx(), center = Offset(w - 1.8.dp.toPx(), lastY))
                }
            }
        },
    )
}

@Composable
fun EquityCurveChart(
    points: List<EquityPoint>,
    initialCapital: Double,
    modifier: Modifier = Modifier,
    heightDp: Int = 190,
) {
    val finance = LocalFinanceColors.current
    val textMeasurer = rememberTextMeasurer()
    val labelColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val gridColor = MiuixTheme.colorScheme.dividerLine
    val benchmarkColor = MiuixTheme.colorScheme.outline
    val labelStyle = remember(labelColor) { TextStyle(color = labelColor, fontSize = 10.sp) }

    var selectedIndex by remember { mutableStateOf<Int?>(null) }
    val currentPoints by rememberUpdatedState(points)
    val axisWidthDp = 62.dp
    val reveal = rememberRustSpring(0f)
    LaunchedEffect(Unit) {
        if (points.size < 2) {
            reveal.snapTo(1f)
        } else {
            reveal.animateTo(1f, MingLanMotion.GentleSpec)
        }
    }

    val active = selectedIndex?.let { points.getOrNull(it) } ?: points.lastOrNull()
    if (active != null) {
        val retPct = if (initialCapital == 0.0) 0.0 else (active.equity - initialCapital) / initialCapital * 100.0
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(active.label, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, style = TabularNums)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("总资产", fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "${(active.equity / 10000.0).fixed(2)}万",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = changeColor(retPct, finance),
                    style = TabularNums,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatPct(retPct),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = changeColor(retPct, finance),
                    style = TabularNums,
                )
            }
        }
    }

    Canvas(
        onDraw = {},
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .semantics {
                contentDescription = "资产净值曲线，当前总资产 ${(active?.equity ?: 0.0).let { (it / 10000.0).fixed(2) }}万元"
            }
            .pointerInput(axisWidthDp) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val left = 8.dp.toPx()
                        val right = size.width.toFloat() - axisWidthDp.toPx()
                        val pts = currentPoints
                        when (event.type) {
                            PointerEventType.Enter, PointerEventType.Move, PointerEventType.Press -> {
                                val pos = event.changes.firstOrNull()?.position
                                if (pos != null && pos.x in left..right && pts.isNotEmpty()) {
                                    val idx = (((pos.x - left) / (right - left)) * pts.size).toInt().coerceIn(0, pts.lastIndex)
                                    selectedIndex = idx
                                } else {
                                    selectedIndex = null
                                }
                            }
                            PointerEventType.Exit, PointerEventType.Release -> selectedIndex = null
                        }
                    }
                }
            }
            // 曲线几何 / 文字排版缓存，揭示动画仅在绘制阶段读取 reveal
            .drawWithCache {
                val w = size.width
                val h = size.height
                val left = 8.dp.toPx()
                val right = w - axisWidthDp.toPx()
                val plotW = (right - left).coerceAtLeast(1f)
                val top = 12.dp.toPx()
                val bottom = h - 24.dp.toPx()
                val stroke1 = 1.dp.toPx()

                val hasData = points.size >= 2
                val allVals = if (hasData) points.map { it.equity } + points.map { it.benchmark } + listOf(initialCapital) else listOf(initialCapital)
                val maxV = allVals.maxOrNull() ?: initialCapital
                val minV = allVals.minOrNull() ?: initialCapital
                val padVal = ((maxV - minV) * 0.12).coerceAtLeast(initialCapital * 0.003)
                val hi = maxV + padVal
                val lo = minV - padVal
                val span = (hi - lo).coerceAtLeast(1.0)

                val xOf: (Int) -> Float = { i -> left + plotW * i / (points.lastIndex.toFloat().coerceAtLeast(1f)) }
                val yOf: (Double) -> Float = { v -> (bottom - ((v - lo) / span).coerceIn(0.0, 1.0) * (bottom - top)).toFloat() }

                val gridLines = (0..2).map { i ->
                    val v = lo + span * (i / 2.0)
                    val y = yOf(v)
                    y to textMeasurer.measure((v / 10000.0).fixed(1) + "万", labelStyle)
                }
                val initDash = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))

                val equityLine = Path()
                val equityFill = Path()
                val benchLine = Path()
                if (hasData) {
                    points.forEachIndexed { i, p ->
                        val x = xOf(i)
                        val y = yOf(p.equity)
                        val yb = yOf(p.benchmark)
                        if (i == 0) {
                            equityLine.moveTo(x, y)
                            equityFill.moveTo(x, bottom)
                            equityFill.lineTo(x, y)
                            benchLine.moveTo(x, yb)
                        } else {
                            equityLine.lineTo(x, y)
                            equityFill.lineTo(x, y)
                            benchLine.lineTo(x, yb)
                        }
                    }
                    equityFill.lineTo(right, bottom)
                    equityFill.close()
                }

                val curveColor = if (hasData && points.last().equity >= initialCapital) finance.up else finance.down
                val fillBrush = Brush.verticalGradient(
                    listOf(curveColor.copy(alpha = 0.28f), curveColor.copy(alpha = 0.01f)),
                    startY = top,
                    endY = bottom,
                )
                val benchStroke = Stroke(width = 1.3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f)))
                val lineStroke = Stroke(width = 2.dp.toPx())
                val lastY = if (hasData) yOf(points.last().equity) else 0f

                val xLayouts = if (hasData) {
                    listOf(0, points.lastIndex / 2, points.lastIndex).distinct().map { idx ->
                        val layout = textMeasurer.measure(points[idx].label, labelStyle)
                        val tx = (xOf(idx) - layout.size.width / 2f).coerceIn(0f, right - layout.size.width)
                        tx to layout
                    }
                } else emptyList()

                val sel = selectedIndex
                val selX = if (hasData && sel != null && sel in points.indices) xOf(sel) else null
                val selY = if (selX != null) yOf(points[sel!!].equity) else 0f
                val selDash = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))

                onDrawBehind {
                    if (!hasData) return@onDrawBehind
                    for ((y, layout) in gridLines) {
                        drawLine(gridColor, Offset(left, y), Offset(right, y), strokeWidth = stroke1)
                        drawText(layout, topLeft = Offset(right + 4.dp.toPx(), y - layout.size.height / 2f))
                    }

                    // Initial capital line
                    drawLine(
                        color = labelColor.copy(alpha = 0.45f),
                        start = Offset(left, yOf(initialCapital)),
                        end = Offset(right, yOf(initialCapital)),
                        strokeWidth = stroke1,
                        pathEffect = initDash,
                    )

                    clipRect(left = left, top = 0f, right = left + plotW * reveal.value.coerceIn(0f, 1f), bottom = h) {
                        drawPath(equityFill, brush = fillBrush)
                        drawPath(benchLine, color = benchmarkColor, style = benchStroke)
                        drawPath(equityLine, color = curveColor, style = lineStroke)
                        // Last point
                        drawCircle(curveColor, radius = 3.5.dp.toPx(), center = Offset(right, lastY))
                    }

                    // X labels
                    for ((tx, layout) in xLayouts) {
                        drawText(layout, topLeft = Offset(tx, h - layout.size.height - 2.dp.toPx()))
                    }

                    if (selX != null) {
                        drawLine(labelColor, Offset(selX, top), Offset(selX, bottom), strokeWidth = stroke1, pathEffect = selDash)
                        drawCircle(Color.White, radius = 5.dp.toPx(), center = Offset(selX, selY))
                        drawCircle(curveColor, radius = 3.dp.toPx(), center = Offset(selX, selY))
                    }
                }
            },
    )
}

@Composable
fun DepthOrderBook(
    stock: Stock,
    bids: List<OrderBookLevel>,
    asks: List<OrderBookLevel>,
    modifier: Modifier = Modifier,
    isReal: Boolean = false,
    onPriceClick: (Double) -> Unit = {},
) {
    val finance = LocalFinanceColors.current
    val maxVol = (bids + asks).maxOfOrNull { it.volume }?.coerceAtLeast(1) ?: 1
    val cnNums = listOf("一", "二", "三", "四", "五")

    Column(modifier = modifier.fillMaxWidth()) {
        // 卖五 -> 卖一
        val askList = asks.take(5)
        askList.asReversed().forEachIndexed { idx, level ->
            val levelNo = (askList.size - idx).coerceIn(1, 5)
            val label = "卖${cnNums[levelNo - 1]}"
            val barColor = finance.downSoft
            OrderBookRow(
                label = label,
                level = level,
                prevClose = stock.prevClose,
                decimals = stock.decimals,
                ratio = level.volume.toFloat() / maxVol.toFloat(),
                barColor = barColor,
                financeUp = finance.up,
                financeDown = finance.down,
                financeFlat = finance.flat,
                onClick = { onPriceClick(level.price) },
            )
        }

        // 最新价中线
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MiuixTheme.colorScheme.surfaceVariant)
                .padding(vertical = 10.dp, horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stock.price.fixed(stock.decimals),
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = changeColor(stock.changePct, finance),
                style = TabularNums,
            )
            Text(
                text = "${if (stock.changePct >= 0) "↑" else "↓"} ${formatPct(stock.changePct)}",
                fontSize = 12.sp,
                color = changeColor(stock.changePct, finance),
                style = TabularNums,
            )
        }

        // 买一 -> 买五
        bids.take(5).forEachIndexed { idx, level ->
            OrderBookRow(
                label = "买${cnNums.getOrElse(idx) { (idx + 1).toString() }}",
                level = level,
                prevClose = stock.prevClose,
                decimals = stock.decimals,
                ratio = level.volume.toFloat() / maxVol.toFloat(),
                barColor = finance.upSoft,
                financeUp = finance.up,
                financeDown = finance.down,
                financeFlat = finance.flat,
                onClick = { onPriceClick(level.price) },
            )
        }

        Text(
            text = if (isReal) "腾讯真实五档盘口 · 点击档位价格带入交易委托价" else "点击任意档位价格可带入交易委托价 · 五档盘口为模拟挂单深度",
            fontSize = 11.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

@Composable
fun RealAwareOrderBook(
    stock: Stock,
    market: MarketEngine,
    realEnabled: Boolean,
    onPriceClick: (Double) -> Unit = {},
) {
    val finance = LocalFinanceColors.current
    val realActive = realEnabled && market.realConnected
    if (realActive) {
        val realBook = market.realOrderBook[stock.code]
        if (realBook != null && (realBook.first.isNotEmpty() || realBook.second.isNotEmpty())) {
            DepthOrderBook(
                stock = stock,
                bids = realBook.first,
                asks = realBook.second,
                isReal = true,
                onPriceClick = onPriceClick,
            )
        } else {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stock.price.fixed(stock.decimals), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = changeColor(stock.changePct, finance))
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (realBook == null) {
                        "正在同步腾讯五档盘口…"
                    } else {
                        "当前非交易时段或该市场免费接口未推送五档挂单量（A股盘中返回完整五档，港股收盘后五档挂单量为 0）"
                    },
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }
    } else {
        val book = market.orderBook(stock)
        DepthOrderBook(
            stock = stock,
            bids = book.first,
            asks = book.second,
            isReal = false,
            onPriceClick = onPriceClick,
        )
    }
}

@Composable
private fun OrderBookRow(
    label: String,
    level: OrderBookLevel,
    prevClose: Double,
    decimals: Int,
    ratio: Float,
    barColor: Color,
    financeUp: Color,
    financeDown: Color,
    financeFlat: Color,
    onClick: () -> Unit,
) {
    val priceColor = when {
        level.price > prevClose + 1e-6 -> financeUp
        level.price < prevClose - 1e-6 -> financeDown
        else -> financeFlat
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = remember { SinkFeedback(sinkAmount = 0.985f) },
                onClick = onClick,
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxWidth((ratio * 0.72f).coerceIn(0.03f, 0.85f))
                .height(26.dp)
                .background(barColor, RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp)),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = label, fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurfaceSecondary, modifier = Modifier.width(52.dp))
            Text(
                text = level.price.fixed(decimals),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = priceColor,
                modifier = Modifier.weight(1f),
                style = TabularNums,
            )
            Text(
                text = formatCompactCn(level.volume.toDouble(), 1),
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurface,
                modifier = Modifier.width(72.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                style = TabularNums,
            )
        }
    }
}

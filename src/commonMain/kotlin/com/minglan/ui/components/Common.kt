package com.minglan.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minglan.theme.LocalFinanceColors
import com.minglan.theme.changeColor
import com.minglan.theme.changeSoftColor
import com.minglan.theme.isAppInDarkTheme
import com.minglan.util.formatPct
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.GlassMotion
import top.yukonga.miuix.kmp.squircle.rememberSquircleShape
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    insideMargin: PaddingValues = PaddingValues(16.dp),
    color: Color = MiuixTheme.colorScheme.surfaceContainer,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (onClick != null) {
        Card(
            modifier = modifier,
            cornerRadius = cornerRadius,
            insideMargin = insideMargin,
            colors = CardDefaults.defaultColors(color = color, contentColor = MiuixTheme.colorScheme.onSurfaceContainer),
            pressFeedbackType = PressFeedbackType.Sink,
            showIndication = true,
            onClick = onClick,
            content = content,
        )
    } else {
        Card(
            modifier = modifier,
            cornerRadius = cornerRadius,
            insideMargin = insideMargin,
            colors = CardDefaults.defaultColors(color = color, contentColor = MiuixTheme.colorScheme.onSurfaceContainer),
            content = content,
        )
    }
}

val TabularNums: TextStyle = TextStyle(fontFeatureSettings = "tnum")

/**
 * 行情数字滚动过渡文本：涨跌方向感知微位移 + Miuix Folme 弹簧淡入淡出，数字等宽对齐避免跳动。
 */
@Composable
fun AnimatedNumText(
    text: String,
    numericValue: Double,
    color: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight = FontWeight.Bold,
    textAlign: TextAlign? = null,
) {
    AnimatedContent(
        targetState = Pair(text, numericValue),
        modifier = modifier,
        transitionSpec = {
            val goingUp = targetState.second >= initialState.second
            (fadeIn(animationSpec = GlassMotion.springOf(damping = 1f, response = 0.28f)) +
                slideInVertically(animationSpec = GlassMotion.springOf(damping = 1f, response = 0.3f), initialOffsetY = { (it * 0.22f).toInt().let { v -> if (goingUp) v else -v } })) togetherWith
                (fadeOut(animationSpec = GlassMotion.springOf(damping = 1f, response = 0.2f)) +
                    slideOutVertically(animationSpec = GlassMotion.springOf(damping = 1f, response = 0.26f), targetOffsetY = { (-it * 0.2f).toInt().let { v -> if (goingUp) v else -v } }))
        },
        contentAlignment = if (textAlign == TextAlign.End) Alignment.CenterEnd else Alignment.CenterStart,
        label = "numTick",
    ) { (t, _) ->
        Text(
            text = t,
            color = color,
            fontSize = fontSize,
            fontWeight = fontWeight,
            maxLines = 1,
            softWrap = false,
            textAlign = textAlign,
            style = TabularNums,
        )
    }
}

@Composable
fun ChangePill(
    changePct: Double,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    solid: Boolean = false,
) {
    val finance = LocalFinanceColors.current
    val targetFg = if (solid) Color.White else changeColor(changePct, finance)
    val targetBg = if (solid) changeColor(changePct, finance) else changeSoftColor(changePct, finance)
    val fg by animateColorAsState(targetFg, animationSpec = GlassMotion.springOf(damping = 1f, response = 0.3f), label = "pillFg")
    val bg by animateColorAsState(targetBg, animationSpec = GlassMotion.springOf(damping = 1f, response = 0.3f), label = "pillBg")
    Box(
        modifier = modifier
            .clip(rememberSquircleShape(RoundedCornerShape(if (compact) 8.dp else 10.dp)))
            .background(bg)
            .padding(horizontal = if (compact) 5.dp else 10.dp, vertical = if (compact) 3.dp else 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = formatPct(changePct, decimals = 2),
            color = fg,
            fontSize = if (compact) 12.sp else 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            style = TabularNums,
        )
    }
}

@Composable
fun TagPill(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MiuixTheme.colorScheme.primary,
    backgroundColor: Color = color.copy(alpha = if (LocalFinanceColors.current.isDark) 0.18f else 0.1f),
    fontSize: Int = 10,
) {
    val animFg by animateColorAsState(color, animationSpec = GlassMotion.springOf(damping = 1f, response = 0.32f), label = "tagFg")
    val animBg by animateColorAsState(backgroundColor, animationSpec = GlassMotion.springOf(damping = 1f, response = 0.32f), label = "tagBg")
    Box(
        modifier = modifier
            .clip(rememberSquircleShape(RoundedCornerShape(6.dp)))
            .background(animBg)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, color = animFg, fontSize = fontSize.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
    }
}

@Composable
fun MarketTag(stockMarketShort: String, code: String, modifier: Modifier = Modifier) {
    val primary = MiuixTheme.colorScheme.primary
    val label = when {
        code.startsWith("688") -> "科创"
        code.startsWith("300") -> "创业"
        stockMarketShort == "沪" -> "沪A"
        stockMarketShort == "深" -> "深A"
        stockMarketShort == "港" -> "港股"
        stockMarketShort == "美" -> "美股"
        else -> stockMarketShort
    }
    TagPill(text = label, color = primary, modifier = modifier)
}

@Composable
fun LiveStatusDot(
    active: Boolean = true,
    modifier: Modifier = Modifier,
    color: Color = LocalFinanceColors.current.down.takeIf { active } ?: MiuixTheme.colorScheme.outline,
) {
    val activeColor = if (active) LocalFinanceColors.current.down else color
    val transition = rememberInfiniteTransition(label = "liveDot")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (active) 0.35f else 0.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (active) 1100 else 2600),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "liveDotAlpha",
    )
    Box(modifier = modifier.size(8.dp), contentAlignment = Alignment.Center) {
        if (active) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(rememberSquircleShape(RoundedCornerShape(7.dp)))
                    .background(activeColor.copy(alpha = (1f - alpha) * 0.35f)),
            )
        }
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(rememberSquircleShape(RoundedCornerShape(4.dp)))
                .background(activeColor.copy(alpha = alpha)),
        )
    }
}

@Composable
fun MetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MiuixTheme.colorScheme.onSurface,
    align: TextAlign = TextAlign.Start,
    valueSize: Int = 14,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = when (align) {
            TextAlign.Center -> Alignment.CenterHorizontally
            TextAlign.End -> Alignment.End
            else -> Alignment.Start
        },
    ) {
        Text(
            text = label,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        val animatedValueColor by animateColorAsState(valueColor, animationSpec = GlassMotion.springOf(damping = 1f, response = 0.32f), label = "metricColor")
        Text(
            text = value,
            color = animatedValueColor,
            fontSize = valueSize.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = align,
            style = TabularNums,
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = MiuixTheme.colorScheme.onBackground,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 2.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (actionLabel != null && onAction != null) {
            TextButton(
                text = actionLabel,
                onClick = onAction,
                colors = ButtonDefaults.textButtonColors(
                    color = Color.Transparent,
                    textColor = MiuixTheme.colorScheme.primary,
                ),
                minWidth = 0.dp,
                minHeight = 30.dp,
                insideMargin = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
fun FilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = MiuixTheme.colorScheme.primary,
    fontSize: Int = 13,
    soft: Boolean = false,
) {
    val isDark = isAppInDarkTheme()
    val compactChip = fontSize <= 11
    // 浅色模式下柔和胶囊文字降低亮度，保证明黄/浅蓝等均线色也有高可读性对比度
    val readableAccent = if (isDark) {
        accentColor
    } else {
        Color(accentColor.red * 0.66f, accentColor.green * 0.66f, accentColor.blue * 0.66f, 1f)
    }
    val targetBg = when {
        selected && soft -> accentColor.copy(alpha = if (isDark) 0.26f else 0.16f)
        selected -> accentColor
        soft -> accentColor.copy(alpha = if (isDark) 0.12f else 0.08f)
        else -> MiuixTheme.colorScheme.surfaceContainerHigh
    }
    val targetFg = when {
        selected && soft -> readableAccent
        selected -> Color.White
        else -> MiuixTheme.colorScheme.onSurfaceSecondary
    }
    val bg by animateColorAsState(targetBg, animationSpec = GlassMotion.springOf(damping = 0.95f, response = 0.3f), label = "chipBg")
    val fg by animateColorAsState(targetFg, animationSpec = GlassMotion.springOf(damping = 0.95f, response = 0.3f), label = "chipFg")
    Button(
        onClick = onClick,
        modifier = modifier,
        cornerRadius = 10.dp,
        minWidth = 0.dp,
        minHeight = if (compactChip) 28.dp else 32.dp,
        insideMargin = PaddingValues(
            horizontal = if (compactChip) 10.dp else 13.dp,
            vertical = if (compactChip) 4.dp else 6.dp,
        ),
        colors = ButtonDefaults.buttonColors(color = bg, contentColor = fg),
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = fontSize.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun EmptyState(
    symbol: VariableSymbol,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(rememberSquircleShape(RoundedCornerShape(20.dp)))
                .background(MiuixTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Symbol(
                symbol = symbol,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = MiuixTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(text = title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface)
        Spacer(Modifier.height(6.dp))
        Text(
            text = description,
            fontSize = 13.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColorsPrimary(),
                insideMargin = PaddingValues(horizontal = 22.dp, vertical = 9.dp),
            ) {
                Text(actionLabel, fontSize = 14.sp)
            }
        }
    }
}

@Composable
fun SmallActionIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier,
        minWidth = 36.dp,
        minHeight = 36.dp,
        content = content,
    )
}

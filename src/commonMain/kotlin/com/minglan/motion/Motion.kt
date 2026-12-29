package com.minglan.motion

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import top.yukonga.miuix.kmp.glass.GlassMotion

/**
 * 明澜动效中枢：统一复用 Miuix Folme 弹簧规格，避免每次重组 / 每行动画重复分配 SpringSpec。
 * 所有规格保持与 GlassMotion 一致的物理参数，只做实例缓存。
 */
object MingLanMotion {
    /** 极快反馈：用于数值 tick、按下反馈。 */
    val Snappy: SpringSpec<Float> = GlassMotion.springOf(damping = 1f, response = 0.22f)

    /** 标准过渡：用于数字、颜色、轻微位移。 */
    val Standard: SpringSpec<Float> = GlassMotion.springOf(damping = 1f, response = 0.3f)

    /** 舒展过渡：用于图表揭示、进度条、评分环。 */
    val Gentle: SpringSpec<Float> = GlassMotion.springOf(damping = 0.9f, response = 0.55f)

    /** 列表重排：稍带一点回弹的落位。 */
    val Placement: SpringSpec<Float> = GlassMotion.springOf(damping = 0.86f, response = 0.38f)

    /** 占比条 / 进度指示：阻尼更软、响应更缓。 */
    val Gauge: SpringSpec<Float> = GlassMotion.springOf(damping = 0.9f, response = 0.48f)

    /** 位移类动画（列表落位、页面滑入滑出）需要 IntOffset 类型规格。 */
    val OffsetSnappy: SpringSpec<IntOffset> = GlassMotion.springOf(damping = 1f, response = 0.22f)
    val OffsetStandard: SpringSpec<IntOffset> = GlassMotion.springOf(damping = 1f, response = 0.3f)
    val OffsetPlacement: SpringSpec<IntOffset> = GlassMotion.springOf(damping = 0.86f, response = 0.38f)

    val ColorStandard: SpringSpec<Color> = GlassMotion.springOf(damping = 1f, response = 0.3f)
    val ColorGentle: SpringSpec<Color> = GlassMotion.springOf(damping = 0.95f, response = 0.42f)
    val DpStandard: SpringSpec<Dp> = GlassMotion.springOf(damping = 1f, response = 0.3f)
    val SizeStandard: SpringSpec<IntSize> = GlassMotion.springOf(damping = 0.95f, response = 0.38f)
}

/**
 * 全局共享脉冲相位（0..1，周期 1500ms 线性循环）。
 * 替代每个状态点 / 每张分时图各自创建 rememberInfiniteTransition：
 * 整棵 UI 树只保留一个无限动画时钟，消费方在 draw 阶段读取相位，只触发重绘不触发重组。
 */
val LocalPulsePhase = compositionLocalOf<State<Float>?> { null }

@Composable
fun PulseClockProvider(content: @Composable () -> Unit) {
    val transition = rememberInfiniteTransition(label = "pulseClock")
    val phase = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulsePhase",
    )
    CompositionLocalProvider(LocalPulsePhase provides phase, content = content)
}

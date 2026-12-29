package com.minglan.motion

import androidx.compose.animation.core.SpringSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.flow.first
import top.yukonga.miuix.kmp.glass.GlassMotion

/**
 * 明澜动效规格中心。
 *
 * 逐帧动画（数字 tick、颜色过渡、图表揭示、评分环、进度条、呼吸点、光晕、极光漂移）
 * 全部交由 Rust 动画管线（rust/minglan-motion）求解：
 * - [SpringParams]：Rust 侧阻尼比 / 响应时间，与 Miuix Folme `GlassMotion.springOf` 参数一一对应；
 * - [SpringSpec]：仅保留给 Compose 框架级结构动画（AnimatedContent / animateItem / animateContentSize），
 *   这类过渡依赖 Compose 内部布局与子组合机制，无法也不需要在 Rust 侧重写。
 */
object MingLanMotion {
    /** Rust 弹簧参数：damping = 阻尼比 ζ，response = 响应时间（秒）。 */
    data class SpringParams(val damping: Float, val response: Float)

    val SnappySpec = SpringParams(1f, 0.22f)
    val StandardSpec = SpringParams(1f, 0.3f)
    val GentleSpec = SpringParams(0.9f, 0.55f)
    val PlacementSpec = SpringParams(0.86f, 0.38f)
    val GaugeSpec = SpringParams(0.9f, 0.48f)
    val ColorStandardSpec = SpringParams(1f, 0.3f)
    val ColorGentleSpec = SpringParams(0.95f, 0.42f)

    /** 框架级过渡规格（与 Miuix GlassMotion 同源）。 */
    val Snappy: SpringSpec<Float> = GlassMotion.springOf(damping = 1f, response = 0.22f)
    val Standard: SpringSpec<Float> = GlassMotion.springOf(damping = 1f, response = 0.3f)
    val Gentle: SpringSpec<Float> = GlassMotion.springOf(damping = 0.9f, response = 0.55f)
    val Placement: SpringSpec<Float> = GlassMotion.springOf(damping = 0.86f, response = 0.38f)
    val Gauge: SpringSpec<Float> = GlassMotion.springOf(damping = 0.9f, response = 0.48f)
    val OffsetSnappy: SpringSpec<IntOffset> = GlassMotion.springOf(damping = 1f, response = 0.22f)
    val OffsetStandard: SpringSpec<IntOffset> = GlassMotion.springOf(damping = 1f, response = 0.3f)
    val OffsetPlacement: SpringSpec<IntOffset> = GlassMotion.springOf(damping = 0.86f, response = 0.38f)
    val ColorStandard: SpringSpec<Color> = GlassMotion.springOf(damping = 1f, response = 0.3f)
    val ColorGentle: SpringSpec<Color> = GlassMotion.springOf(damping = 0.95f, response = 0.42f)
    val SizeStandard: SpringSpec<IntSize> = GlassMotion.springOf(damping = 0.95f, response = 0.38f)
}

/** Rust 引擎槽位分配器（与 rust/minglan-motion 的 MAX_SLOTS = 512 对应）。 */
internal object MotionSlots {
    private const val CAPACITY = 512
    private val used = BooleanArray(CAPACITY)
    private var cursor = 0

    fun alloc(): Int {
        for (i in 0 until CAPACITY) {
            val slot = (cursor + i) % CAPACITY
            if (!used[slot]) {
                used[slot] = true
                cursor = (slot + 1) % CAPACITY
                return slot
            }
        }
        return 0
    }

    fun release(slot: Int) {
        if (slot in 0 until CAPACITY) used[slot] = false
    }
}

/** 由帧循环统一同步的引擎条目。 */
internal interface EngineSynced {
    /** 从 Rust 引擎读取最新值写入 Compose 状态；返回 true 表示仍在运动、下一帧继续同步。 */
    fun syncFromEngine(): Boolean
}

/** 活跃弹簧登记表：只有正在运动的条目才会被帧循环读取，静止后自动移出。 */
internal object SpringClock {
    private val active = ArrayList<EngineSynced>(64)
    private val activeCountState = mutableIntStateOf(0)

    /** 快照状态：帧循环按需启动，静止时彻底停止 requestAnimationFrame，避免空转渲染。 */
    val activeCount: Int get() = activeCountState.intValue

    private fun publishCount() {
        activeCountState.intValue = active.size
    }

    fun register(item: EngineSynced) {
        var exists = false
        for (i in 0 until active.size) {
            if (active[i] === item) {
                exists = true
                break
            }
        }
        if (!exists) {
            active.add(item)
            publishCount()
        }
    }

    fun unregister(item: EngineSynced) {
        var i = 0
        var removed = false
        while (i < active.size) {
            if (active[i] === item) {
                active[i] = active[active.lastIndex]
                active.removeAt(active.lastIndex)
                removed = true
            } else {
                i++
            }
        }
        if (removed) publishCount()
    }

    fun syncAll() {
        var i = 0
        var changed = false
        while (i < active.size) {
            val item = active[i]
            if (item.syncFromEngine()) {
                i++
            } else {
                active[i] = active[active.lastIndex]
                active.removeAt(active.lastIndex)
                changed = true
            }
        }
        if (changed) publishCount()
    }
}

/**
 * Rust 弹簧句柄：物理求解在 Rust 侧完成，[value] 是镜像到 Compose 的快照状态。
 * 在 `graphicsLayer` / 绘制块中读取 [value] 只会触发重绘，不会触发重组。
 */
@Stable
class RustSpring internal constructor(val slot: Int, initial: Float) : EngineSynced {
    private val state = mutableFloatStateOf(initial)
    private var onRest: (() -> Unit)? = null

    val value: Float get() = state.floatValue
    val isActive: Boolean get() = NativeMotion.springActive(slot)

    fun snapTo(value: Float) {
        NativeMotion.snapSpring(slot, value.toDouble())
        state.floatValue = value
        SpringClock.unregister(this)
    }

    fun animateTo(target: Float, spec: MingLanMotion.SpringParams = MingLanMotion.StandardSpec) {
        NativeMotion.setSpring(slot, target.toDouble(), spec.damping.toDouble(), spec.response.toDouble())
        SpringClock.register(this)
    }

    /** 弹簧静止（或立即静止）后回调，在帧循环线程触发，可安全写入 Compose 状态。 */
    fun onRest(callback: () -> Unit) {
        if (isActive) onRest = callback else callback()
    }

    override fun syncFromEngine(): Boolean {
        state.floatValue = NativeMotion.springValue(slot).toFloat()
        val stillActive = NativeMotion.springActive(slot)
        if (!stillActive) {
            val cb = onRest
            onRest = null
            cb?.invoke()
        }
        return stillActive
    }
}

@Composable
fun rememberRustSpring(initial: Float = 0f): RustSpring {
    val spring = remember {
        val slot = MotionSlots.alloc()
        RustSpring(slot, initial).also { NativeMotion.snapSpring(slot, initial.toDouble()) }
    }
    DisposableEffect(spring) {
        onDispose {
            NativeMotion.stopSpring(spring.slot)
            SpringClock.unregister(spring)
            MotionSlots.release(spring.slot)
        }
    }
    return spring
}

/**
 * Rust 弹簧驱动的 Float 过渡：返回 [RustSpring] 而不是直接返回 Float，
 * 让调用方在 `graphicsLayer` / `Canvas` 绘制阶段读取 `.value`，避免每帧重组。
 */
@Composable
fun rememberRustAnimatedSpring(
    target: Float,
    spec: MingLanMotion.SpringParams = MingLanMotion.StandardSpec,
): RustSpring {
    val spring = rememberRustSpring(target)
    val lastTarget = remember { floatArrayOf(target) }
    SideEffect {
        if (lastTarget[0] != target) {
            lastTarget[0] = target
            spring.animateTo(target, spec)
        }
    }
    return spring
}

/** Rust 弹簧驱动的颜色过渡（替代 animateColorAsState）：0→1 进度插值起止颜色。 */
@Stable
class RustColorState internal constructor(initial: Color) : EngineSynced {
    private val state = mutableStateOf(initial)
    private var from: Color = initial
    private var to: Color = initial

    /** 首次发生颜色变化时才申请 Rust 槽位，静态标签/行情的涨跌色不占用 512 槽位池。 */
    internal var slot: Int = -1
        private set

    val value: Color get() = state.value

    fun animateTo(target: Color, spec: MingLanMotion.SpringParams) {
        if (target == to) return
        from = state.value
        to = target
        if (slot < 0) slot = MotionSlots.alloc()
        NativeMotion.snapSpring(slot, 0.0)
        NativeMotion.setSpring(slot, 1.0, spec.damping.toDouble(), spec.response.toDouble())
        SpringClock.register(this)
    }

    internal fun releaseSlot() {
        slot = -1
    }

    override fun syncFromEngine(): Boolean {
        val s = slot
        if (s < 0) return false
        val p = NativeMotion.springValue(s).toFloat().coerceIn(0f, 1f)
        state.value = lerp(from, to, p)
        return NativeMotion.springActive(s)
    }
}

@Composable
fun rememberRustColor(
    target: Color,
    spec: MingLanMotion.SpringParams = MingLanMotion.ColorStandardSpec,
): Color {
    val colorState = remember { RustColorState(target) }
    DisposableEffect(colorState) {
        onDispose {
            val s = colorState.slot
            if (s >= 0) {
                NativeMotion.stopSpring(s)
                SpringClock.unregister(colorState)
                MotionSlots.release(s)
                colorState.releaseSlot()
            }
        }
    }
    val lastTarget = remember { mutableStateOf(target) }
    SideEffect {
        if (lastTarget.value != target) {
            lastTarget.value = target
            colorState.animateTo(target, spec)
        }
    }
    return colorState.value
}

/**
 * 全局共享脉冲相位（0..1 线性循环，周期 1500ms），由 Rust 引擎时钟产生。
 * 状态点在绘制阶段读取，只触发重绘不触发重组。
 */
val LocalPulsePhase = compositionLocalOf<State<Float>?> { null }

/** 实时状态点呼吸透明度（1.0 ↔ 0.35），由 Rust 引擎计算。 */
val LocalBreathAlpha = compositionLocalOf<State<Float>?> { null }

/** 极光背景环境帧（约 25fps 递增），绘制阶段读取以驱动 Rust 极光场坐标。 */
val LocalAuroraFrame = compositionLocalOf<State<Float>?> { null }

/**
 * 全局唯一的动画帧循环（按需启动）：
 * - 有 Rust 弹簧在运动时才进入 `withFrameNanos` 逐帧求解；
 * - 全部弹簧静止后立即退出循环，不再请求浏览器/合成器帧，页面空闲时零空转渲染；
 * - 运动期间顺带以 30fps 镜像脉冲 / 呼吸效果信号，兼顾状态点与图表光晕的顺滑度。
 * 全项目不再存在任何 `rememberInfiniteTransition` / `Animatable` 协程。
 */
@Composable
fun PulseClockProvider(content: @Composable () -> Unit) {
    val pulse = remember { mutableFloatStateOf(0f) }
    val breath = remember { mutableFloatStateOf(1f) }
    val aurora = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            snapshotFlow { SpringClock.activeCount }.first { it > 0 }
            var lastFrameNs = 0L
            var lastPulseNs = 0L
            while (SpringClock.activeCount > 0) {
                withFrameNanos { now ->
                    // 允许最大 100ms 步长：低帧率设备上动画仍按真实时间收敛，不会因步长钳制而变成慢动作
                    val dtMs = if (lastFrameNs == 0L) {
                        0.0
                    } else {
                        ((now - lastFrameNs) / 1_000_000.0).coerceIn(0.0, 100.0)
                    }
                    lastFrameNs = now
                    NativeMotion.tick(dtMs)
                    SpringClock.syncAll()
                    if (lastPulseNs == 0L || now - lastPulseNs >= 33_000_000L) {
                        lastPulseNs = now
                        pulse.floatValue = NativeMotion.pulse().toFloat()
                        breath.floatValue = NativeMotion.breathAlpha().toFloat()
                    }
                }
            }
            // 静止后把呼吸/脉冲归位到稳定值，之后不再产生任何帧请求
            pulse.floatValue = 0f
            breath.floatValue = 1f
        }
    }
    CompositionLocalProvider(
        LocalPulsePhase provides pulse,
        LocalBreathAlpha provides breath,
        LocalAuroraFrame provides aurora,
        content = content,
    )
}

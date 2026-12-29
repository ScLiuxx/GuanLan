package com.minglan.motion

/**
 * Rust 动画管线（rust/minglan-motion）的平台桥接。
 * - Web：实例化内嵌的 wasm32 模块并调用 `ml_*` 导出函数；
 * - Android：加载 `libminglan_motion.so` 并通过 JNI 调用同名函数。
 * 两端运行完全相同的 no_std 弹簧物理与效果公式。
 */
internal expect object NativeMotion {
    fun reset()
    fun tick(dtMs: Double): Int
    fun setSpring(slot: Int, target: Double, damping: Double, response: Double)
    fun snapSpring(slot: Int, value: Double)
    fun stopSpring(slot: Int)
    fun springValue(slot: Int): Double
    fun springActive(slot: Int): Boolean
    fun activeCount(): Int
    fun pulse(): Double
    fun breathAlpha(): Double
    fun auroraX(blob: Int): Double
    fun auroraY(blob: Int): Double
    fun clockMs(): Double
    fun version(): Int
}

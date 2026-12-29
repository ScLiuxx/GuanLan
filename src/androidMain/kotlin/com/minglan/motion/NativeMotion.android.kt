package com.minglan.motion

actual object NativeMotion {
    private val loaded: Boolean = runCatching { System.loadLibrary("minglan_motion") }.isSuccess

    private external fun nativeReset()
    private external fun nativeTick(dtMs: Double): Int
    private external fun nativeSetSpring(slot: Int, target: Double, damping: Double, response: Double)
    private external fun nativeSnapSpring(slot: Int, value: Double)
    private external fun nativeStopSpring(slot: Int)
    private external fun nativeSpringValue(slot: Int): Double
    private external fun nativeSpringActive(slot: Int): Boolean
    private external fun nativeActiveCount(): Int
    private external fun nativePulse(): Double
    private external fun nativeBreathAlpha(): Double
    private external fun nativeAuroraX(blob: Int): Double
    private external fun nativeAuroraY(blob: Int): Double
    private external fun nativeClockMs(): Double
    private external fun nativeVersion(): Int

    actual fun reset() {
        if (loaded) nativeReset()
    }

    actual fun tick(dtMs: Double): Int = if (loaded) nativeTick(dtMs) else 0

    actual fun setSpring(slot: Int, target: Double, damping: Double, response: Double) {
        if (loaded) nativeSetSpring(slot, target, damping, response)
    }

    actual fun snapSpring(slot: Int, value: Double) {
        if (loaded) nativeSnapSpring(slot, value)
    }

    actual fun stopSpring(slot: Int) {
        if (loaded) nativeStopSpring(slot)
    }

    actual fun springValue(slot: Int): Double = if (loaded) nativeSpringValue(slot) else 0.0

    actual fun springActive(slot: Int): Boolean = loaded && nativeSpringActive(slot)

    actual fun activeCount(): Int = if (loaded) nativeActiveCount() else 0

    actual fun pulse(): Double = if (loaded) nativePulse() else 0.0

    actual fun breathAlpha(): Double = if (loaded) nativeBreathAlpha() else 1.0

    actual fun auroraX(blob: Int): Double = if (loaded) nativeAuroraX(blob) else 0.15

    actual fun auroraY(blob: Int): Double = if (loaded) nativeAuroraY(blob) else 0.12

    actual fun clockMs(): Double = if (loaded) nativeClockMs() else 0.0

    actual fun version(): Int = if (loaded) nativeVersion() else 0
}

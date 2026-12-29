package com.minglan.motion

private var wasmReady = false

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun(
    """
    (b64) => {
        try {
            const bin = atob(b64);
            const bytes = new Uint8Array(bin.length);
            for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
            const mod = new WebAssembly.Module(bytes);
            const inst = new WebAssembly.Instance(mod, {});
            globalThis.__minglanMotion = inst.exports;
            return true;
        } catch (e) {
            globalThis.__minglanMotionError = String(e);
            return false;
        }
    }
    """
)
private external fun initWasmJs(b64: String): Boolean

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("""() => { const m = globalThis.__minglanMotion; if (!m) return 0; m.ml_reset(); return 1; }""")
private external fun resetJs(): Int

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("""(dt) => { const m = globalThis.__minglanMotion; return m ? m.ml_tick(dt) : 0; }""")
private external fun tickJs(dt: Double): Int

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("""(slot, target, damping, response) => { const m = globalThis.__minglanMotion; if (m) m.ml_set_spring(slot, target, damping, response); }""")
private external fun setSpringJs(slot: Int, target: Double, damping: Double, response: Double)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("""(slot, value) => { const m = globalThis.__minglanMotion; if (m) m.ml_snap_spring(slot, value); }""")
private external fun snapSpringJs(slot: Int, value: Double)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("""(slot) => { const m = globalThis.__minglanMotion; if (m) m.ml_stop_spring(slot); }""")
private external fun stopSpringJs(slot: Int)

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("""(slot) => { const m = globalThis.__minglanMotion; return m ? m.ml_spring_value(slot) : 0; }""")
private external fun springValueJs(slot: Int): Double

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("""(slot) => { const m = globalThis.__minglanMotion; return m ? m.ml_spring_active(slot) !== 0 : false; }""")
private external fun springActiveJs(slot: Int): Boolean

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("""() => { const m = globalThis.__minglanMotion; return m ? m.ml_active_count() : 0; }""")
private external fun activeCountJs(): Int

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("""() => { const m = globalThis.__minglanMotion; return m ? m.ml_pulse() : 0; }""")
private external fun pulseJs(): Double

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("""() => { const m = globalThis.__minglanMotion; return m ? m.ml_breath_alpha() : 1; }""")
private external fun breathAlphaJs(): Double

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("""(blob) => { const m = globalThis.__minglanMotion; return m ? m.ml_aurora_x(blob) : 0.15; }""")
private external fun auroraXJs(blob: Int): Double

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("""(blob) => { const m = globalThis.__minglanMotion; return m ? m.ml_aurora_y(blob) : 0.12; }""")
private external fun auroraYJs(blob: Int): Double

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("""() => { const m = globalThis.__minglanMotion; return m ? m.ml_clock_ms() : 0; }""")
private external fun clockMsJs(): Double

@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("""() => { const m = globalThis.__minglanMotion; return m ? m.ml_version() : 0; }""")
private external fun versionJs(): Int

private fun ensureWasm(): Boolean {
    if (!wasmReady) {
        wasmReady = runCatching { initWasmJs(MOTION_WASM_BASE64) }.getOrDefault(false)
    }
    return wasmReady
}

actual object NativeMotion {
    actual fun reset() {
        if (ensureWasm()) resetJs()
    }

    actual fun tick(dtMs: Double): Int = if (ensureWasm()) tickJs(dtMs) else 0

    actual fun setSpring(slot: Int, target: Double, damping: Double, response: Double) {
        if (ensureWasm()) setSpringJs(slot, target, damping, response)
    }

    actual fun snapSpring(slot: Int, value: Double) {
        if (ensureWasm()) snapSpringJs(slot, value)
    }

    actual fun stopSpring(slot: Int) {
        if (ensureWasm()) stopSpringJs(slot)
    }

    actual fun springValue(slot: Int): Double = if (ensureWasm()) springValueJs(slot) else 0.0

    actual fun springActive(slot: Int): Boolean = ensureWasm() && springActiveJs(slot)

    actual fun activeCount(): Int = if (ensureWasm()) activeCountJs() else 0

    actual fun pulse(): Double = if (ensureWasm()) pulseJs() else 0.0

    actual fun breathAlpha(): Double = if (ensureWasm()) breathAlphaJs() else 1.0

    actual fun auroraX(blob: Int): Double = if (ensureWasm()) auroraXJs(blob) else 0.15

    actual fun auroraY(blob: Int): Double = if (ensureWasm()) auroraYJs(blob) else 0.12

    actual fun clockMs(): Double = if (ensureWasm()) clockMsJs() else 0.0

    actual fun version(): Int = if (ensureWasm()) versionJs() else 0
}

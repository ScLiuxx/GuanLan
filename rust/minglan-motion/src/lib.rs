//! 明澜智投 Rust 动画管线。
//!
//! - 编译目标：`wasm32-unknown-unknown`（Web 端，经 Kotlin/Wasm JS 互操作加载内嵌 wasm）
//!   与 `aarch64-linux-android` / `x86_64-linux-android`（Android 端，经 JNI 调用）。
//! - 全部 `no_std`、零第三方依赖：两端运行完全相同的弹簧物理与效果公式。
//! - 通过 C ABI (`ml_*`) 暴露给 wasm；Android 额外导出 `Java_com_minglan_motion_NativeMotion_*` JNI 垫片。

#![cfg_attr(not(any(test, feature = "std")), no_std)]

#[cfg(any(test, feature = "std"))]
extern crate std;

mod engine;
mod math;
mod spring;

use core::cell::UnsafeCell;
use engine::{Engine, MAX_SLOTS, VERSION};

#[cfg(not(any(test, feature = "std")))]
#[panic_handler]
fn panic(_info: &core::panic::PanicInfo) -> ! {
    loop {}
}

struct EngineCell(UnsafeCell<Engine>);
// 引擎只由 UI 主线程（Compose 帧循环）访问：Web 为单线程，Android 为 JNI 主线程调用。
unsafe impl Sync for EngineCell {}
static ENGINE: EngineCell = EngineCell(UnsafeCell::new(Engine::new()));

#[inline]
fn engine() -> &'static mut Engine {
    unsafe { &mut *ENGINE.0.get() }
}

#[inline]
fn valid(slot: i32) -> bool {
    slot >= 0 && (slot as usize) < MAX_SLOTS
}

// ============================================================================
// C ABI（wasm 导出）
// ============================================================================

#[no_mangle]
pub extern "C" fn ml_reset() {
    engine().reset();
}

#[no_mangle]
pub extern "C" fn ml_tick(dt_ms: f64) -> i32 {
    engine().tick(dt_ms)
}

#[no_mangle]
pub extern "C" fn ml_set_spring(slot: i32, target: f64, damping: f64, response: f64) {
    if valid(slot) {
        engine().slots[slot as usize].animate_to(target as f32, damping as f32, response as f32);
    }
}

#[no_mangle]
pub extern "C" fn ml_snap_spring(slot: i32, value: f64) {
    if valid(slot) {
        engine().slots[slot as usize].snap(value as f32);
    }
}

#[no_mangle]
pub extern "C" fn ml_stop_spring(slot: i32) {
    if valid(slot) {
        engine().slots[slot as usize].active = false;
    }
}

#[no_mangle]
pub extern "C" fn ml_spring_value(slot: i32) -> f64 {
    if valid(slot) {
        engine().slots[slot as usize].value as f64
    } else {
        0.0
    }
}

#[no_mangle]
pub extern "C" fn ml_spring_active(slot: i32) -> i32 {
    if valid(slot) && engine().slots[slot as usize].active {
        1
    } else {
        0
    }
}

#[no_mangle]
pub extern "C" fn ml_active_count() -> i32 {
    engine().active_count
}

#[no_mangle]
pub extern "C" fn ml_pulse() -> f64 {
    engine().pulse() as f64
}

#[no_mangle]
pub extern "C" fn ml_breath_alpha() -> f64 {
    engine().breath_alpha() as f64
}

#[no_mangle]
pub extern "C" fn ml_aurora_x(blob: i32) -> f64 {
    engine().aurora_x(blob) as f64
}

#[no_mangle]
pub extern "C" fn ml_aurora_y(blob: i32) -> f64 {
    engine().aurora_y(blob) as f64
}

#[no_mangle]
pub extern "C" fn ml_clock_ms() -> f64 {
    engine().time_ms
}

#[no_mangle]
pub extern "C" fn ml_version() -> i32 {
    VERSION
}

#[no_mangle]
pub extern "C" fn ml_capacity() -> i32 {
    MAX_SLOTS as i32
}

// ============================================================================
// Android JNI 垫片：com.minglan.motion.NativeMotion
// ============================================================================

#[cfg(target_os = "android")]
mod jni {
    use core::ffi::c_void;

    #[no_mangle]
    pub extern "system" fn Java_com_minglan_motion_NativeMotion_nativeReset(_env: *mut c_void, _this: *mut c_void) {
        crate::ml_reset();
    }

    #[no_mangle]
    pub extern "system" fn Java_com_minglan_motion_NativeMotion_nativeTick(_env: *mut c_void, _this: *mut c_void, dt_ms: f64) -> i32 {
        crate::ml_tick(dt_ms)
    }

    #[no_mangle]
    pub extern "system" fn Java_com_minglan_motion_NativeMotion_nativeSetSpring(
        _env: *mut c_void,
        _this: *mut c_void,
        slot: i32,
        target: f64,
        damping: f64,
        response: f64,
    ) {
        crate::ml_set_spring(slot, target, damping, response);
    }

    #[no_mangle]
    pub extern "system" fn Java_com_minglan_motion_NativeMotion_nativeSnapSpring(_env: *mut c_void, _this: *mut c_void, slot: i32, value: f64) {
        crate::ml_snap_spring(slot, value);
    }

    #[no_mangle]
    pub extern "system" fn Java_com_minglan_motion_NativeMotion_nativeStopSpring(_env: *mut c_void, _this: *mut c_void, slot: i32) {
        crate::ml_stop_spring(slot);
    }

    #[no_mangle]
    pub extern "system" fn Java_com_minglan_motion_NativeMotion_nativeSpringValue(_env: *mut c_void, _this: *mut c_void, slot: i32) -> f64 {
        crate::ml_spring_value(slot)
    }

    #[no_mangle]
    pub extern "system" fn Java_com_minglan_motion_NativeMotion_nativeSpringActive(_env: *mut c_void, _this: *mut c_void, slot: i32) -> u8 {
        crate::ml_spring_active(slot) as u8
    }

    #[no_mangle]
    pub extern "system" fn Java_com_minglan_motion_NativeMotion_nativeActiveCount(_env: *mut c_void, _this: *mut c_void) -> i32 {
        crate::ml_active_count()
    }

    #[no_mangle]
    pub extern "system" fn Java_com_minglan_motion_NativeMotion_nativePulse(_env: *mut c_void, _this: *mut c_void) -> f64 {
        crate::ml_pulse()
    }

    #[no_mangle]
    pub extern "system" fn Java_com_minglan_motion_NativeMotion_nativeBreathAlpha(_env: *mut c_void, _this: *mut c_void) -> f64 {
        crate::ml_breath_alpha()
    }

    #[no_mangle]
    pub extern "system" fn Java_com_minglan_motion_NativeMotion_nativeAuroraX(_env: *mut c_void, _this: *mut c_void, blob: i32) -> f64 {
        crate::ml_aurora_x(blob)
    }

    #[no_mangle]
    pub extern "system" fn Java_com_minglan_motion_NativeMotion_nativeAuroraY(_env: *mut c_void, _this: *mut c_void, blob: i32) -> f64 {
        crate::ml_aurora_y(blob)
    }

    #[no_mangle]
    pub extern "system" fn Java_com_minglan_motion_NativeMotion_nativeClockMs(_env: *mut c_void, _this: *mut c_void) -> f64 {
        crate::ml_clock_ms()
    }

    #[no_mangle]
    pub extern "system" fn Java_com_minglan_motion_NativeMotion_nativeVersion(_env: *mut c_void, _this: *mut c_void) -> i32 {
        crate::ml_version()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn c_abi_roundtrip() {
        ml_reset();
        assert_eq!(ml_version(), 1);
        assert_eq!(ml_capacity(), MAX_SLOTS as i32);
        ml_snap_spring(7, 2.0);
        assert_eq!(ml_spring_value(7), 2.0);
        ml_set_spring(7, 5.0, 1.0, 0.3);
        assert_eq!(ml_spring_active(7), 1);
        let mut frames = 0;
        while ml_tick(16.0) > 0 && frames < 200 {
            frames += 1;
        }
        assert!(frames < 80, "frames={frames}");
        assert_eq!(ml_spring_value(7), 5.0);
        assert_eq!(ml_spring_active(7), 0);
        // 越界槽位安全
        ml_set_spring(-1, 1.0, 1.0, 0.3);
        ml_set_spring(9999, 1.0, 1.0, 0.3);
        assert_eq!(ml_spring_value(9999), 0.0);
        // 效果函数：以 15ms 步进累计到 750ms（单次 tick 会被钳制到 64ms）
        ml_reset();
        for _ in 0..50 {
            ml_tick(15.0);
        }
        assert!((ml_pulse() - 0.5).abs() < 1e-3, "pulse={}", ml_pulse());
        assert!((ml_breath_alpha() - 0.35).abs() < 1e-2, "breath={}", ml_breath_alpha());
        assert!(ml_aurora_x(0) >= 0.15 && ml_aurora_x(0) <= 0.4);
    }
}

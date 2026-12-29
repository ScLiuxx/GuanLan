//! 动画引擎：统一时钟、固定槽位弹簧表、脉冲 / 呼吸 / 极光场效果。
//! 全项目只保留这一个时钟，所有逐帧运动（数字 tick、颜色过渡、图表揭示、评分环、
//! 进度条、呼吸点、光晕、极光漂移）都由这里求解，Kotlin 侧只做状态镜像。

use crate::math::cos;
use crate::spring::Spring;

pub const MAX_SLOTS: usize = 512;
pub const VERSION: i32 = 1;
const PULSE_PERIOD_MS: f64 = 1500.0;
const AURORA_PERIOD_S: f32 = 60.0;
const TWO_PI: f32 = 6.283185307179586;

pub struct Engine {
    pub time_ms: f64,
    pub slots: [Spring; MAX_SLOTS],
    pub active_count: i32,
}

impl Engine {
    pub const fn new() -> Self {
        Engine {
            time_ms: 0.0,
            slots: [Spring::new(); MAX_SLOTS],
            active_count: 0,
        }
    }

    pub fn reset(&mut self) {
        self.time_ms = 0.0;
        let mut i = 0;
        while i < MAX_SLOTS {
            self.slots[i] = Spring::new();
            i += 1;
        }
        self.active_count = 0;
    }

    /// 推进全局时钟与所有活跃弹簧；dt 上限 64ms 防止后台切回时的跳变。
    pub fn tick(&mut self, dt_ms: f64) -> i32 {
        let dt = if dt_ms < 0.0 {
            0.0
        } else if dt_ms > 64.0 {
            64.0
        } else {
            dt_ms
        };
        self.time_ms += dt;
        let dt_s = (dt * 0.001) as f32;
        let mut active = 0;
        let mut i = 0;
        while i < MAX_SLOTS {
            let slot = &mut self.slots[i];
            if slot.active {
                slot.step(dt_s);
                if slot.active {
                    active += 1;
                }
            }
            i += 1;
        }
        self.active_count = active;
        active
    }

    /// 共享脉冲相位：0..1 线性循环，周期 1500ms（分时图最新价光晕使用）。
    pub fn pulse(&self) -> f32 {
        let p = (self.time_ms % PULSE_PERIOD_MS) / PULSE_PERIOD_MS;
        if p < 0.0 {
            (p + 1.0) as f32
        } else {
            p as f32
        }
    }

    /// 呼吸透明度：1.0 ↔ 0.35 三角波（实时状态点使用）。
    pub fn breath_alpha(&self) -> f32 {
        let p = self.pulse();
        let wave = if p <= 0.5 { p * 2.0 } else { (1.0 - p) * 2.0 };
        1.0 - wave * 0.65
    }

    /// 极光漂移量 (d1, d2)，周期 12s / 15s，60s 公倍数内归约避免大时间精度损失。
    fn drift(&self) -> (f32, f32) {
        let t = ((self.time_ms * 0.001) % (AURORA_PERIOD_S as f64)) as f32;
        let d1 = 0.5 - 0.5 * cos(t * TWO_PI / 12.0);
        let d2 = 0.2 + 0.75 * (0.5 - 0.5 * cos(t * TWO_PI / 15.0));
        (d1, d2)
    }

    /// 极光光斑归一化横坐标（blob: 0..2）。
    pub fn aurora_x(&self, blob: i32) -> f32 {
        let (d1, d2) = self.drift();
        match blob {
            0 => 0.15 + d1 * 0.25,
            1 => 0.88 - d2 * 0.2,
            2 => 0.45 + d2 * 0.2,
            _ => 0.0,
        }
    }

    /// 极光光斑归一化纵坐标（blob: 0..2）。
    pub fn aurora_y(&self, blob: i32) -> f32 {
        let (d1, _) = self.drift();
        match blob {
            0 => 0.12,
            1 => 0.42 + d1 * 0.15,
            2 => 0.95,
            _ => 0.0,
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn pulse_and_breath_follow_period() {
        let mut e = Engine::new();
        assert_eq!(e.pulse(), 0.0);
        assert_eq!(e.breath_alpha(), 1.0);
        e.time_ms = 750.0; // 半周期
        assert!((e.pulse() - 0.5).abs() < 1e-4);
        assert!((e.breath_alpha() - 0.35).abs() < 1e-3);
        e.time_ms = 1500.0; // 回到起点
        assert!(e.pulse() < 1e-4);
    }

    #[test]
    fn tick_clamps_and_counts_active() {
        let mut e = Engine::new();
        e.slots[3].snap(0.0);
        e.slots[3].animate_to(1.0, 1.0, 0.3);
        let active = e.tick(500.0); // 被钳制为 64ms
        assert_eq!(active, 1);
        assert!((e.time_ms - 64.0).abs() < 1e-6);
        let mut frames = 0;
        while e.tick(16.0) > 0 && frames < 200 {
            frames += 1;
        }
        assert!(frames < 80, "frames={frames}");
        assert_eq!(e.slots[3].value, 1.0);
        assert_eq!(e.active_count, 0);
    }

    #[test]
    fn aurora_matches_reference_formula() {
        let mut e = Engine::new();
        e.time_ms = 3000.0;
        let t = 3.0f32;
        let d1 = 0.5 - 0.5 * (t * TWO_PI / 12.0).cos();
        let d2 = 0.2 + 0.75 * (0.5 - 0.5 * (t * TWO_PI / 15.0).cos());
        assert!((e.aurora_x(0) - (0.15 + d1 * 0.25)).abs() < 1e-3);
        assert!((e.aurora_x(1) - (0.88 - d2 * 0.2)).abs() < 1e-3);
        assert!((e.aurora_y(1) - (0.42 + d1 * 0.15)).abs() < 1e-3);
        assert_eq!(e.aurora_x(2), 0.45 + d2 * 0.2);
        assert_eq!(e.aurora_y(0), 0.12);
        assert_eq!(e.aurora_y(2), 0.95);
    }
}

//! Folme / Compose 同源弹簧物理：与 Miuix `GlassMotion.springOf(damping, response)` 完全一致。
//! Compose 将 response 映射为 stiffness = (2π / response)^2，阻尼系数 c = 2ζ√k，
//! 本模块使用解析解（欠阻尼 / 临界阻尼 / 过阻尼）步进，任意 dt 下都稳定且与 Compose 轨迹一致。

use crate::math::{abs, cos, exp, sin, sqrt};

pub const VALUE_EPS: f32 = 0.0015;
pub const VELOCITY_EPS: f32 = 0.015;
const TWO_PI: f32 = 6.283185307179586;

#[derive(Clone, Copy)]
pub struct Spring {
    pub value: f32,
    pub velocity: f32,
    pub target: f32,
    /// 阻尼比 ζ（1.0 为临界阻尼）
    pub damping: f32,
    /// 响应时间（秒），与 Miuix GlassMotion.springOf 的 response 参数一致
    pub response: f32,
    pub active: bool,
}

impl Spring {
    pub const fn new() -> Self {
        Spring {
            value: 0.0,
            velocity: 0.0,
            target: 0.0,
            damping: 1.0,
            response: 0.3,
            active: false,
        }
    }

    /// 立即定位到指定值（无动画）。
    pub fn snap(&mut self, value: f32) {
        self.value = value;
        self.velocity = 0.0;
        self.target = value;
        self.active = false;
    }

    /// 设定新目标与物理参数；若已在静止阈值内则直接收敛，避免无意义的逐帧求解。
    pub fn animate_to(&mut self, target: f32, damping: f32, response: f32) {
        self.target = target;
        self.damping = if damping > 0.0 { damping } else { 1.0 };
        self.response = if response > 0.01 { response } else { 0.01 };
        if abs(self.value - target) < VALUE_EPS && abs(self.velocity) < VELOCITY_EPS {
            self.value = target;
            self.velocity = 0.0;
            self.active = false;
        } else {
            self.active = true;
        }
    }

    /// 按帧间隔推进；大 dt 拆分为 16ms 子步，保证解析解精度。
    pub fn step(&mut self, dt: f32) {
        if !self.active || dt <= 0.0 {
            return;
        }
        let mut remaining = dt;
        while remaining > 0.0 && self.active {
            let h = if remaining > 0.016 { 0.016 } else { remaining };
            self.step_once(h);
            remaining -= h;
        }
    }

    fn step_once(&mut self, h: f32) {
        let w0 = TWO_PI / self.response;
        let zeta = self.damping;
        let d0 = self.value - self.target;
        let v0 = self.velocity;

        let (d, v) = if abs(zeta - 1.0) < 1e-4 {
            // 临界阻尼：d(t) = (d0 + c·t)·e^(-ω0·t)，c = v0 + ω0·d0
            let e = exp(-w0 * h);
            let c = v0 + w0 * d0;
            let d = (d0 + c * h) * e;
            let v = (c - w0 * (d0 + c * h)) * e;
            (d, v)
        } else if zeta < 1.0 {
            // 欠阻尼：d(t) = e^(-ζω0·t)·(c1·cos(ωd·t) + c2·sin(ωd·t))
            let wd = w0 * sqrt(1.0 - zeta * zeta);
            let e = exp(-zeta * w0 * h);
            let c1 = d0;
            let c2 = (v0 + zeta * w0 * d0) / wd;
            let ct = cos(wd * h);
            let st = sin(wd * h);
            let d = e * (c1 * ct + c2 * st);
            let v = e * ((c2 * wd - zeta * w0 * c1) * ct - (c1 * wd + zeta * w0 * c2) * st);
            (d, v)
        } else {
            // 过阻尼：d(t) = e^(-ζω0·t)·(c1·cosh(ωd·t) + c2·sinh(ωd·t))
            let wd = w0 * sqrt(zeta * zeta - 1.0);
            let e = exp(-zeta * w0 * h);
            let c1 = d0;
            let c2 = (v0 + zeta * w0 * d0) / wd;
            let ex = exp(wd * h);
            let en = 1.0 / ex;
            let cosh = 0.5 * (ex + en);
            let sinh = 0.5 * (ex - en);
            let d = e * (c1 * cosh + c2 * sinh);
            let v = e * ((-zeta * w0) * (c1 * cosh + c2 * sinh) + wd * (c1 * sinh + c2 * cosh));
            (d, v)
        };

        self.value = self.target + d;
        self.velocity = v;
        if abs(d) < VALUE_EPS && abs(v) < VELOCITY_EPS {
            self.value = self.target;
            self.velocity = 0.0;
            self.active = false;
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn run(s: &mut Spring, dt: f32, max_frames: usize) -> usize {
        let mut frames = 0;
        while s.active && frames < max_frames {
            s.step(dt);
            frames += 1;
        }
        frames
    }

    #[test]
    fn standard_spring_converges_and_settles() {
        let mut s = Spring::new();
        s.snap(0.0);
        s.animate_to(1.0, 1.0, 0.3);
        let frames = run(&mut s, 1.0 / 60.0, 600);
        // response=0.3s 的标准弹簧应在 ~0.5s 内收敛（30 帧左右），远小于 600 帧上限
        assert!(frames < 60, "frames = {frames}");
        assert_eq!(s.value, 1.0);
        assert!(!s.active);
    }

    #[test]
    fn critically_damped_does_not_overshoot() {
        let mut s = Spring::new();
        s.snap(0.0);
        s.animate_to(1.0, 1.0, 0.3);
        let mut max_v = 0.0f32;
        for _ in 0..120 {
            s.step(1.0 / 60.0);
            if s.value > max_v {
                max_v = s.value;
            }
        }
        assert!(max_v <= 1.0 + 0.01, "critical damping overshoot: {max_v}");
    }

    #[test]
    fn underdamped_has_small_overshoot_and_returns() {
        let mut s = Spring::new();
        s.snap(0.0);
        s.animate_to(1.0, 0.9, 0.55);
        let mut max_v = 0.0f32;
        for _ in 0..240 {
            s.step(1.0 / 60.0);
            if s.value > max_v {
                max_v = s.value;
            }
        }
        assert!(max_v > 1.0, "underdamped should overshoot slightly, max={max_v}");
        assert!(max_v < 1.08, "overshoot too large: {max_v}");
        assert!(!s.active);
        assert_eq!(s.value, 1.0);
    }

    #[test]
    fn large_dt_is_substepped() {
        let mut s = Spring::new();
        s.snap(0.0);
        s.animate_to(1.0, 1.0, 0.3);
        s.step(0.05); // 模拟掉帧 50ms
        assert!(s.value > 0.0 && s.value <= 1.01, "value={}", s.value);
    }
}

//! 无 std 环境下的最小数学库：sqrt / exp / sin / cos / abs。
//! 动画管线运行在 no_std 下（wasm 体积最小、Android 与 Web 物理完全一致），
//! 因此不依赖 std 的浮点超越函数；精度经单元测试校验，满足 60fps 动画需求。

#[inline]
pub fn abs(x: f32) -> f32 {
    if x < 0.0 {
        -x
    } else {
        x
    }
}

#[inline]
pub fn round_i32(x: f32) -> i32 {
    if x >= 0.0 {
        (x + 0.5) as i32
    } else {
        (x - 0.5) as i32
    }
}

/// 牛顿迭代开方：位运算给出初值，4 次迭代达到 f32 满精度。
pub fn sqrt(x: f32) -> f32 {
    if x <= 0.0 || x.is_nan() {
        return if x.is_nan() { x } else { 0.0 };
    }
    let bits = x.to_bits();
    let mut g = f32::from_bits((bits >> 1) + 0x1fc00000);
    let mut i = 0;
    while i < 4 {
        g = 0.5 * (g + x / g);
        i += 1;
    }
    g
}

const LN2: f32 = 0.69314718;
const INV_LN2: f32 = 1.44269504;

/// 范围归约 + 6 阶泰勒展开实现 e^x。
pub fn exp(x: f32) -> f32 {
    if x > 88.0 {
        return f32::MAX;
    }
    if x < -88.0 {
        return 0.0;
    }
    let n = round_i32(x * INV_LN2);
    let r = x - (n as f32) * LN2;
    let p = 1.0
        + r * (1.0
            + r * (0.5
                + r * (0.16666667
                    + r * (0.041666668 + r * (0.008333334 + r * 0.0013888889)))));
    let scale = f32::from_bits(((n + 127) as u32) << 23);
    p * scale
}

const PI: f32 = 3.141592653589793;
const HALF_PI: f32 = 1.5707963267948966;
const TWO_PI: f32 = 6.283185307179586;

/// 归约到 [-π/2, π/2] 后用 9 阶泰勒计算 sin。
pub fn sin(x: f32) -> f32 {
    let mut a = x - TWO_PI * round_i32(x / TWO_PI) as f32;
    if a > HALF_PI {
        a = PI - a;
    } else if a < -HALF_PI {
        a = -PI - a;
    }
    let a2 = a * a;
    a * (1.0
        - a2 * (0.16666667
            - a2 * (0.008333334 - a2 * (0.0001984127 - a2 * (0.0000027557319)))))
}

pub fn cos(x: f32) -> f32 {
    sin(x + HALF_PI)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn sqrt_matches_std() {
        let cases = [0.0f32, 0.0001, 0.5, 1.0, 2.0, 4.0, 9.0, 123.456, 1.0e6];
        for &v in cases.iter() {
            let got = sqrt(v);
            let want = v.sqrt();
            assert!((got - want).abs() < 1e-4, "sqrt({v}) = {got}, want {want}");
        }
    }

    #[test]
    fn exp_matches_std() {
        let mut x = -20.0f32;
        while x <= 20.0 {
            let got = exp(x);
            let want = x.exp();
            let rel = (got - want).abs() / want.max(1e-6);
            assert!(rel < 1e-4, "exp({x}) = {got}, want {want}");
            x += 0.37;
        }
    }

    #[test]
    fn sin_cos_match_std() {
        let mut x = -20.0f32;
        while x <= 20.0 {
            let got_s = sin(x);
            let want_s = x.sin();
            assert!((got_s - want_s).abs() < 1e-4, "sin({x}) = {got_s}, want {want_s}");
            let got_c = cos(x);
            let want_c = x.cos();
            assert!((got_c - want_c).abs() < 1e-4, "cos({x}) = {got_c}, want {want_c}");
            x += 0.13;
        }
    }
}

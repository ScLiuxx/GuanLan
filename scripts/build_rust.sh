#!/usr/bin/env bash
# 构建 Rust 动画管线（rust/minglan-motion）并同步两端产物：
#   1. wasm32-unknown-unknown -> base64 内嵌到 src/wasmJsMain/.../MotionWasmPayload.kt（Web 端同步实例化）
#   2. aarch64 / x86_64 Android -> androidApp/src/main/jniLibs/{arm64-v8a,x86_64}/libminglan_motion.so
# 依赖：rustup target（wasm32-unknown-unknown、aarch64-linux-android、x86_64-linux-android）与 Android NDK。
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

export CARGO_TARGET_DIR="${CARGO_TARGET_DIR:-$ROOT/.cache/rust-target}"
CRATE="rust/minglan-motion/Cargo.toml"
NDK_DIR="${ANDROID_NDK_HOME:-$ROOT/.cache/android-ndk/android-ndk-r27d}"
TOOLCHAIN="$NDK_DIR/toolchains/llvm/prebuilt/linux-x86_64/bin"

echo "[rust] unit tests"
cargo test --manifest-path "$CRATE" --features std --quiet

echo "[rust] wasm32-unknown-unknown"
cargo build --release --target wasm32-unknown-unknown --manifest-path "$CRATE" --quiet
WASM="$CARGO_TARGET_DIR/wasm32-unknown-unknown/release/minglan_motion.wasm"
mkdir -p src/wasmJsMain/kotlin/com/minglan/motion
{
  echo "package com.minglan.motion"
  echo
  echo "// 由 scripts/build_rust.sh 自动生成，请勿手改。"
  echo "// 源文件：rust/minglan-motion（Rust 动画管线，no_std 零依赖）。"
  echo "internal const val MOTION_WASM_BASE64: String ="
  printf '    "'
  base64 -w0 "$WASM"
  echo '"'
} > src/wasmJsMain/kotlin/com/minglan/motion/MotionWasmPayload.kt
echo "[rust] payload -> MotionWasmPayload.kt ($(wc -c < "$WASM") bytes wasm, $(wc -c < src/wasmJsMain/kotlin/com/minglan/motion/MotionWasmPayload.kt) bytes kotlin)"

if [ -d "$TOOLCHAIN" ]; then
  echo "[rust] android arm64-v8a / armeabi-v7a / x86_64 / x86"
  export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$TOOLCHAIN/aarch64-linux-android33-clang"
  export CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_LINKER="$TOOLCHAIN/armv7a-linux-androideabi33-clang"
  export CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER="$TOOLCHAIN/x86_64-linux-android33-clang"
  export CARGO_TARGET_I686_LINUX_ANDROID_LINKER="$TOOLCHAIN/i686-linux-android33-clang"
  for pair in "aarch64-linux-android:arm64-v8a" "armv7-linux-androideabi:armeabi-v7a" "x86_64-linux-android:x86_64" "i686-linux-android:x86"; do
    target="${pair%%:*}"
    abi="${pair##*:}"
    cargo build --release --target "$target" --manifest-path "$CRATE" --quiet
    mkdir -p "androidApp/src/main/jniLibs/$abi"
    cp "$CARGO_TARGET_DIR/$target/release/libminglan_motion.so" "androidApp/src/main/jniLibs/$abi/"
  done
  echo "[rust] jniLibs updated"
else
  echo "[rust] NDK not found at $NDK_DIR, skip android .so build (keeping existing jniLibs)"
fi

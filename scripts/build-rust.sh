#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUST_DIR="$ROOT_DIR/rust-core"
JNILIBS_DIR="$ROOT_DIR/app/src/main/jniLibs"
KOTLIN_OUT="$ROOT_DIR/app/src/main/java"

if [[ -z "${ANDROID_HOME:-}" || ! -d "${ANDROID_HOME}/ndk" ]]; then
    export ANDROID_HOME="/home/koikuse/android-sdk-local"
fi
if [[ -z "${ANDROID_NDK_HOME:-}" ]]; then
    ANDROID_NDK_HOME="$(ls -d "$ANDROID_HOME"/ndk/* 2>/dev/null | sort -V | tail -n 1 || true)"
    export ANDROID_NDK_HOME
fi

if [[ -z "${ANDROID_NDK_HOME:-}" ]]; then
    echo "error: ANDROID_NDK_HOME not found under $ANDROID_HOME/ndk" >&2
    exit 1
fi

echo "Using ANDROID_NDK_HOME=$ANDROID_NDK_HOME"
cd "$RUST_DIR"

cargo test
cargo ndk -t armeabi-v7a -t arm64-v8a -o "$JNILIBS_DIR" build --release

# Generate UniFFI Kotlin bindings from an unstripped host cdylib
cargo build
cargo run --features cli --bin uniffi-bindgen -- generate \
    --library target/debug/libr50i_core.so \
    --language kotlin \
    --config uniffi.toml \
    --out-dir "$KOTLIN_OUT"

ls -lh "$JNILIBS_DIR/armeabi-v7a/libr50i_core.so" "$JNILIBS_DIR/arm64-v8a/libr50i_core.so"

#!/bin/bash
# Rebuilds BDK's native library so that it loads on Android 5 (API 21).
#
# The official bdk-android AAR needs API 24: it has no DT_HASH table and imports
# __register_atfork and stderr, which Android 5 does not have. Building the same
# source against API 21 fixes all three.
#
#   ./scripts/build-bdk.sh            clone the tag below, build, copy into bdk/
#   BDK_SRC=/path ./scripts/...       use an existing bdk-ffi checkout of that tag
#
# Needs rustup, git and the Android NDK (r26 to r28; ANDROID_NDK_ROOT or newest in the SDK).
set -euo pipefail

TAG=v3.2.1
COMMIT=892a05b0f98171166168ce5e0a3b4c58c70b844a
API=21
export RUSTUP_TOOLCHAIN=${RUSTUP_TOOLCHAIN:-stable}

root=$(cd "$(dirname "$0")/.." && pwd)
sdk=${ANDROID_HOME:-$HOME/Android/Sdk}
ndk=${ANDROID_NDK_ROOT:-$(ls -d "$sdk"/ndk/* | sort -V | tail -1)}
bin=$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin
src=${BDK_SRC:-$root/build/bdk-ffi}

[ -d "$src" ] || git clone --depth 1 -b "$TAG" https://github.com/bitcoindevkit/bdk-ffi.git "$src"
[ "$(git -C "$src" rev-parse HEAD)" = "$COMMIT" ] || { echo "$src is not bdk-ffi $TAG" >&2; exit 1; }
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android

targets=()
use() { # rust triple, clang prefix
    local env=${1//-/_}
    export "CC_$env=$bin/$2$API-clang" "AR_$env=$bin/llvm-ar"
    export "CFLAGS_$env=-D__ANDROID_MIN_SDK_VERSION__=$API"
    export "CARGO_TARGET_${env^^}_LINKER=$bin/$2$API-clang"
    export "CARGO_TARGET_${env^^}_RUSTFLAGS=-C link-arg=-Wl,--hash-style=both -C link-arg=-Wl,-z,max-page-size=16384"
    targets+=(--target "$1")
}
use aarch64-linux-android aarch64-linux-android
use armv7-linux-androideabi armv7a-linux-androideabi
use x86_64-linux-android x86_64-linux-android

cd "$src/bdk-ffi"
# One cargo call, so that all targets share one pool of jobs.
cargo build --locked --lib --profile release-smaller "${targets[@]}"

install_abi() { # rust triple, Android ABI
    local so=$src/bdk-ffi/target/$1/release-smaller/libbdkffi.so out=$root/bdk/src/main/jniLibs/$2
    "$bin/llvm-readelf" -d "$so" | grep -q '(HASH)' || { echo "$2: no DT_HASH, will not load on Android 5" >&2; exit 1; }
    if "$bin/llvm-readelf" --dyn-syms "$so" | grep UND | grep -qwE '__register_atfork|stderr'; then
        echo "$2: imports symbols newer than API $API" >&2; exit 1
    fi
    mkdir -p "$out"
    "$bin/llvm-strip" --strip-unneeded -o "$out/libbdkffi.so" "$so"
    ls -l "$out/libbdkffi.so"
}
install_abi aarch64-linux-android arm64-v8a
install_abi armv7-linux-androideabi armeabi-v7a
install_abi x86_64-linux-android x86_64

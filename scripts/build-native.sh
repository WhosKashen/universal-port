#!/usr/bin/env bash
# Usage: scripts/build-native.sh <cmake-source-dir> <out-dir> [abi]
# Cross-compiles a CMake project with the Android NDK. Logs go to <out-dir>/build.log.
set -euo pipefail
SRC="$1"; OUT="$2"; ABI="${3:-arm64-v8a}"
NDK="${ANDROID_NDK_HOME:-${ANDROID_NDK_LATEST_HOME:-}}"
[ -d "$NDK" ] || { echo "Android NDK not found (set ANDROID_NDK_HOME)"; exit 2; }
mkdir -p "$OUT"
{
  cmake -S "$SRC" -B "$OUT/cmake" -G Ninja \
    -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI="$ABI" -DANDROID_PLATFORM=android-26 -DCMAKE_BUILD_TYPE=Release
  cmake --build "$OUT/cmake" -j"$(nproc)"
} 2>&1 | tee "$OUT/build.log"

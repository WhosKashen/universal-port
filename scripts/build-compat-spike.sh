#!/usr/bin/env bash
# Usage: scripts/build-compat-spike.sh <out-zip>
# Builds Box64 (pinned upstream tag) for ARM64 Linux/glibc with the distro cross toolchain,
# bundles the glibc runtime libraries it needs plus a static x86_64 test program.
# Runs on an x86_64 Ubuntu CI runner. Nothing here is downloaded as a binary: Box64 is built from source.
set -euo pipefail
OUT="$(realpath -m "$1")"
BOX64_TAG="${BOX64_TAG:-v0.4.4}"
W="$(mktemp -d)"
sudo apt-get update -qq
sudo apt-get install -y -qq gcc-aarch64-linux-gnu cmake ninja-build python3 zip
git clone --depth 1 --branch "$BOX64_TAG" https://github.com/ptitSeb/box64 "$W/box64-src"
COMMIT="$(git -C "$W/box64-src" rev-parse HEAD)"
cmake -S "$W/box64-src" -B "$W/build" -G Ninja \
  -DCMAKE_SYSTEM_NAME=Linux -DCMAKE_SYSTEM_PROCESSOR=aarch64 \
  -DCMAKE_C_COMPILER=aarch64-linux-gnu-gcc -DCMAKE_ASM_COMPILER=aarch64-linux-gnu-gcc \
  -DARM_DYNAREC=ON -DCMAKE_BUILD_TYPE=RelWithDebInfo
cmake --build "$W/build" -j"$(nproc)"
STAGE="$W/stage"; mkdir -p "$STAGE/lib"
cp "$W/build/box64" "$STAGE/box64"
aarch64-linux-gnu-strip "$STAGE/box64"
SYSLIB=/usr/aarch64-linux-gnu/lib
cp -L "$SYSLIB/ld-linux-aarch64.so.1" "$STAGE/lib/"
for lib in $(aarch64-linux-gnu-readelf -d "$STAGE/box64" | sed -n 's/.*Shared library: \[\(.*\)\]/\1/p'); do
  cp -L "$SYSLIB/$lib" "$STAGE/lib/"
done
gcc -static -O2 "$(dirname "$0")/../build-system/compat-spike/hello_x86.c" -o "$STAGE/hello_x86"
aarch64-linux-gnu-gcc -O2 "$(dirname "$0")/../build-system/compat-spike/hello_arm.c" -o "$STAGE/hello_arm64" -lpthread
{
  echo "box64 tag: $BOX64_TAG"
  echo "box64 commit: $COMMIT"
  echo "libraries: $(ls "$STAGE/lib" | tr '\n' ' ')"
  echo "glibc (cross sysroot): $(dpkg-query -W -f='${Version}' libc6-arm64-cross)"
} > "$STAGE/BUILDINFO.txt"
cat "$STAGE/BUILDINFO.txt"
file "$STAGE/box64" "$STAGE/hello_x86" || true
mkdir -p "$(dirname "$OUT")"; rm -f "$OUT"
(cd "$STAGE" && zip -qr "$OUT" .)
ls -l "$OUT"

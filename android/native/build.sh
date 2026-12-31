#!/usr/bin/env bash
# Builds the two shared objects Dalil hears with, and puts them where Gradle packs them.
#
#   libtinyasr.so      the recogniser, built from tinyasr at the commit in .tinyasr-commit
#   libtinyasr_jni.so  the bridge in tinyasr_jni.c, linked against it
#
# Both land in app/src/main/jniLibs/<abi>/ and are committed, so a normal Gradle build needs no Rust at all.
#
# Needs: rustup with the android targets, an Android NDK (r26+), and a JDK for jni.h.
#   rustup target add aarch64-linux-android
#   export ANDROID_NDK_HOME=/path/to/android-ndk-r27c
#   ./build.sh
#
# 64-bit ARM only: the library's kernels are AArch64 assembly, and the 32-bit target does not compile. A 32-bit
# phone still runs Dalil; the engine reports itself unavailable and the app keeps the engines it had.
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
JNI_LIBS="$HERE/../app/src/main/jniLibs"
ABI=arm64-v8a
TARGET=aarch64-linux-android
API=24
COMMIT="$(tr -d '[:space:]' < "$HERE/.tinyasr-commit")"
WORK="${TINYASR_BUILD_DIR:-/tmp/dalil-tinyasr-build}"

: "${ANDROID_NDK_HOME:?set ANDROID_NDK_HOME to an Android NDK}"
TOOLCHAIN="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64"
CLANG="$TOOLCHAIN/bin/aarch64-linux-android$API-clang"
STRIP="$TOOLCHAIN/bin/llvm-strip"
JAVA_HOME="${JAVA_HOME:-$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")}"

echo "== tinyasr @ $COMMIT"
if [ ! -d "$WORK/.git" ]; then
  git clone https://github.com/dkaraush/tinyasr.git "$WORK"
fi
git -C "$WORK" fetch --depth 1 origin "$COMMIT"
git -C "$WORK" checkout --detach "$COMMIT"
git -C "$WORK" checkout -- . # a previous run left the patch applied
patch -p1 -d "$WORK" < "$HERE/tinyasr.patch"

echo "== cargo: libtinyasr.so ($TARGET)"
CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$CLANG" \
  cargo rustc --manifest-path "$WORK/Cargo.toml" --release --features c-api --crate-type cdylib --target "$TARGET" -j 1

echo "== clang: libtinyasr_jni.so"
mkdir -p "$JNI_LIBS/$ABI"
"$CLANG" -shared -fPIC -O2 -Wall -Wextra \
  -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" -I"$WORK/include" \
  -o "$JNI_LIBS/$ABI/libtinyasr_jni.so" "$HERE/tinyasr_jni.c" \
  -L"$WORK/target/$TARGET/release" -ltinyasr
cp "$WORK/target/$TARGET/release/libtinyasr.so" "$JNI_LIBS/$ABI/libtinyasr.so"
"$STRIP" --strip-unneeded "$JNI_LIBS/$ABI/libtinyasr.so" "$JNI_LIBS/$ABI/libtinyasr_jni.so"

echo "== what was built"
ls -l "$JNI_LIBS/$ABI"
"$TOOLCHAIN/bin/llvm-nm" -D --defined-only "$JNI_LIBS/$ABI/libtinyasr_jni.so" | grep Java_
"$TOOLCHAIN/bin/llvm-readelf" -d "$JNI_LIBS/$ABI/libtinyasr_jni.so" | grep NEEDED

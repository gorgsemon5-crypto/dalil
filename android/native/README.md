# Dalil's on-device hearing

The phone hears the Arabic words itself. This folder holds the two shared objects that do it, the bridge between
them and Kotlin, and the exact recipe that produced them — so the build can be repeated instead of trusted.

| File | What it is |
| --- | --- |
| `tinyasr_jni.c` | The JNI bridge: one thin function per library call, errors thrown with the library's own reason. |
| `tinyasr.patch` | Dalil's only change to the library: `tinyasr_session_set_phrases`, so a two-word command is biased as one phrase. |
| `.tinyasr-commit` | The exact upstream commit the shipped libraries were built from. |
| `build.sh` | Clones that commit, applies the patch, builds both `.so` files, and copies them into `app/src/main/jniLibs/arm64-v8a/`. |

The built files themselves live in `app/src/main/jniLibs/arm64-v8a/`: `libtinyasr.so` (about 1 MB) and
`libtinyasr_jni.so` (about 10 KB). They are committed because a Gradle build should not need a Rust toolchain;
`build.sh` is how they are made and re-made.

## What is pinned

- Library: [dkaraush/tinyasr](https://github.com/dkaraush/tinyasr) at the commit in `.tinyasr-commit`, version
  0.1.0 (its model/API version is 10), Apache-2.0.
- Model: `ar.tzf.gz` from
  [TelegramMessenger/TinyASR](https://huggingface.co/TelegramMessenger/TinyASR) (revision
  `0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239`), 31,288,180 bytes, SHA-256
  `ab77dcb6a17fd2b4b0d0ecf1534f6b1147ab28dbabcd6e5a4c4340bdd5eeb4e3`, unpacked to 47,732,701 bytes.
  The app downloads it once at first use (`TinyAsrModel.kt`) and checks that hash before loading it.
- VAD: the app's own `assets/vad/silero_vad.onnx`, which is byte-identical to the file the library ships with.

## Why arm64 only

The library's kernels are AArch64 assembly (i8mm, dotprod, NEON). The 32-bit ARM target does not compile, so
there is no `armeabi-v7a` build. A 32-bit phone still installs and runs Dalil: `TinyAsr.available` is false, the
engine is skipped, and speech goes through the engines that were there before (Gemini, then the phone's own
recogniser).

## Rebuilding

```bash
rustup target add aarch64-linux-android
export ANDROID_NDK_HOME=/path/to/android-ndk-r27c
cd android/native && ./build.sh
```

The output is deterministic enough to compare: the script prints the exported JNI symbols and the `NEEDED`
entries, which must show `libtinyasr.so` — the bridge is useless without it, and Android will refuse to load the
bridge if the recogniser is missing.

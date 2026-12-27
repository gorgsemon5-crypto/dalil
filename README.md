# دليل · Dalil

**Dalil** controls an Android phone by voice or text. You speak or type, Dalil looks at the screen, and it taps, scrolls, types and opens apps for you. It runs on the phone itself through Android's Accessibility service, so there is no separate device to pair and nothing to install on a computer.

Dalil is the Arabic word for *guide*. The app is in Arabic and English, and the assistant answers in whichever language you speak to it.

- **Developer:** يوسف حسام عزالدين (Youssef Hossam Ezzeldin)
- **Package:** `com.youssefhossam.dalil`
- **Android:** 11–16 (API 30–36), `versionName 1.0.8`

---

## What it does

- **Voice or text.** Live full-duplex voice with the live providers, or typed requests that run step by step.
- **Real screen reading.** The Accessibility tree plus screenshots, numbered on-screen targets (`#N`) so the model points at what it means, split-screen awareness, and settling that waits for animations instead of fixed sleeps.
- **Real actions.** Taps, long-press, drag, swipe, typing through Dalil's own keyboard, scrolling until a target appears, launching apps, and direct intents for maps, calls, messages, alarms, timers and the Play Store.
- **Eight AI providers.** Gemini Live, OpenAI Realtime, ChatGPT, Gemini Flash, DeepSeek, OpenRouter, Claude (through a local bridge) and Skydive. Each one takes its own key or sign-in in Settings; nothing is baked into the app.
- **Local first.** Instant commands ("stop", "continue", "close this app", "split screen with YouTube and Calculator"), calculations, unit conversion, world clock, app launching and learned routines run on the phone with no model call.
- **Arabic and English UI**, with full RTL layout, and a voice language you can set or leave on auto-detect.

## Install

1. Open **[Latest release](https://github.com/gorgsemon5-crypto/dalil/releases/latest)** on the phone and install `Dalil.apk`.
2. Open Dalil and enable phone control (Accessibility). On Android 13+ you may first need **Settings → Apps → Dalil → ⋮ → Allow restricted settings**.
3. Tap **Test one tap** to prove control works without any AI account.
4. Add a provider key or sign in, then talk or type.

Dalil is not on Google Play, so Android shows the usual "unknown app" warning when you install the APK.

## Build from source

Needs JDK 17+ and an Android SDK with platform 37 and build-tools 37.

```bash
cd android
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew testDebugUnitTest
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

A signed release build reads `SIGNING_KEYSTORE_PATH`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` and `SIGNING_KEY_PASSWORD` from the environment; without them the release build is signed with the debug key. `./gradlew lintDebug` runs Android lint.

Optional: `local.properties` may seed a debug-only Gemini or DeepSeek key (`dalil.gemini.key`, `dalil.deepseek.key`). Release builds never carry a seeded key.

The GitHub workflow in `.github/workflows/build-apk.yml` runs the unit tests, Android lint and `assembleRelease` on every push, and publishes `Dalil.apk` plus its SHA-256 to the release the in-app updater reads.

## The in-app updater

`Updates.kt` asks `https://github.com/gorgsemon5-crypto/dalil/releases/latest` for the newest tag, at most twice a day, and compares it with the installed version. It sends nothing about the user or the phone.

Tapping **Update** reads `update.json` from the same release and takes the smaller of two routes:

- **Delta.** When the release carries `patch-<installed>-to-<new>.bin`, the app downloads only that patch, rebuilds the new APK from the copy already installed on the phone, and checks the result twice: the SHA-256 must equal the published one, and the signing certificate must equal the installed app's. Only then does it hand the file to the system installer.
- **Full.** A missing patch, a patch for a different version, a damaged download, a digest mismatch or a signature mismatch all fall back to the full `Dalil.apk` download. A failed patch never blocks the update.

`tools/make_patch.py` writes the patch (rsync-style block matching, zlib, no native code) and `tools/release_update.py` generates it in the workflow from the newest published release, proves it rebuilds the new APK byte for byte, and skips publishing it when it would save less than 40% of the download. `PatchTest` runs the real applier on a real fixture patch, so a format change cannot slip through.

## Privacy

- API keys and OAuth tokens stay on the phone, encrypted with a key from the Android Keystore.
- The Claude bridge listens only on `127.0.0.1:8765` and runs the local `claude` CLI with its tools disabled.
- No analytics, crash reporting or remote config is built in. Microsoft's ONNX Runtime usage reporting is explicitly removed in the manifest.
- A provider sees the screen, notifications and audio you let it see while a session runs. End the session before opening private content.

## Repository layout

```text
android/   Kotlin app: accessibility service, engine, providers, overlay, UI
bridge/    Optional localhost bridge for the Claude CLI
docs/      Install page, phone-control checks, Termux guide
ios/       The original project's iOS app (kept as it was published)
tools/     Developer scripts
```

## Credits and license

Dalil is built on the original **PhoneDive** project (<https://github.com/tamtom/phonedive>). Copyright in the original work stays with its authors, and the original project published no separate license file; the notices it shipped are kept unchanged in [NOTICE.md](NOTICE.md), including the MIT and Apache-2.0 attributions for the projects and models that shaped it (Freefall, Joyride, Mobile Dive, skydive-ios, Silero VAD, openWakeWord, WebRTC).

Keep `NOTICE.md` with any copy or fork of this app.

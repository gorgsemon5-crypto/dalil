# Notices

Dalil © 2026 يوسف حسام عزالدين (Youssef Hossam Ezzeldin). All rights reserved.

Dalil's code was written for this project. Two open-source projects shaped its design:

- [Freefall](https://github.com/walidboulanouar/freefall) (MIT): the line-command grammar that runs each line as it streams, instant commands that need no model, and the 0–1000 coordinate grid for DeepSeek.
- [Joyride](https://github.com/fundotinc/joyride) (MIT): an Android accessibility service that drives the phone for a voice agent.
- [tinyasr](https://github.com/dkaraush/tinyasr) (Apache-2.0): the on-device speech recogniser behind «السمع على الجهاز». The library is built unmodified except for one added C function (`tinyasr_session_set_phrases`, see `android/native/tinyasr.patch`), and its Arabic model is downloaded once by the app, not bundled. The exact commit and the model's SHA-256 are pinned in `android/native/README.md`.
- [Mobile Dive](https://github.com/PallavAg/mobile-dive) & [skydive-ios](https://github.com/JuanQuenga/skydive-ios) (Apache-2.0): the optional Skydive WebRTC provider integration (ChatGPT OAuth PKCE flow, desktop-to-phone action translation, ScreenCaptureKit custom audio device, session guards, the quiet session limit, and pairing on iOS 27 without a code).

Bundled models & SDKs:

- [Silero VAD](https://github.com/snakers4/silero-vad) (MIT): `assets/vad/silero_vad.onnx` finds speech in the microphone audio on the phone.
- The Arabic model of tinyasr (`ar.tzf`, [TelegramMessenger/TinyASR](https://huggingface.co/TelegramMessenger/TinyASR), Apache-2.0) is downloaded to the app's private folder at first use and is not part of the APK.
- [WebRTC](https://webrtc.org/) (BSD-3-Clause, via `stasel/WebRTC` on iOS and `io.getstream:stream-webrtc-android` on Android): peer connection transport for the optional Skydive provider.

Bundled fonts:

- [IBM Plex Sans Arabic](https://github.com/IBM/plex) (SIL Open Font License 1.1, Copyright 2017 IBM Corp., Reserved Font Name "Plex"): the app's only face, in `android/app/src/main/res/font/` at weights 400 Regular, 500 Medium and 600 SemiBold. The licence text is `android/app/src/main/assets/licenses/IBMPlexSansArabic-OFL.txt`.
- [Noto Naskh Arabic](https://fonts.google.com/noto/specimen/Noto+Naskh+Arabic) (SIL Open Font License 1.1, Copyright 2019-2020 Google LLC): still bundled as the fallback for a device that cannot load Plex, so no screen falls back to empty boxes.

## Drawing

The drawing engine in `android/app/src/main/java/com/youssefhossam/dalil/ink` (stroke format, smoothing,
pressure ribbon renderer, paper and PNG export) is adapted from
[Freedive](https://github.com/LarryWg/freedive), MIT licence, Copyright (c) 2026 Larry Wang.
The nib, the 0-1000 to 0-100 page grid conversion and the line-grammar streaming were written for Dalil.

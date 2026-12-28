# Decisions

Each entry records what was taken, from where, and what was refused. A decision here is binding
until a later entry replaces it, and every "taken" line names the file that carries it.

## Drawing engine, taken from Freedive (MIT)

Source: [Freedive](https://github.com/LarryWg/freedive), `src/control/kotlin/dev/freedive/`.
Licence notice: `NOTICE.md`. Port: `android/app/src/main/java/com/youssefhossam/dalil/ink/`.

| Taken | From | Why |
| --- | --- | --- |
| Stroke rows on a 0..100 page, 64 strokes, 768 points | `InkDrawing.kt` | One small contract the model can keep, with hard limits enforced before anything is drawn |
| Cubic smoothing with a bisected tangent | `InkDrawing.kt:14` | A polyline of six points reads as a sketch; the curve reads as a drawing |
| Pressure ribbon with tapered ends | `InkLine.kt:71` | Thick and thin is most of what makes a stroke look hand-made |
| Pen travel, pen lift, speed-up for long queues | `PipInkView.kt:109`, `:172` | The drawing has to keep up with the model without jumping |
| Cached dry ink in a RenderNode | `PipInkView.kt:225` | Only the growing stroke repaints, so long drawings stay smooth |
| PNG export of the paper only | `PipInkExport.kt` | The saved picture contains the drawing, never the screen |

Written for Dalil rather than copied: the nib (`InkPen.kt`), the 0..1000 to 0..100 grid conversion
(`InkGrid.kt`), the line-grammar streaming and its stop rule (`InkLines.kt`), the sheet and its
lifecycle (`InkSession.kt`, `Overlay.kt`), and the hand-drawn guide marks (`GuideMark.kt`).

## Screen reading, taken in part from Freedive

| Taken | From | Why |
| --- | --- | --- |
| A screenshot has an age, and an old one is not sent | `AgentVision.kt:22` (`MAX_FRAME_AGE_MS`) | A stale picture describes a screen the model can no longer act on |
| Two captures of one control prove whether it changed | `AgentVision.kt:58` (`sameTargetPixels`) | Canvases, calculators and games keep their changes out of the accessibility tree |
| A control another control is drawn on top of | `PipObservation.kt:123` (`coversControls`) | Android's own drawing order, so a tap aimed at a covered control is named instead of silently landing elsewhere |

## Refused

| Refused | Reason |
| --- | --- |
| On-device OCR of the screenshot (Freedive's `ScreenRecognition.kt`) | Dalil already sends the screenshot to a model that reads it. OCR adds an ML Kit dependency, token cost and a second source of text for a marginal gain. |
| Drawing into another app's canvas with verified gestures (`PipInkOverlay.kt`) | Dalil already has `stroke` and `circle`; the verified-gesture path needs window checks that would touch working code. |
| A second display for background tasks (`PipDisplay.kt`) | Rare hardware, high cost, and no request for it. |
| A learned per-app route graph (`PipLearning.kt`) | Large, and its value is unproven on apps that change. Dalil's local commands cover the common case. |
| An on-device model through ML Kit GenAI | Dalil runs on cloud providers by choice. |
| Instrumentation tests as a whole suite (Freedive's 53 `androidTest` files) | Worth doing, but as its own piece of work with an emulator in CI, not folded into a feature branch. |

## Behaviour kept additive

The screen work above observes and reports; it does not block. A covered control is flagged in the
table and the tap still runs, because refusing a tap changes what Dalil does today. Making that
refusal real is a separate decision, and it needs its own approval.

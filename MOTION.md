# MOTION.md — Dalil's motion system

Every movement in Dalil comes from this document. One vocabulary, one set of numbers, one reason for
each. If a screen needs a movement that is not here, it gets added here first with its reason, then used.

Dalil is a voice assistant that operates the phone, so motion has one job: **make the assistant's state
legible without demanding attention.** A person looks at the screen for a fraction of a second while
talking. Motion has to tell them "I heard you", "I'm working", "done" in that fraction, and then get out
of the way. That rules out decoration, endless spinning, and anything that moves for its own sake.

The system is built for **Views and XML** — Dalil has no Compose. Everything below is `View` properties,
`ValueAnimator`-free frame loops, and custom `View` drawing.

---

## 1. Tokens

All of them live in `android/app/src/main/java/com/youssefhossam/dalil/motion/Motion.kt`. Nothing else in
the app is allowed to write a duration or an interpolator by hand.

### Durations — `Motion.ms`

| Token | Value | Used for | Why this number |
| --- | --- | --- | --- |
| `micro` | 90 ms | Press down, small settle, tap ring start | A finger's reply has to land inside ~100 ms or the surface feels like it is thinking about the tap. |
| `short` | 150 ms | Small exits, state change, stagger step | Long enough to read as movement, short enough that two in a row do not feel like waiting. |
| `standard` | 220 ms | Default entrance, content swap, sheet exit | The house duration. Everything that has no special claim uses it. |
| `emphasized` | 420 ms | Screen change, sheet arrival, tap ring, pulse | For movement the eye must follow across the screen. Past ~450 ms a transition starts to feel slow on a phone. |
| `ambient` | 3200 ms | The orb's breathing | A loop that never ends must be slow enough to become background, or it reads as an alarm. |
| `shimmer` | 1400 ms | One sweep across a loading block | Fast enough to say "working", slow enough not to strobe. |
| `spin` | 1100 ms | One turn of the loading orbit | One turn per second is the slowest speed that still reads as progress. |

### Curves — `Motion.ease`

| Token | Cubic bezier | Used for | Why |
| --- | --- | --- | --- |
| `standard` | `(0.2, 0, 0, 1)` | Entrances that stay on screen, colour and state changes | Starts moving immediately, lands softly. The default when nothing else is claimed. |
| `decelerate` | `(0, 0, 0, 1)` | Anything arriving from off-screen | Fast first, gentle last: the shape of a thing coming to rest. |
| `accelerate` | `(0.3, 0, 1, 1)` | Exits only | Gentle first, fast last: a thing leaving, already read. Never used for something the person still has to read. |
| `emphasizedDecelerate` | `(0.05, 0.7, 0.1, 1)` | A large surface arriving: sheet, screen | Bigger surfaces need a longer, softer landing than a card. |
| `emphasizedAccelerate` | `(0.3, 0, 0.8, 0.15)` | A large surface leaving | Same reasoning in reverse. |
| `overshoot` | `(0.34, 1.3, 0.64, 1)` | Spring back after a press | 30% past the target: enough to feel alive, not enough to look like a toy. |
| `linear` | — | Loops and clocks only | An eased loop reads as a stutter, because the seam is audible to the eye. |

### Distances — `Motion.distance` (dp)

| Token | Value | Used for |
| --- | --- | --- |
| `xs` | 4 | The settle after a value changes |
| `sm` | 8 | A chip, label or row arriving; exits |
| `md` | 16 | The default entrance for a card, row or bubble |
| `lg` | 24 | A panel or an empty state arriving |
| `xl` | 32 | Reference only: sheets and screens travel their own height, not a token |

Distances are deliberately small. A card that flies a third of the screen reads as a slide show; a card
that moves 16dp reads as the surface settling. This is also what keeps the app feeling premium instead of
animated for its own sake.

### Stagger — `Motion.stagger`

| Token | Value | Why |
| --- | --- | --- |
| `stepMs` | 40 ms | Fast enough that a list of five is done in 200 ms, slow enough that the eye reads the order. |
| `limit` | 6 | Row seven onward arrive with row six. Otherwise the bottom of a long list waits a second for its turn, which feels broken. |

### Scales — `Motion.scale`

| Token | Value | Used for |
| --- | --- | --- |
| `press` | 0.97 | A pressed button. More than 3% looks broken; less is invisible. |
| `enter` | 0.98 | An element growing the last 2% into place |
| `emphasis` | 1.03 | A pulse that draws the eye without moving the layout |

---

## 2. The driver — why not `ValueAnimator`

`motion/MotionPlayer.kt` runs every movement on a `Choreographer` frame loop.

The reason is concrete and it is about this app: **when the phone's animator duration scale is zero, a
`ValueAnimator` finishes instantly.** Dalil is used with the screen off, in kiosk-like setups, and on
phones where developer options or accessibility have animations off. With `ValueAnimator`, an entrance
would snap to its end state, a state transition would jump, and anything that relied on a frame callback
would look broken rather than fast.

Driving frames ourselves gives three things `ValueAnimator` does not:

- the same behaviour at any animator scale,
- a movement that is a pure function of progress, so it can be photographed at any instant (section 5),
- one movement per view, enforced. A second movement on the same view takes it over, because two
  animators fighting over `translationY` is how a UI starts to jitter.

`MotionPolicy` decides whether movement is allowed at all:

| Situation | Behaviour |
| --- | --- |
| Animations on (scale ≥ 1) | Everything plays, stretched by the person's own scale if they slowed the phone down. |
| Animations off (scale = 0) | Entrances, exits and transitions jump straight to their end state. The person asked for no movement, not for a half-finished screen. |
| Animations off, ambient loop | The orb's breathing, the shimmer and the loading orbit keep running. They are the only signal that the assistant is alive and working; freezing them turns "working" into "hung". |

---

## 3. The library

`motion/MotionEffects.kt` (movements) and `motion/MotionViews.kt` (views that draw their own movement).

| Movement | Fires when | Duration / curve | What it does | Reason |
| --- | --- | --- | --- | --- |
| `enter()` | A card, row, bubble or panel appears | 220 / `decelerate` | Rises 16dp, grows from 98%, fades in | Fade alone looks cheap; travel alone looks like a slide deck. The three together read as a surface settling. |
| `exit()` | An element is removed | 150 / `accelerate` | Falls 8dp, shrinks to 98%, fades out | The eye has already read it; it only needs to see it go. |
| `sheetIn()` / `sheetOut()` | A bottom sheet opens or closes | 420 / `emphasizedDecelerate`, 220 / `emphasizedAccelerate` | Travels its own height, fades from 35% | Proportional on every phone, because the distance is the sheet's own height. |
| `screenIn()` / `screenOut()` | Moving between screens | 420 / `standard`, 220 / `standard` | Fades up from 98.5% | No shared-element gymnastics, so it cannot break on a layout the transition does not know. |
| `pressDown()` / `pressUp()` | A finger touches / lifts | 90 / `standard`, 150 / `overshoot` | 3% squeeze, spring back | The whole difference between a button that looks alive and a picture of a button. |
| `pulse()` | "Look here": assistant starts listening, a badge arrives | 420 / breath shape | Grows to 103% and returns | Draws the eye without moving the layout, so it can run on a row inside a list. |
| `stateChange()` | A value changes under the eye | 150 / `standard` | Alpha dips 18% and settles | Swapping a number instantly reads as a glitch. |
| `tapPulse()` | The assistant taps the screen | 420 / `decelerate` | A ring spreads from the tap point and fades | The touch mark of the new Dalil cursor. The old paper plane left a trail and sparkles; a ring says the same thing with one shape and points exactly where the tap landed. |
| `staggerDelay(i)` | Items arriving together | 40 × i, capped at 6 | Delays each item | Order becomes legible without the list taking a second to appear. |
| `ShimmerView` | A block is still loading | 1400 / `linear`, looping | A light band crosses the block | Says "this is where your content will be" instead of "wait", which is the calmer message. |
| `LoadingOrbit` | Work is running | 1100 / `linear`, looping | Three dots orbit, back ones smaller and dimmer | Depth without a 3D transform; one turn per second is the slowest that still reads as progress. |
| `MotionTransitions.fadeThrough()` | Content replaced in one container | exit 150 + enter 220, offset 75 ms | Old leaves, new arrives | Written on the same player because many of Dalil's surfaces are windows the transition framework does not own (accessibility overlay, system dialog). |

### Using them

```kotlin
// An element arriving
card.motionEnter()

// A list arriving in order
column.motionStaggerEnter()

// A button that answers the finger
button.motionPressFeedback()

// The assistant's touch mark, on a ring view placed where it tapped
ring.motionTapPulse()

// Content changing in place
label.motionStateChange { label.text = "تم" }
```

`motionPressFeedback()` installs a touch listener that returns `false`, so click listeners, ripples and
long presses keep working exactly as before. It refuses to install twice on the same view.

---

## 4. Audit of the animations that were already in the app

Scanned the whole module for `animate*`, `ValueAnimator`, `ObjectAnimator`, `setDuration`, `tween`,
`spring`, `rotation`, `Interpolator`, `postInvalidateOnAnimation`. Nine animation sites in five files.

### Keep, unchanged

| Site | What it is | Verdict |
| --- | --- | --- |
| `ink/InkView.kt` `advance()` | Plays the assistant's drawing stroke by stroke. Duration derived from how much ink is queued, linear, capped at 24 s. | **Keep.** The timing is the content: the drawing has to be paced like a hand. An eased curve here would make the pen accelerate between strokes, which is wrong. Its `interpolator = null` is deliberate. |

### Keep, move onto the tokens (no visible change)

| Site | What it is | Verdict |
| --- | --- | --- |
| `ink/GuideMark.kt` `drawMark()` reveal | A 260–900 ms `DecelerateInterpolator` path reveal for the circle/underline mark. | **Keep, re-time from tokens.** The curve is already the right one; the numbers should be `Motion.ms.short`–`emphasized` and `Motion.ease.decelerate` so the mark and a card entrance cannot drift apart. |
| `Overlay.kt` pill state cross-fade | Colour and width animate between assistant states with `DecelerateInterpolator(1.6)`, glyph fades on its own shorter clock. | **Keep, move to `Motion.ms.standard` + `Motion.ease.standard`.** This is the single most important transition in the app (idle → listening → working); it must share the house curve. |
| `LogoOrb.kt` breathing glow | 3400 ms infinite reverse loop, linear. | **Keep, move to `Motion.ms.ambient`.** It is the app's "alive" signal and it already respects the animator scale. |
| `Overlay.kt` cursor `flyTo()` | 140 ms `DecelerateInterpolator` cursor flight with a tilt that peaks mid-way. | **Keep the flight, re-time to `Motion.ms.short` + `Motion.ease.decelerate`.** The tilt peaking at the middle is correct: it reads as momentum. |

### Change

| Site | What it is | Verdict |
| --- | --- | --- |
| `Overlay.kt` press feedback | 200 ms `OvershootInterpolator(2.3)` on the cursor, plus sparkles at the tap point. | **Change.** 2.3 overshoot is a bounce; the design language is premium and subtle. Replace with `pressDown`/`pressUp` (90 + 150 ms, `overshoot` at 1.3) and `tapPulse()` for the touch mark. Drop the sparkles: colour confetti at the tap point is the "cheap futuristic" look the brief rules out. |
| `LogoOrb.kt` `pulse()` | 700 ms linear ring when a message is sent. | **Change.** Linear makes the ring travel at constant speed and then vanish, which reads as mechanical. Use `tapPulse()` at `emphasized` with `decelerate`, and let the ring fade out rather than cut. |

### Remove

| Site | What it is | Verdict |
| --- | --- | --- |
| `DiveTheme.kt` `DiveCloudView.spin()` | A 680 ms `OvershootInterpolator(1.25)` 360° rotation on tap. | **Remove.** A full 360° spin with overshoot is the one movement in the app that exists for its own sake: it carries no state, and a spinning object is exactly the "random rotation" the brief forbids. Replace with a 3% press squeeze (`pressDown`/`pressUp`) and the orb's existing light sweep, which already says "I felt that" without spinning. |
| `Overlay.kt` cursor trail | Up to 12 recorded trail points behind the cursor. | **Remove with the plane.** The plane pointer is being replaced by the new identity cursor; a trail is a second, competing mark. `tapPulse()` gives one clear touch mark instead. |

### Out of scope, deliberately untouched

`tinyasr/` (speech recognition), the chat surface, and the voice/TTS paths. Their timing is tuned against
latency budgets measured on the phone, and changing it would change behaviour, not just looks.

---

## 5. Reviewing motion in a pull request

Nobody can see a tween run in a diff, so every movement is a pure function of progress
(`MotionSpec.apply(view, fraction)`) and the screenshot tests photograph it at 0, 0.5 and 1.

```bash
./gradlew :app:testDebugUnitTest --tests '*MotionScreenshotsTest*' -Proborazzi.test.record=true
# PNGs: app/build/outputs/roborazzi/
```

Robolectric renders the real views with real resources; Roborazzi writes the PNGs. The test file is
`android/app/src/test/java/com/youssefhossam/dalil/motion/MotionScreenshotsTest.kt`.

---

## 6. Mapping to the assistant's voice states

The design reference names seven states. Motion's part in each:

| State | Motion |
| --- | --- |
| Idle | The orb breathes (`ambient`). Nothing else moves. |
| Listening | `pulse()` on the orb as the mic opens; the waveform is drawn by the view, not animated by the library. |
| Processing | `LoadingOrbit` or `ShimmerView` where the answer will appear. |
| Executing | `tapPulse()` at each point the assistant touches, so the person can follow what it is doing. |
| Speaking | No library movement: the waveform is the state. Entrances are suppressed while audio plays. |
| Completed | `stateChange()` on the result, then `exit()` once it has been read. |
| Failed / permission | `enter()` on the message with `Motion.distance.sm`, never a shake or a flash: a refusal is information, not an alarm. |

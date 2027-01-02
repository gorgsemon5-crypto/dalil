---
version: alpha
name: Dalil
description: Dalil's identity, from the identity kit of 31 December 2026. Warm ivory paper, deep ink, one loud emerald, brass for touch only. Dalil is a voice-first phone assistant, not a chat app.
colors:
  brand:
    emerald-900: "#063A2C"
    emerald-700: "#0B7F5F"
    emerald-500: "#0E9C74"
    emerald-300: "#5FCFA8"
    emerald-50: "#E7F5EF"
    primary: "#0E9C74"
    primary-strong: "#0B7F5F"
    primary-deep: "#063A2C"
    primary-soft: "#E7F5EF"
    accent: "#5FCFA8"
  brass:
    deep: "#8A6A38"
    base: "#B08A4F"
    soft: "#E4D3B4"
  ink:
    primary: "#0B0F14"
    secondary: "#46525C"
    muted: "#7E8894"
    faint: "#C9CFD6"
    on-brand: "#FFFFFF"
  surface:
    page-top: "#EEEBE2"
    page: "#F7F5F0"
    page-bottom: "#FFFFFF"
    card: "#FFFFFFFF"
    field: "#FFEEEBE2"
    tile: "#EEEBE2"
    line: "#E3DED2"
  border:
    hairline: "#140B0F14"
    strong: "#260B0F14"
  status:
    success: "#1E8E5F"
    warning: "#B57614"
    error: "#C0392B"
    info: "#4A5A66"
    success-soft: "#1A1E8E5F"
    warning-soft: "#1AB57614"
    error-soft: "#1AC0392B"
    info-soft: "#1A4A5A66"
  notif:
    gradient-top: "#F7F5F0"
    gradient-bottom: "#FFFFFF"
  dark:
    brand:
      primary: "#0E9C74"
      primary-strong: "#5FCFA8"
      primary-deep: "#063A2C"
      primary-soft: "#0C2C26"
      accent: "#5FCFA8"
    brass:
      deep: "#8A6A38"
      base: "#B08A4F"
      soft: "#E4D3B4"
    ink:
      primary: "#F2F3F5"
      secondary: "#AEB6BE"
      muted: "#8B949E"
      faint: "#4A525B"
      on-brand: "#FFFFFF"
    surface:
      page-top: "#1E242A"
      page: "#0A0C0E"
      page-bottom: "#14181C"
      card: "#FF14181C"
      field: "#FF1E242A"
      tile: "#1E242A"
      line: "#2A3138"
    border:
      hairline: "#33F2F3F5"
      strong: "#4DF2F3F5"
    status:
      success: "#35D491"
      warning: "#E8A030"
      error: "#DA6458"
      info: "#A0AFBA"
      success-soft: "#2635D491"
      warning-soft: "#26E8A030"
      error-soft: "#26DA6458"
      info-soft: "#26A0AFBA"
    notif:
      gradient-top: "#14181C"
      gradient-bottom: "#0A0C0E"

typography:
  family:
    arabic:
      fontFamily: IBM Plex Sans Arabic
      lineHeight: 1.18
      letterSpacing: 0em
      weights: [400, 500, 600]
  scale:
    caption:
      fontSize: 11px
      fontWeight: 400
      lineHeight: 1.3
    label:
      fontSize: 12.5px
      fontWeight: 500
      lineHeight: 1.25
    body-sm:
      fontSize: 13.5px
      fontWeight: 400
      lineHeight: 1.35
    body:
      fontSize: 14.5px
      fontWeight: 400
      lineHeight: 1.35
    body-strong:
      fontSize: 14.5px
      fontWeight: 600
      lineHeight: 1.35
    title:
      fontSize: 16px
      fontWeight: 600
      lineHeight: 1.3
    heading:
      fontSize: 20px
      fontWeight: 600
      lineHeight: 1.25
    display:
      fontSize: 28px
      fontWeight: 600
      lineHeight: 1.15
      letterSpacing: 0em

rounded:
  sm: 11px
  md: 16px
  lg: 24px
  pill: 999px

spacing:
  xxs: 2px
  xs: 4px
  sm: 8px
  md: 12px
  lg: 16px
  xl: 20px
  xxl: 24px
  xxxl: 32px
  icon:
    sm: 16px
    md: 20px
    lg: 24px
    xl: 32px
    orb: 184px

motion:
  press:
    duration: 120ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  enter:
    duration: 220ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  state:
    duration: 260ms
    timingFunction: cubic-bezier(0.4, 0, 0.2, 1)
  spin:
    duration: 680ms
    timingFunction: cubic-bezier(0.34, 1.56, 0.64, 1)
  orb:
    duration: 3800ms
    timingFunction: linear

components:
  card:
    backgroundColor: "{colors.surface.card}"
    textColor: "{colors.ink.primary}"
    rounded: "{rounded.lg}"
    border: "1px {colors.surface.line}"
    shadow: "0 6px 20px rgba(11, 15, 20, 0.06)"
  field:
    backgroundColor: "{colors.surface.field}"
    textColor: "{colors.ink.primary}"
    rounded: "{rounded.md}"
    border: "1px {colors.border.hairline}"
  button-primary:
    backgroundColor: "{colors.brand.primary-strong}"
    textColor: "{colors.ink.on-brand}"
    rounded: "{rounded.pill}"
    height: "48px"
  button-quiet:
    backgroundColor: "{colors.surface.card}"
    textColor: "{colors.ink.primary}"
    rounded: "{rounded.pill}"
    border: "1px {colors.border.strong}"
  badge:
    backgroundColor: "{colors.brand.primary-soft}"
    textColor: "{colors.brand.primary-deep}"
    rounded: "{rounded.sm}"
    padding: "{spacing.xs} {spacing.sm}"
  status-dot:
    success: "{colors.status.success}"
    warning: "{colors.status.warning}"
    error: "{colors.status.error}"
    info: "{colors.status.info}"
    size: "8px"
  notification-card:
    backgroundColor: "{colors.notif.gradient-top}"
    textColor: "{colors.ink.primary}"
    rounded: "{rounded.lg}"
    shadow: "0 4px 16px rgba(11, 15, 20, 0.10)"
  orb:
    size: "{spacing.icon.orb}"
    idle: "{colors.ink.muted}"
    listening: "{colors.brand.primary}"
    processing: "{colors.brand.accent}"
    executing: "{colors.brass.base}"
    speaking: "{colors.brand.primary}"
    completed: "{colors.status.success}"
    failed: "{colors.status.error}"
---
## Dalil Orb identity (2027)

Dalil is a **voice-first mobile assistant**, not a chat application. Its signature visual is the living Orb:
a refined luminous sphere that responds to listening, processing, executing, speaking, completion, and errors.
The Orb is the product's recognizable presence; it is not a profile avatar and should never be duplicated inside
the chat or command field.

The surrounding interface follows the existing identity kit above: **warm paper, deep ink, one emerald accent,
and brass only for small tactile details**. The application supports System, Light, and Dark appearance. The
home screen is a hybrid voice cockpit: the Orb remains central, while a concise greeting/status, a small set of
useful shortcuts, a recent-activity preview, and minimal navigation make the assistant practical without turning
the screen into a dashboard.

Keep the Orb expressive but restrained. Its material may use subtle translucency, internal light, and organic
motion; the rest of the interface stays matte and quiet. Do not add a generated nebula, violet/cyan palette,
neon, or decorative glass cards. All state changes must be connected to real assistant state, never simulated.


# Dalil

Dalil is a phone assistant you talk to. It hears a request, looks at the screen, taps and types,
and reports back. The identity has to say that: quiet, warm, precise, and one thing that is alive.

The system is built from one rule and one picture. The rule: **warm paper, deep ink, one loud
emerald, brass for touch only.** The picture: the new mark, the «د» built as one rounded stroke.

## Where the values live

| Layer | File | Role |
| --- | --- | --- |
| Tokens | `android/app/src/main/res/values/colors.xml` | The only place a colour is defined. |
| Tokens, dark | `android/app/src/main/res/values-night/colors.xml` | Same names, dark values. |
| Kotlin mirror | `DalilPalette` in `DalilTheme.kt` | The same values for code that paints on a `Canvas`, where a resource lookup is not available. |
| Guard | `DalilTokensTest` | Fails the build when the mirror and the XML disagree, when a token has no dark value, or when the paper rule breaks. |

A screen never writes a hex value. It asks for `@color/text_primary` in XML, or `DalilPalette.INK`
in code. Change a colour in `colors.xml` first; the test names every Kotlin constant that has to
follow.

## Colors

### The one loud colour

**`brand.emerald-500 #0E9C74`** is the brand, and it is the only saturated colour in the app. It is
the mark, the microphone when it is live, focus rings, and the one call to action on a screen.

It is *not* a text colour on ivory: 3.2:1. When the emerald has to carry words, the value drops to
**`brand.primary-strong #0B7F5F`** (4.6:1 on canvas, and white on it is 5.0:1). That is why
`button-primary` is filled with `primary-strong` and not with `primary`: a 16sp white label on
`primary` would fail AA at 3.5:1.

The ramp `emerald-900 … emerald-50` is the kit's: 900 for pressed states, 700 for text and buttons,
500 for the mark, 300 for highlights on dark, 50 for washes and selected rows.

### Brass

**`brass.base #B08A4F`** is for touch only: a badge outline, a small ornament, the executing state's
ring. Never a background, never a button fill, never body text (2.9:1 on canvas). When brass has to
carry a word it is **`brass.deep #8A6A38`** (4.6:1).

### Ink

- **`ink.primary #0B0F14`** — deep ink, not black. 17.6:1 on canvas. Body, headings, the assistant's
  answers.
- **`ink.secondary #46525C`** — the second voice on a screen: values, timestamps, subtitles. 7.4:1.
- **`ink.muted #7E8894`** — hints, placeholders, disabled glyphs. 3.3:1: graphics and large text only,
  never a paragraph.
- **`ink.faint #C9CFD6`** — dividers and dead glyphs. Decoration.

### Paper

- **`surface.page #F7F5F0`** — the canvas. Warm ivory, never pure white. This one decision is most of
  the "expensive paper" feeling: a white page reads as a form, an ivory page reads as a sheet.
- **`surface.card #FFFFFF`** — the only pure white in the app, and only for something raised. If a
  card is not above the page, it is not white.
- **`surface.field #EEEBE2`** — a sunken field inside a raised surface.
- **`surface.page-top #EEEBE2` / `page-bottom #FFFFFF`** — the page's two ends, so a long scroll has a
  faint fall of light without a gradient band.
- **`surface.line #E3DED2`** — the hairline drawn on paper.
- **`border.hairline #140B0F14`** (8% ink) groups without drawing attention. **`border.strong
  #260B0F14`** (15%) is a border that carries meaning, like a focused field or a quiet button.

### Status

All four are muted, so an error never looks like a siren on warm paper.

| Token | Value | On canvas | Use |
| --- | --- | --- | --- |
| `status.success` | `#1E8E5F` | 3.8:1 | dot, icon, 16sp bold |
| `status.warning` | `#B57614` | 3.5:1 | dot, icon, banner edge |
| `status.error` | `#C0392B` | 5.0:1 | safe as text |
| `status.info` | `#4A5A66` | 6.5:1 | safe as text |

Because success and warning are under 4.5:1, a *message* about them is `ink.primary` on the matching
`status.*-soft` background, not coloured text. Colour carries the meaning at a glance; ink carries
the sentence.

### Dark

Dark is the same system at night, not a filter over the light one:

- **`surface.page #0A0C0E`**, with three steps above it: `page-bottom #14181C`, `page-top #1E242A`,
  `surface.line #2A3138`. Depth in dark comes from steps, not shadows.
- **`ink.primary #F2F3F5`** (17.6:1), `ink.secondary #AEB6BE` (8.7:1), `ink.muted #8B949E` (5.8:1).
- The emerald stays `#0E9C74` because on `#14181C` it reads at 5.1:1; where it has to carry text it
  moves to **`brand.primary-strong #5FCFA8`** (9.3:1). Brass stays `#B08A4F` (5.6:1 on a card).
- Status colours lift to `#35D491 / #E8A030 / #DA6458 / #A0AFBA`, the same hues at a lightness that
  survives a dark background (5.0–9.3:1).

Dark mode is a first-class scheme in the tokens and in this document. The screens are not wired to it
yet: the app still forces the light theme (`Theme.Material3.Light` plus `applyLightEdgeToEdge`), so
turning it on is the next step, not a redesign.

## Typography

One face: **IBM Plex Sans Arabic** (OFL, bundled in `res/font/`, credited in `NOTICE.md`). Plex
was drawn for interfaces: a low-contrast grotesque with a large x-height, real Arabic coverage, and
a voice that reads as engineering rather than calligraphy. On a screen of warm paper it is the one
modern note.

Three weights, and no more:

- **400 Regular** — body, the assistant's answers, everything the user reads at length.
- **500 Medium** — labels, buttons, tabs: a half-step up for something you can press.
- **600 SemiBold** — titles and headings. There is no 700 on purpose; a 700 request resolves to
  600, so nothing on the screen shouts.

Tracking is zero. Arabic joins letters; added letter-spacing pulls the joins apart and makes a
careful typeface look broken. Line height stays 1.18 because Arabic sits tall above and below the
baseline and needs the air (`Dalil.TextView`).

The scale comes from the sizes the app already uses: 11, 12.5, 13.5, 14.5, 16, 20, 28. Existing
screens keep their sizes; the scale is what new work snaps to.

Rules: numbers in English digits, never Arabic-Indic. Right-aligned in Arabic, left-aligned in
English. The assistant's own answer is `body` at `ink.primary`; the user's request is `body` at
`ink.secondary`, so the screen reads as a conversation without bubbles.

## Rounded

- **`sm 11px`** — badges, the small pill in a notification.
- **`md 16px`** — fields and inner blocks.
- **`lg 24px`** — cards and sheets.
- **`pill 999px`** — buttons, chips, the floating bubble.

The mark's own stroke is fully rounded; nothing in the UI should have a sharp corner except a
full-bleed media edge.

## Spacing

A 4px grid, with 2px for optical nudges inside a line of text. Icons are 16/20/24/32 on a 24 grid
with 1.8px strokes, which is the kit's icon set. The orb is 184dp.

Negative space is the point: the main screen is one assistant element, one greeting, three suggested
commands and the nav. Nothing else gets to live there.

## Motion

- **`press 120ms`** — a tap has to feel like it landed.
- **`enter 220ms`** — a card or sheet arriving.
- **`state 260ms`** — a change between voice states. This is the most important one: the orb has to
  move between idle, listening, processing, executing, speaking, completed and failed without a cut,
  and each state is a colour change plus a change in the motion of the waveform, not a new widget.
- **`spin 680ms`** with an overshoot — the orb's reply to a tap.
- **`orb 3800ms`, linear** — the idle breath. Slow enough that you only notice it if you look.

Voice states, in tokens: idle `ink.muted`, listening `brand.primary`, processing `brand.accent`,
executing `brass.base`, speaking `brand.primary`, completed `status.success`, failed `status.error`.
Listening and speaking differ by motion, not by hue, so the user never has to decode two greens.

## Icons

24dp grid, 1.8dp stroke, round caps and joins, `currentColor` from the kit, drawn on `ink.primary`
or `ink.secondary`. Never filled, never two-tone, never emerald unless the icon *is* the action.

## Components

The theme builds the shapes above: `dalilCardDrawable` (card), `dalilFieldDrawable` (field),
`dalilGradientPill` (button-primary), `dalilQuietPill` (button-quiet), `dalilBadgeDrawable` (badge).
A caller that passes nothing gets the identity.

The orb (`DalilCloudView`) draws the mark, a halo that follows the voice state, and a waveform while
listening. It is the one element allowed to move on its own.

## Rules

1. No hex value outside `colors.xml`. A screen that needs a colour needs a token, and the token needs
   a reason.
2. A component asks for a role (`ink.primary`, `surface.card`), never a step (`emerald-500`). Steps
   build roles.
3. Pure white is a surface, not a page.
4. Emerald is one colour, not a palette of greens. If two emeralds are on a screen, one of them is
   wrong.
5. Contrast floor: 4.5:1 for text, 3:1 for large text, graphics and meaningful borders.
6. No gradients as decoration, no glassmorphism, no neon, no card grids. Depth is paper, a hairline
   and one soft shadow.
7. Every token gets a dark value, even before the screens use it.

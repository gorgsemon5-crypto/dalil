---
version: alpha
name: Dalil
description: Dalil's identity, measured from the app icon (android/app/src/main/res/drawable-nodpi/blob.png). A glass-blue orb with a paper glider: deep navy ink, one royal blue, one warm bloom, and white paper.
colors:
  brand:
    blue-50: "#DDF0F9"
    blue-100: "#B7D3F1"
    blue-200: "#94D9FD"
    blue-300: "#78C0F8"
    blue-400: "#569CF7"
    blue-500: "#3A71DC"
    blue-600: "#1B50D3"
    blue-700: "#214DB2"
    blue-800: "#0F2C84"
    blue-900: "#082888"
    blue-950: "#021758"
    primary: "#1B50D3"
    primary-strong: "#082888"
    primary-soft: "#1A1B50D3"
    accent: "#78C0F8"
    warm: "#B9825F"
  ink:
    primary: "#021758"
    secondary: "#0F2C84"
    muted: "#3A71DC"
    on-brand: "#FFFFFF"
  surface:
    page-top: "#B7D3F1"
    page: "#DDF0F9"
    page-bottom: "#EFF0F7"
    card: "#DCFFFFFF"
    field: "#EEFFFFFF"
    tile: "#EFF0F7"
  border:
    hairline: "#1A082888"
    glass: "#80FFFFFF"
  status:
    success: "#0D9488"
    warning: "#A7511B"
    error: "#AE293D"
    success-soft: "#1A0D9488"
    warning-soft: "#1AA7511B"
    error-soft: "#1AAE293D"
  notif:
    gradient-top: "#DDF0F9"
    gradient-bottom: "#FFFFFF"
  dark:
    brand:
      primary: "#5898ED"
      primary-strong: "#6DB3F2"
      primary-soft: "#335898ED"
      accent: "#94D9FD"
      warm: "#E28850"
    ink:
      primary: "#EFF0F7"
      secondary: "#B7D3F1"
      muted: "#78C0F8"
      on-brand: "#FFFFFF"
    surface:
      page-top: "#0F2C84"
      page: "#082888"
      page-bottom: "#021758"
      card: "#DC0F2C84"
      field: "#EE0F2C84"
      tile: "#0F2C84"
    border:
      hairline: "#33B7D3F1"
      glass: "#4DB7D3F1"
    status:
      success: "#14B8A6"
      warning: "#E28850"
      error: "#DC6A7B"
      success-soft: "#2614B8A6"
      warning-soft: "#26E28850"
      error-soft: "#26DC6A7B"
    notif:
      gradient-top: "#0F2C84"
      gradient-bottom: "#021758"

typography:
  family:
    arabic:
      fontFamily: Noto Naskh Arabic
      lineHeight: 1.18
      letterSpacing: 0.012em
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
      fontWeight: 700
      lineHeight: 1.25
    display:
      fontSize: 28px
      fontWeight: 700
      lineHeight: 1.15
      letterSpacing: -0.01em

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
    border: "1px {colors.border.glass}"
    shadow: "0 8px 24px rgba(2, 23, 88, 0.10)"
  field:
    backgroundColor: "{colors.surface.field}"
    textColor: "{colors.ink.primary}"
    rounded: "{rounded.md}"
    border: "1px {colors.border.hairline}"
  button-primary:
    backgroundColor: "{colors.brand.primary}"
    textColor: "{colors.ink.on-brand}"
    rounded: "{rounded.pill}"
    height: "48px"
  button-quiet:
    backgroundColor: "{colors.surface.field}"
    textColor: "{colors.ink.secondary}"
    rounded: "{rounded.pill}"
    border: "1px {colors.border.hairline}"
  badge:
    backgroundColor: "{colors.brand.primary-soft}"
    textColor: "{colors.brand.primary-strong}"
    rounded: "{rounded.sm}"
    padding: "{spacing.xs} {spacing.sm}"
  status-dot:
    success: "{colors.status.success}"
    warning: "{colors.status.warning}"
    error: "{colors.status.error}"
    size: "8px"
  notification-card:
    backgroundColor: "{colors.notif.gradient-top}"
    textColor: "{colors.ink.primary}"
    rounded: "{rounded.lg}"
    shadow: "0 4px 16px rgba(2, 23, 88, 0.12)"
  orb:
    size: "{spacing.icon.orb}"
    idle-halo: "rgba(27, 80, 211, 0.33)"
    live-halo: "rgba(13, 148, 136, 0.33)"
    alert-halo: "rgba(217, 63, 65, 0.33)"
    sweep: "rgba(255, 255, 255, 0.35)"
---

# Dalil

Dalil is a phone assistant that listens, looks at the screen and does the work. Its identity comes
from one picture: the app icon, `android/app/src/main/res/drawable-nodpi/blob.png`. That file is the
source of every colour in this document. Nothing here was picked by eye.

The icon is a six-lobed glass blob, lit from the top left, filled with a royal blue that sinks to a
deep navy at the bottom right, with a warm bloom in that corner, a white paper glider inside, and a
white swoosh behind it. The system reads that as: **navy ink, one blue, one warm accent, white paper.**

## Where the values live

| Layer | File | Role |
| --- | --- | --- |
| Tokens | `android/app/src/main/res/values/colors.xml` | The only place a colour is defined. |
| Tokens, dark | `android/app/src/main/res/values-night/colors.xml` | Same names, dark values. |
| Kotlin mirror | `DalilPalette` in `DalilTheme.kt` | The same values for code that paints on a `Canvas`, where a resource lookup is not available. |
| Guard | `DalilTokensTest` | Fails the build when the mirror and the XML disagree, or when a token has no dark value. |

A screen never writes a hex value. It asks for `@color/text_primary` in XML, or `DalilPalette.INK` in
code. When a colour changes, it changes in `colors.xml` first, and the test tells you every Kotlin
constant that has to follow.

## Colors

### How they were measured

`blob.png` is 1024×1024 RGBA. Every opaque pixel (alpha > 200) was sampled, then clustered with
k-means (k = 12) to find the colours the icon actually spends its area on, then sampled again by
region (centre, four rings, top and bottom strips, the corner bloom) to see how the glass moves from
light to dark. The ramp below is read off the lightness percentiles of the blue pixels.

What the measurement said: 78% of the icon is one blue family at hue 220°; the glass runs from
`#DDF0F9` in the lit top-left corner to `#021758` at the darkest point of the bottom right; the
corner bloom is a single warm hue at 23°, desaturated by sitting over navy (`#B9825F` at the
brightest point of the glow); the paper is white with a slate shadow at `#69869D`.

### Brand blue

`brand.blue-50 … blue-950` is the glass, step by step, each value measured:

- **`blue-600 #1B50D3` — primary.** The royal blue of the glass body, and the colour of anything the
  user is meant to press. 6.7:1 on white, so it carries white text without help.
- **`blue-900 #082888` — primary-strong.** The deep glass, used for pressed states and for the ink of
  the orb. 12.6:1 on white.
- **`blue-950 #021758` — ink.** The darkest pixel in the artwork. Body text, headings, and the dark
  scheme's floor.
- **`blue-300 #78C0F8` — accent.** The lit sheen at the top of the glass. Highlights, dividers on
  brand, the "live" glow.
- **`blue-50/100`** are the page. **`blue-200/400/500/700/800`** fill in the ramp so a screen can ask
  for "one step lighter" without inventing a colour.

### Warm

- **`brand.warm #B9825F`** — the bloom in the lower-right corner of the icon. Decoration and the
  warning family's base. Never body text: 3.3:1 on white.

### Ink and surfaces

- **`ink.primary #021758`** on **`surface.page #DDF0F9`** is 14.1:1.
- **`ink.secondary #0F2C84`** is the second level: subtitles, values, anything under a heading. 12.2:1
  on white.
- **`ink.muted #3A71DC`** is hints, timestamps, disabled labels. 4.6:1 on white, the floor for text.
- **`surface.page-top` → `surface.page` → `surface.page-bottom`** is the page gradient: the lit top of
  the glass, its body, its floor. It is a gradient, not a flat colour, because the icon is.
- **`surface.card` (`#DCFFFFFF`)** is frosted paper at 86% white, so the sky shows through the card
  the way the glider sits inside the glass. **`surface.field`** is 93% for input fields.
- **`border.hairline #1A082888`** is 10% ink: 1dp lines that group without drawing attention.
  **`border.glass #80FFFFFF`** is the specular rim on glass surfaces.

### Status

The icon has no green, and only one warm hue. So:

- **`status.success #0D9488`** is the app's existing teal, kept because the artwork cannot supply a
  green. 3.7:1 on white: a dot, an icon or 16sp bold, never body text. For a success *message*, use
  `status.success-soft` behind `ink.primary`.
- **`status.warning #A7511B`** is the bloom's hue (23°) with saturation raised to 72% and lightness
  dropped to 38%. The icon's own value is a glow blended over navy at 39% saturation; it is not
  readable as text. 5.5:1 on white.
- **`status.error #AE293D`** is the rose that the bloom turns where it meets the navy (measured
  `#997076`, hue 351°), saturated to 62%. 6.6:1 on white.
- **`*-soft`** tokens are the same hues at 10% for backgrounds, dots and chips.

### Dark

The dark scheme is the same tokens with the glass turned inside out: the page is the navy the icon
ends on (`#021758`), cards sit one step up (`#0F2C84`), text is the light cluster the icon uses for
its paper highlights (`#EFF0F7`), and the brand blue brightens to `#5898ED` so it still reads against
navy (4.3:1 on `surface.page`). Same names, so a component written against `{colors.ink.primary}`
works in both.

The app itself is light-only on purpose: the owner asked for no whole-app dark mode yet. The dark
tokens exist so that the surfaces that already follow the system (the notification card) are built
from the same palette, and so that turning dark mode on later is a switch, not a redesign.

## Typography

One face: **Noto Naskh Arabic**, the one Arabic font in the app with full coverage, so no screen falls
back to boxes. Arabic needs more air than Latin, hence `lineHeight: 1.18` and a small positive
`letterSpacing` (both already set in `Dalil.TextView`).

The scale is built from the sizes the app already uses: 11, 12.5, 13.5, 14.5, 16, 20, 28. Existing
screens keep their current sizes; the scale is what new work snaps to, and what old screens move to
when they are touched anyway.

Numbers are always English digits, never Arabic-Indic. Text is right-aligned in Arabic and
left-aligned in English.

## Rounded

- **`sm 11px`** — badges and the small pill in the notification.
- **`md 16px`** — fields and inner blocks.
- **`lg 24px`** — cards and sheets, the "frosted paper" corner.
- **`pill 999px`** — buttons, chips, the floating bubble.

## Spacing

A 4px grid, with 2px for optical nudges inside a line of text. Icons are 16/20/24/32; 24 is the grid
the existing vectors are drawn on. The orb is 184dp, the size at which the artwork's detail survives
at arm's length.

## Motion

- **`press 120ms`** — a tap has to feel like it landed, not like it is thinking.
- **`enter 220ms`** — a card or sheet arriving. Long enough to be seen, short enough not to be waited on.
- **`spin 680ms`** with an overshoot (`cubic-bezier(0.34, 1.56, 0.64, 1)`) — the orb's reply to a tap.
- **`orb 3800ms`, linear** — the idle breathing loop. Slow, because it should be noticed only if you
  look for it.

Motion is the one place where the numbers were already in the code (`DalilCloudView.spin` and its
idle animator) rather than in the artwork; the two tokens above that are new (`press`, `enter`) are
the standard for new work and are not retrofitted across the app yet.

## Components

The component tokens above are the shapes the theme builds: `dalilCardDrawable` (card), `dalilFieldDrawable`
(field), `dalilGradientPill` (button-primary), `dalilQuietPill` (button-quiet), `dalilBadgeDrawable`
(badge). Their defaults are these tokens, so a caller that passes nothing gets the identity.

The orb (`DalilCloudView`) is the one component that is a picture rather than a shape: it draws
`blob.png` at 512px, adds a breathing halo (idle blue, live teal, alert red), a highlight that
travels across the glass once every few turns, and a three-bar waveform when it is listening.

## Rules

1. No hex value outside `colors.xml`. If a screen needs a colour that is not there, it needs a token,
   and the token needs a reason.
2. A component asks for a role (`ink.primary`, `surface.card`), never a step (`blue-600`). The steps
   are for building the roles and for gradients.
3. Every token gets a dark value, even while the app is light-only.
4. Contrast floor: 4.5:1 for body text, 3:1 for large text and graphics, 3:1 for a border that
   carries meaning.
5. Text is never warm. The bloom is decoration and warning, never a reading colour.

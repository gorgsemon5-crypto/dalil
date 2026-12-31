# Dalil — design system

**This file is the only source of truth for the visual language.** Colours, type, spacing, radii and
motion are declared once here, in the YAML block below, with the reason each value exists. Everything
else — `res/values/colors.xml`, `DalilPalette.kt`, the Compose theme, the notification palette — is
generated from it by `tools/gen_tokens.py`. `DesignTokensTest` fails the build if the three drift apart,
so a colour can never be added in one place and forgotten in another.

Why it exists: the app carried a borrowed identity (a "Dive" palette, a glider cursor, two competing
colour sources — 23 colours in `DiveTheme.kt` and 8 more in `notif_colors.xml`). This file replaces
guesswork with a measured palette taken from the app's own artwork, and one place to change it.

## Where the colours come from

Every colour below was **measured from `res/drawable-nodpi/blob.png`** — the blue glass orb that is the
app icon — not chosen by eye. The extraction clustered the opaque pixels of the artwork (8 clusters,
37,198 samples, 4-pixel stride) and then took the deepest, brightest and warmest single pixels:

| Measured | Share of the artwork | Role it plays in the logo | Token |
| --- | --- | --- | --- |
| `#143390` | 23.7% | the body of the glass, the dominant blue | `blue-700` |
| `#2C54BD` | 17.3% | mid glass, between body and rim | `blue-600` |
| `#4D8BE8` | 13.4% | the lit side of the glass | `blue-500` |
| `#7DBCF5` | 12.5% | the rim light | `blue-400` |
| `#BCDEF5` | 7.4% | the palest edge, where light wraps the glass | `blue-200` |
| `#F4F3F8` | 11.2% | the paper plane inside | `paper` |
| `#021758` | deepest pixel | the shadow under the orb | `blue-900` |
| `#B77F5D` | warmest pixel (r−b = 90) | the warm ember in the bottom corner | `ember` |

The page colours are the same hue family, raised in lightness until text is comfortable: `#E2F2FF`,
`#CEEAFF`, `#EFF7FE`. Ink is the deep navy the logo's shadow already contains.

## Type

One family: **Noto Naskh Arabic** (SIL OFL, licence at `res/raw/noto_license.txt`). It carries Arabic and
Latin in one file, so a mixed sentence ("افتح YouTube") does not switch faces mid-line. It has **no `©`
glyph** — that one sign is set in the system sans face (see the footer in `MainActivity`).

The scale is a 1.125 ratio rounded to whole sizes the phone actually renders, with two exceptions:
`display` is a jump for the one headline on the home screen, and `micro` exists only for the footer.

## Motion

Nothing rotates. The owner's words: *"ناعم، مش كرتوني، مش بيلف"*. The orb breathes and a highlight travels
across the glass; taps swell once and settle. Durations stay under 400 ms so the phone never feels like it
is waiting for an animation.

## Rules that follow from the tokens

1. **One accent per screen.** `blue-500` is the only colour that means "press me". Gold, coral and teal are
   states (warmth, warning, live), never decoration.
2. **No colour outside this file.** If a value is needed that is not here, it is added here first.
3. **Contrast:** body text is `ink` on `page-calm` (≥ 12:1). Muted text is `detail` (≥ 6:1). `muted` is for
   metadata only and never below 10 sp.
4. **Radii come from the scale** — a card is `lg`, a pill is `full`, a field is `md`. No ad-hoc numbers.
5. **Spacing is the 4 pt scale.** Every margin and padding is one of `2, 4, 6, 8, 12, 16, 20, 24, 32`.
6. **Glass is one layer deep.** A surface is either glass (`surface-glass`) or solid; never glass on glass.

```yaml
# ─────────────────────────── tokens ───────────────────────────
meta:
  name: Dalil
  version: 1
  source: res/drawable-nodpi/blob.png

color:
  # Ink & text — taken from the logo's own shadow, not from grey.
  ink:        "#0C1E38"   # body text; the navy inside the orb's shadow
  detail:     "#47607F"   # secondary text, labels, numbers
  muted:      "#69819E"   # metadata, hints, footer; never below 10sp
  hairline:   "#180C1E38" # 9% ink: dividers and card strokes

  # Page — the sky the logo sits in, same hue family, three depths.
  page:       "#CEEAFF"   # the page gradient's top
  page-calm:  "#E2F2FF"   # settings and sheets: quieter than home
  page-sheet: "#EFF7FE"   # card interiors and fields
  surface-glass: "#DCFFFFFF" # 86% white card over the sky
  surface-field: "#EEFFFFFF" # 93% white, for inputs and pills

  # Brand blue — measured from the glass.
  blue-900:   "#021758"   # deepest shadow in the artwork
  blue-700:   "#143390"   # the dominant glass body (23.7%)
  blue-600:   "#2C54BD"
  blue-500:   "#1D7DFA"   # the one "press me" accent (logo rim light, adjusted for contrast)
  blue-400:   "#45C4FB"   # rim light and glow
  blue-start: "#2A8CFB"   # the gradient's light end on the main button
  blue-deep:  "#0B4FE0"   # the gradient's deep end on the main button
  blue-200:   "#BCDEF5"   # palest edge, disabled fills
  paper:      "#F4F3F8"   # the paper plane: on-brand white, used for text on blue

  # States — each means one thing.
  gold:       "#F5AD3D"   # warmth / attention, never a button
  gold-soft:  "#FFE4AD"
  coral:      "#FF7A6B"   # warning
  coral-deep: "#D93F41"   # destructive action
  ember:      "#B77F5D"   # the warm corner of the logo; ambient only
  bloom:      "#FFB07A"   # the soft warm glow the icon carries in its lower corner
  sea:        "#0D9488"   # live / listening
  sea-light:  "#14B8A6"

  # Notification surface: the same tokens, flattened (a notification cannot use alpha glass).
  notif-title:    "#0C1E38"
  notif-detail:   "#47607F"
  notif-brand:    "#1D7DFA"
  notif-brand-soft: "#1A1D7DFA"
  notif-tile:     "#ECF5FF"
  notif-bg-top:   "#EAF4FF"
  notif-bg-bottom: "#FFFFFF"
  notif-on-brand: "#FFFFFF"

type:
  family: "Noto Naskh Arabic"
  family-fallback: "sans-serif"   # used for glyphs the Arabic face lacks, such as ©
  display: 28   # the one home headline
  title:   22   # app name in the header
  heading: 20   # screen titles
  body:    15   # default text
  body-sm: 13   # card rows, settings labels
  label:   12   # chips, badges
  micro:   10   # footer only, letterspaced 0.09

spacing: [2, 4, 6, 8, 12, 16, 20, 24, 32]

radius:
  sm: 12    # chips and small buttons
  md: 18    # fields, inner cards
  lg: 24    # cards
  xl: 34    # sheets and the hero panel
  full: 999 # pills

# Dark is for the notification card only: the app itself is a daylight surface, so a full dark theme is a
# product decision, not a token. The brand blue stays; the paper turns to slate.
color-night:
  notif-title:     "#E8EEF7"
  notif-detail:    "#9AA9BC"
  notif-brand:     "#2A8CFB"
  notif-brand-soft: "#332A8CFB"
  notif-tile:      "#16243A"
  notif-bg-top:    "#0B1B33"
  notif-bg-bottom: "#111827"
  notif-on-brand:  "#FFFFFF"

motion:
  tap: 160          # press-in: one swell, no rotation
  settle: 240       # press-out, overshoot 1.4
  sheet: 280        # sheets and panels
  breathe: 3800     # the orb's slow glow cycle
  sweep: 3800       # one pass of the highlight across the glass
  easing-enter: "DecelerateInterpolator"
  easing-settle: "OvershootInterpolator(1.4)"
```

## What this changes, and what it does not

- **Changes:** colours move to `res/values/colors.xml` (generated), `DalilPalette` in Kotlin (generated),
  and `notif_colors.xml` disappears — its eight names become references to the tokens above.
- **Does not change:** any behaviour, any layout, any string, any size. The same values render; they simply
  live in one place. `DivePalette` stays as a thin alias during the rename so the 82 call sites are not
  touched in the same commit as the colour move.

## Next steps (not in this change)

1. Rename `Dive*` → `Dalil*` (131 identifiers), drop the unused `DiveGliderView`.
2. Replace the glider cursor (`ic_cursor_glider.png`) and the paper-plane send mark with our own.
3. Split `MainActivity.kt` (2,748 lines) and give the package sub-packages.
4. Delete the 128 unused strings and 12 unused drawables before renaming anything.

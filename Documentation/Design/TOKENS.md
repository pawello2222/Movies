# Movies — Design Tokens

These are the tokens the SwiftUI implementation mirrors. The source designs are in `project/` (Design canvas files). The canvas uses SF Pro (system font), iOS 18+ layouts and Liquid Glass materials on iOS 26+.

Implement the tokens as one `DesignTokens` namespace (for example `enum Theme { enum Color … enum Spacing … }`). Colors live in the asset catalog with Any/Dark appearances. Views never use literal values.

## Color roles

Prefer system semantic colors where one matches. Use a custom asset only where the brand needs it.

| Role | Light | Dark | SwiftUI |
|---|---|---|---|
| `background` | #FFFFFF | #000000 | `Color(.systemBackground)` |
| `surface` (segmented track, inline error card, skeleton base) | #F2F2F7 | #1C1C1E | `Color(.secondarySystemBackground)` |
| `label` | #000000 | #FFFFFF | `.primary` |
| `secondaryLabel` | #6C6C70 | #A1A1A6 | asset `TextSecondary` (system value is under 4.5:1 on white; named so it doesn't clash with UIKit's generated `secondaryLabel` symbol) |
| `separator` | rgba(60,60,67,.18) | rgba(255,255,255,.14) | `Color(.separator)` |
| `accent` (tint, rating star, primary buttons) | #A85500 | #FFB340 | asset `AccentColor` |
| `onAccent` (text on filled accent buttons) | #FFFFFF | #1F1300 | asset `OnAccent` |
| `accentFill` (tinted secondary buttons) | accent @ 12% | accent @ 16% | `accent.opacity(…)` |
| `favorite` (filled heart) | #E5254B | #FF375F | asset `Favorite` |
| `destructiveFill` (swipe "Remove" action) | #C8102E | #C8102E | asset `Destructive` |
| `skeleton` / `skeletonHighlight` | #EEEEF2 / #F7F7FA | #1C1C1E / #2A2A2D | assets `Skeleton` / `SkeletonHighlight`, plus a shimmer |
| `popover` | #FFFFFF | #2C2C2E | system popover background |
| `playerBackground` / `onPlayer` (trailer letterbox, its spinner) | #000000 / #FFFFFF | #000000 / #FFFFFF | `Color.black` / `Color.white`, like every system video player |

Contrast checks (WCAG AA): `secondaryLabel` 5.2:1 on light background, 8:1 on dark. `accent` on white is 5.3:1, and white on accent is 5.3:1. `onAccent` on dark accent is about 10:1. White on `destructiveFill` is 6.3:1.

Materials:
- Floating chrome uses glass: `.glassEffect()` on iOS 26, `.regularMaterial` on iOS 18–25. This covers the tab bar, the heart buttons on posters, the toolbar buttons on details, the offline capsule and the Limited chip.
- Scroll-edge fade: content fades into `background` under the floating tab bar on iOS 26 (the system scroll edge effect). iOS 18–25 uses the standard material tab bar, which needs no fade.
- Category filter: sits at the top of the list and scrolls away with it, so content never slides underneath. Content fades softly into the navigation bar on iOS 26+ (`scrollEdgeEffectStyle(.soft)`).

## Typography (SF Pro, Dynamic Type)

| Use | Text style | Size / line height (Large) | Weight |
|---|---|---|---|
| Screen title (Movies, Favorites) | `.largeTitle` | 34 / 41 | Bold |
| Details title | `.title` | 28 / 34 | Bold |
| Empty/error state title | `.title2` | 22 / 28 | Bold |
| Section header (Overview) | `.title3` | 20 / 25 | Semibold |
| Favorites row title, button labels | `.headline` / `.body` | 17 / 22 | Semibold |
| Overview body | `.body` | 17 / 22 | Regular |
| Card title, empty-state body, details meta | `.subheadline` | 15 / 20 | Semibold (card), Regular (body) |
| Card meta (year · rating), footers | `.footnote` | 13 / 18 | Regular, `monospacedDigit()` |
| Segmented control | system | 13 | Medium / Semibold selected |
| Tab labels | system | 10 | Semibold |

Card titles clamp to 2 lines. Favorites row titles use 1 line with tail truncation. Every size scales with Dynamic Type. At accessibility sizes the movie grid drops to 1 column.

## Spacing (pt)

`xxs 2 · xs 4 · s 8 · m 12 · l 16 · xl 20 · xxl 24 · xxxl 32 · huge 40`

- Screen margin: 16
- Grid: 2 columns, 12 column gap, 20 row gap, 16 inset
- Card poster → title: 8; title → meta: 2
- Details stack gap: 20; poster hero top: 104 (under the toolbar)
- Bottom content inset: 140, so the last row clears the floating tab bar

## Corner radii (pt)

| Element | Radius |
|---|---|
| Grid poster | 12 (continuous) |
| Details hero poster | 16 |
| Favorites thumbnail | 8 |
| Inline cards (next-page error, details error) | 16–20 |
| Segmented control | track 9, thumb 7 |
| Buttons, chips, status capsule, tab bar | capsule |

## Sizes

- Poster aspect ratio: **2:3** everywhere. Grid poster width is (screen − 32 − 12) / 2, which is 173 pt on a 390 pt screen. Details hero is 216 × 324. Thumbnail is 60 × 90.
- Minimum touch target: 44 × 44. The heart on cards is a 32 pt glass circle inside a 44 pt hit area.
- Primary button height: 50. Secondary/tinted button: 44. Inline retry: 34.

## Motion

| Interaction | Spec |
|---|---|
| List → Details | `matchedTransitionSource(id:in:)` + `.navigationTransition(.zoom(sourceID:in:))`, system spring (~0.45 s), interactive dismiss |
| Details content after landing | opacity 0→1, offset y 12→0, 0.25 s ease-out |
| Favorite toggle | `.symbolEffect(.bounce)` on the heart, `.snappy` (~0.25 s), light haptic (`.sensoryFeedback(.impact(weight: .light))`) |
| Category switch | `.smooth` crossfade of the grid (0.3 s); scroll position resets to top |
| Next page appended | new cells fade in (0.2 s) |
| Skeleton shimmer | 1.2 s linear loop, highlight sweeps left → right |
| Offline capsule / Limited chip | slide + fade in from the edge, `.smooth` 0.35 s |
| Reduce Motion | zoom becomes a crossfade; no shimmer, bounce or offsets |

## Copy conventions

- Errors say what failed and how to recover: "Couldn’t load movies" + "Try Again".
- Degraded states are informational, never alarms: "Offline · Showing saved movies", "Limited".
- Upcoming movies show a release date ("Feb 12, 2027") in place of a rating.
- Ratings show one decimal place on a 10-point scale ("7.8 / 10" on details, "★ 7.8" on cards).

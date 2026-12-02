# Brand assets — EasyChat logo

## Source of truth
- `docs/brand/easychat_logo.png` — the reference mark (1254×1254, white mark on transparent). This is the ONLY raster; it is NOT used in the app.
- `docs/brand/logo-comparison.png` — side-by-side reference vs traced vector.
- `docs/brand/logo_diff.png` — difference image (green = reference only, red = vector only).

## Verified fidelity
Traced the reference PNG with a contour tracer (no external tracing dependency), simplified with Douglas-Peucker, rasterized back and compared:
- **IoU = 0.9953** (requirement ≥ 0.95)
- Reference opaque px: 512,452 ; Vector px: 511,786

## Geometry (1254 px reference canvas)
- Corner radius: large rounded rectangles (~9% of canvas width ≈ 113 px).
- Back bubble (upper-left): outlined ring, stroke ≈ 4% of canvas width (≈ 50 px), outer span ≈ x 135–925, y 160–800. Tail points down-left, tip ≈ (225, 850).
- Front bubble (lower-right): filled rounded rectangle, span ≈ x 405–1140, y 330–890. Tail points down-left, tip ≈ (505, 1050).
- Both tails point the same direction (down-left) with similar size and angle.
- The thin black outline in the PNG (≈ 6 px, ≈ 0.5% of canvas) separates white from white and is NOT part of the mark; in the app it is replaced by a transparent gap between the front bubble and the back outline.

## Vector drawables (all viewport 108×108, scaled from the traced geometry)
All opaque pixels are centered at (54, 54), final bounding box x[29.25, 78.75] y[32.00, 76.00], enclosing radius 29.71 dp.

| File | Purpose | Fill |
|------|---------|------|
| `app/src/main/res/drawable/ic_logo_mark.xml` | In-app mark (OTP badge, login, onboarding, empty states, About) — tinted by the app via `app:tint` | `#FFFFFF` (tinted) |
| `app/src/main/res/drawable/ic_logo_monochrome.xml` | Android 13+ themed-icon monochrome layer (system uses its alpha as mask) | `#FFFFFF` (alpha mask) |
| `app/src/main/res/drawable/ic_stat_logo.xml` | Notification small glyph (FCM + builders) | `#FFFFFF` (alpha mask) |
| `app/src/main/res/drawable/ic_launcher_foreground.xml` | Adaptive/legacy launcher foreground | `#FFFFFF` |
| `app/src/main/res/drawable/splash_logo.xml` | Android 12+ splash animated icon | `@color/splash_mark` |

`ic_logo_mark`, `ic_logo_monochrome` and `ic_stat_logo` share the **same geometry** (paths in `docs/brand/paths_final.json`).

## Safe zone & splash mask
- Adaptive-icon safe zone: central 66 dp of the 108 dp canvas → square [21, 87]². Mark bbox [29.25, 78.75] × [32.00, 76.00] fits with margin.
- Circular safe-zone mask (radius 33 dp): mark enclosing radius 29.71 dp → margin 3.3 dp. Fits.
- Android 12+ splash circular mask: the mark fits inside the circle with margin (computed from the actual bounding box; the mark is wider than tall, so width governs). Splash mark radius 29.71 dp ≤ 33 dp.

## Theme colors (no new hardcoded hex in layouts)
- `values/colors.xml` (light): `<color name="splash_mark">@color/indigo_primary</color>` (#4F46E5)
- `values-night/colors.xml` (dark): `<color name="splash_mark">#FFFFFF</color>`
- Splash mark is therefore indigo on light background, white on dark background.
- Launcher background: `@color/ic_launcher_background` = #4F46E5 (solid app Indigo, does not change with accent).
- Notification color: `@color/my_primary` (accent primary).

## Where the mark is used
- Launcher icon (adaptive + round): foreground = mark (white), background = Indigo, monochrome layer = `ic_logo_monochrome`. Legacy `ic_launcher_foreground` now points to the mark; it does not override the adaptive foreground.
- Android 12+ splash: `windowSplashScreenAnimatedIcon` = `@drawable/splash_logo`, `windowSplashScreenBackground` = `@color/colorBackground`.
- API 26–30 splash: `windowBackground` = `@drawable/splash_background` (mark centered on `colorBackground`).
- In-app: OTP screen badge (`ic_logo_mark`, tinted `?attr/colorPrimary`). No raster image is used in-app.
- Notification: `ic_stat_logo` as `default_notification_icon` (manifest) and in `FCMNotificationService`, color = `my_primary`.

## Removed (previous logo drawables)
Deleted: `ic_brand_mark.xml`, `splash_brand.xml`, `splash_animated_icon.xml`, `ic_notification_small.xml`, and `easychat_logo.png` from `res/` (source PNG now lives only in `docs/brand/`). Grepped `app/src/main` — zero remaining references to the old names.

## Play Store icon (512×512)
- `docs/brand/play-store-icon-512.png` — white mark on the Indigo (#4F46E5) background, mark scaled to fit inside the inscribed circle (enclosing radius 211 px ≤ 256 px) so it is never clipped by circular/squircle masks.
- To re-export: regenerate from `docs/brand/contours.json` at 512×512 on #4F46E5, scaling the mark so its enclosing radius ≈ 0.82 × 256 px.

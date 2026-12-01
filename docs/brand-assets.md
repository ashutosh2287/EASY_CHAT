# Brand assets

## Overlapping-bubbles mark

- Source of truth: `docs/logo-options/b-overlapping-bubbles.xml` (108×108 viewport, white on transparent).
- Runtime copy: `app/src/main/res/drawable/ic_brand_mark.xml` (login hero, 24dp-capable in-app use).
- Launcher foreground: `app/src/main/res/drawable/ic_launcher_foreground.xml`.
- Background: `@color/ic_launcher_background` (solid indigo `#4F46E5`) from `app/src/main/res/values/ic_launcher_background.xml`.
- Monochrome layer: `app/src/main/res/drawable/ic_launcher_foreground.xml` is reused by `mipmap-anydpi-v33/ic_launcher.xml` and `ic_launcher_round.xml`. It is single-color and has no baked background.
- Safe zone: adaptive icons and the Android 12+ splash icon are masked to a circle. All visible geometry stays inside the central **66dp of the 108dp viewport**, i.e. **x = 21..87, y = 21..87**; the extreme points are also inside the circle centred at (54, 54) with radius 33.
- The vector is authored directly inside that zone. There is no scale group, no gradient, no shadow and no baked indigo path; those caused clipped/notched launcher previews.
- Launcher XMLs: `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml` (foreground + background), plus the v33 variants above with `<monochrome>`. `minSdk` is 26, so no legacy density PNG/WebP is needed.

## Splash

- API 31+: `Theme.EasyChat.Splash` in `app/src/main/res/values-v31/themes.xml` sets `android:windowSplashScreenAnimatedIcon` to `@drawable/splash_animated_icon` and `android:windowSplashScreenBackground` to `@color/colorBackground`. The animated vector targets the `brand` group in `app/src/main/res/drawable/splash_brand.xml` with `app/src/main/res/animator/splash_brand.xml` (200 ms scale). The platform clips this drawable to a circle, so the same 66dp safe zone applies.
- API 26–30: `Theme.EasyChat.Splash` in `app/src/main/res/values/themes.xml` sets `android:windowBackground` to `@drawable/splash_background`, a centred `splash_brand.xml` over `@color/colorBackground`.
- The splash theme is only on `SplashActivity` in `AndroidManifest.xml`; all other activities use the normal `Theme.EasyChat` so status-bar colour follows the active palette.

## In-app usage

- OTP/login hero: `app/src/main/res/layout/activity_login_otp.xml` uses `@drawable/ic_brand_mark`, tinted with `?attr/colorPrimary`.
- Onboarding artwork uses `onboarding_*.xml` theme-tinted illustrations (`docs/design-system.md`); the brand mark is not duplicated there.
- Any future in-app brand placement should reuse `ic_brand_mark.xml`, not the launcher or splash vectors.

## Notification icon

- `app/src/main/res/drawable/ic_notification_small.xml` is alpha-only white. The system tints it; do not add color to the vector.
- `AndroidManifest.xml` metadata and both `NotificationCompat.Builder` instances in `FCMNotificationService.java` use this glyph with brand indigo as the tint.

## Export a 512×512 Play Store icon in Android Studio

1. Open **Image Asset Studio**: right-click `app` → **New → Image Asset**.
2. Set **Icon Type** to **Launcher Icons (Adaptive and Legacy)**.
3. Foreground: choose `ic_launcher_foreground.xml` as a custom vector; set trim to **None** and padding to **0%**.
4. Background: choose **Color** and enter `#4F46E5`.
5. Shape: **Circle** for the legacy preview; leave **Theme** on for the monochrome layer.
6. Click **Next**, then **Finish**.
7. For the Play Store listing, keep `app/src/main/ic_launcher-playstore.png` at **512×512 px** with a solid `#4F46E5` background and no transparency around the edges. Keep the overlapping bubbles centred with ~15% padding.
8. Upload that PNG as the Google Play Console store icon; keep the adaptive vector as the app's runtime launcher icon. The PNG is not generated at build time, so re-export it whenever this vector changes.

## App name

Keep **EasyChat** as the visible label (`@string/app_name`). `chatterbox` remains only the Java package/namespace (`com.chatterbox.easychat`).

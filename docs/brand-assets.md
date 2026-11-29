# Brand assets

## Overlapping-bubbles mark

- Source of truth: `docs/logo-options/b-overlapping-bubbles.xml` (108×108, white on transparent).
- Runtime copy: `app/src/main/res/drawable/ic_brand_mark.xml`.
- Launcher foreground: `app/src/main/res/drawable/ic_launcher_foreground.xml` scales the same mark into the central 66×66 dp adaptive-icon safe zone.
- Background: `@color/ic_launcher_background` (solid indigo `#4F46E5`).
- Themed icons (Android 13+) reuse the same vector via `mipmap-anydpi-v33/ic_launcher*.xml`.
- No gradient/shadow path: it clipped against round launcher masks and caused the notch artifact.
- Legacy density WebPs were removed: `minSdk` is 26, so the adaptive `mipmap-anydpi-v26` icons are the runtime launchers.

## Export a 512×512 Play Store icon in Android Studio

1. Open **Image Asset Studio**: right-click `app` → **New → Image Asset**.
2. Set **Icon Type** to **Launcher Icons (Adaptive and Legacy)**.
3. Foreground: choose `ic_launcher_foreground.xml` as a custom vector; set trim to **None** and padding to **0%**.
4. Background: choose **Color** and enter `#4F46E5`.
5. Shape: **Circle** for the legacy preview; leave **Theme** on for the monochrome layer.
6. Click **Next**, then **Finish**.
7. For the Play Store listing, keep `app/src/main/ic_launcher-playstore.png` at **512×512 px** with a solid `#4F46E5` background and no transparency around the edges. Keep the overlapping bubbles centred with ~15% padding.
8. Upload that PNG as the Google Play Console store icon; keep the adaptive vector as the app's runtime launcher icon.

## Splash and in-app usage

- API 31+ splash: `splash_animated_icon.xml` targets the `brand` group in `splash_brand.xml` with `splash_brand.xml` animator (200 ms scale).
- API 26–30 splash: `splash_background.xml` centers `splash_brand.xml`.
- Login hero and any future in-app brand placement use `ic_brand_mark.xml`.

## Notification icon

- `app/src/main/res/drawable/ic_notification_small.xml` is alpha-only white. The system tints it; do not add color to the vector.
- Manifest metadata and both `NotificationCompat.Builder` instances use this glyph with brand indigo as the tint.

## App name

Keep **EasyChat** as the visible label (`@string/app_name`). `chatterbox` remains only the Java package/namespace (`com.chatterbox.easychat`).

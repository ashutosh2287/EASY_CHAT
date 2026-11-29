# Brand assets

## Shield mark

- Source of truth: `app/src/main/res/drawable/ic_launcher_foreground.xml` (108×108 vector, white shield with a chat-bubble cut-out).
- The artwork stays inside the central 66×66 dp adaptive-icon safe zone (coordinates 30–78 x, 24–85 y).
- Background: `@color/ic_launcher_background` (solid indigo `#4F46E5`).
- Themed icons (Android 13+) reuse the same alpha-only vector via `mipmap-anydpi-v33/ic_launcher*.xml`.
- No gradient/shadow path: it clipped against round launcher masks and caused the notch artifact.

## Export a 512×512 Play Store icon in Android Studio

1. Open **Image Asset Studio**: right-click `app` → **New → Image Asset**.
2. Set **Icon Type** to **Launcher Icons (Adaptive and Legacy)**.
3. Foreground: choose **Clip Art**, search for the shield/chat mark, or pick `ic_launcher_foreground.xml` as a custom vector; set trim to **None** and padding to **0%**.
4. Background: choose **Color** and enter `#4F46E5`.
5. Shape: **Circle** for the legacy preview; leave **Theme** on for the monochrome layer.
6. Click **Next**, then **Finish**. Gradle regenerates the `mipmap-*` densities.
7. For the Play Store listing, open `app/src/main/ic_launcher-playstore.png`, resize/canvas it to **512×512 px**, and export as a 32-bit PNG with a solid `#4F46E5` background and no transparency around the edges. Keep the shield centred with ~15% padding.
8. Upload that PNG as the Google Play Console store icon; keep the adaptive vector as the app's runtime launcher icon.

## Notification icon

- `app/src/main/res/drawable/ic_notification_small.xml` is alpha-only white. The system tints it; do not add color to the vector.
- Manifest metadata and both `NotificationCompat.Builder` instances use this glyph with brand indigo as the tint.

## App name

Keep **EasyChat** as the visible label (`@string/app_name`). `chatterbox` remains only the Java package/namespace (`com.chatterbox.easychat`).

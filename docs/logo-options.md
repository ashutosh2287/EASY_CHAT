# Logo options

Three chat-first alternatives were considered. All are VectorDrawables, use a single visible color (white) plus true transparency, and contain no shield, lock or keyhole. **Option B was selected and applied in Stage 6** to the launcher, splash, notification icon, and login hero.

| Option | File | Idea |
|---|---|---|
| A | `a-negative-e.xml` | Rounded speech bubble with a blocky lowercase **e** knocked out of the fill using `evenOdd`. Reads as “EasyChat chat bubble” first; privacy stays in the copy. |
| B | `b-overlapping-bubbles.xml` | **Selected.** Two overlapping bubbles: rear bubble outlined, front bubble filled. Conversation is the only idea; overlap gives depth without a security symbol. |
| C | `c-tail-dot.xml` | Single speech bubble whose tail tapers into a small dot. The most compact mark and the simplest silhouette at 24dp. |

## Why they are safe to tint

- **White on indigo launcher background:** every visible path is `#FFFFFF`; the indigo is only the preview background, not baked into the asset.
- **Android 13 themed/monochrome layer:** no second color and no baked background, so a single system tint colors the whole mark. A’s “e” is real transparency, not an indigo-colored cutout.
- **Status-bar notification glyph:** white-on-transparent with enough stroke/body mass to read at 24dp. B uses a 5-unit stroke and C uses an 8-unit tail stroke plus a solid dot.
- **Safe zone:** option B is authored directly inside the central 66dp of the 108dp viewport (x/y 21..87), so it survives both adaptive-icon and Android 12+ splash circular masks without an extra scale group.
- **24dp in-app icon:** simple geometry, no fine detail, no gradients, no text font dependency. A’s letter is drawn as paths, not a `TextView`.

## How to preview in Android Studio

1. In **Project** view, temporarily copy one XML from `docs/logo-options/` into `app/src/main/res/drawable/` (for example `logo_preview.xml`). Do not commit that copy.
2. Open the copied file. Android Studio renders VectorDrawables in the editor preview. Set the preview background to indigo (`#4F46E5`) to check the launcher treatment.
3. For the themed-icon/monochrome check, add `android:tint="@android:color/white"` to a temporary `ImageView` using the drawable, then change the tint to black and back. The mark must stay one clean color.
4. For the notification-glyph and 24dp checks, open a scratch layout in the Layout Editor, drop in an `ImageView` with `app:srcCompat="@drawable/logo_preview"`, set it to `24dp x 24dp`, and place it on a colored toolbar or card.
5. Delete the temporary `logo_preview.xml` when done. The committed assets stay only in `docs/logo-options/`.

Option B is the source of truth in `docs/logo-options/b-overlapping-bubbles.xml`; runtime usage is documented in `docs/brand-assets.md`.

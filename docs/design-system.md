# EasyChat design system

View system + Material 3 DayNight, no Compose, no new dependency. Java code resolves `?attr/*` tokens through the themed Activity context; drawables use `?attr/*` fills where possible.

## Tokens

- Source: `app/src/main/res/values/colors.xml` and `values-night/colors.xml`; roles are mapped in `values/themes.xml` and `values-night/themes.xml`.
- Surfaces: `colorSurface`, `colorSurfaceContainerLow`…`Highest`, `colorBackground`, `colorOnSurface`, `colorOnSurfaceVariant`, `colorOutlineVariant` (1dp hairlines).
- Six accents: Indigo (default), Violet, Azure, Teal, Rose, Forest. Each maps `colorPrimary`, `colorOnPrimary`, `colorPrimaryContainer`, `colorOnPrimaryContainer`, secondary and tertiary roles. `ThemeManager` applies the selected theme before `super.onCreate()`.
- Error, inverse and avatar tones are neutral/accent-independent.

## Accent rule

The accent may appear **only** on:

- tonal sent bubbles (`colorPrimaryContainer` + `colorOnPrimaryContainer`)
- send button, FAB, primary buttons and progress indicators
- selected nav item
- unread badge and unread time
- switches/checkmarks, links, and primary text actions

Everything else uses `colorSurface*`, `colorOnSurface*`, `colorOutlineVariant` or secondary/tertiary containers. Status icons (pin/mute/admin labels) are neutral. No extra brand color in layouts; the fixed brand indigo is only used where a theme attr is impossible (manifest notification metadata, launcher icon background).

Contrast (WCAG AA, computed from the palette; all pairs ≥ 4.5:1):

| Accent | Light: on-primary / badge | Light: sent bubble | Light: secondary chip | Dark: on-primary / badge | Dark: sent bubble | Dark: secondary chip |
|---|---|---|---|---|---|---|
| Indigo | 6.29 | 12.98 | 12.83 | 8.02 | 8.93 | 9.23 |
| Violet | 5.70 | 12.83 | 12.71 | 8.25 | 9.23 | 7.39 |
| Azure | 5.17 | 8.49 | 12.10 | 5.74 | 7.15 | 6.59 |
| Teal | 4.58 | 8.41 | 8.41 | 6.41 | 6.73 | 6.73 |
| Rose | 4.70 | 13.02 | 13.02 | 8.27 | 7.97 | 7.97 |
| Forest | 5.06 | 8.30 | 8.30 | 6.49 | 6.49 | 6.49 |

Teal and Forest light on-primary are dark ink (`#00201D`, `#062315`) so white-on-accent would otherwise fall below 4.5:1.

## Spacing and shape

- 8dp grid via `@dimen/spacing_1`…`spacing_16` (4dp half-steps for hairline gaps).
- 16dp screen padding (`@dimen/spacing_4`).
- 56dp simple list rows (`@dimen/profile_row_height`); chat list rows are 72dp because they carry a 52dp avatar.
- 12–16dp corner radii; cards and dialogs use 16dp; input fields 12dp.
- 1dp hairline dividers in `?attr/colorOutlineVariant`. No heavy shadows: card elevation 0dp,
  outline instead.
- Ripples on every tappable row/card: `?attr/selectableItemBackground` (borderless for icon-only targets).
- Motion 150–250 ms with the system interpolator; respect `Settings.Global.ANIMATOR_DURATION_SCALE`
  by calling `overridePendingTransition(0, 0)` when animations are off.

## Type scale

- Screen title 20sp (`textAppearanceTitleMedium` or the onboarding title).
- Name 16sp (`textAppearanceTitleMedium`).
- Message 15–16sp (`TextAppearance.EasyChat.ChatMessage` = 15sp, `BodyMedium` = 14sp where compact).
- Secondary 12–13sp (`BodySmall` / `LabelSmall`).
- Splash title is the one deliberate display exception (40sp).

## Avatars

- Reuse `ui/AvatarView` + `view_avatar.xml`; resolve real photos only through `AvatarResolver` / `GroupPhotoResolver` with short-lived download URLs, never persisted.
- No photo → deterministic `avatar_tone_*` background with initials; 16sp maximum, auto-shrink to 9sp.
- Decorative layers are `importantForAccessibility="no"`; the wrapper supplies `contentDescription` via `avatar_of`.
- Group avatars use the group icon overlay; online dot uses `colorSurface` ring + status color.

## Settings and profile

- Profile tab stays calm: account header, one username/edit row, one Settings row. All wider controls live only on the Settings screen.
- Settings groups are Appearance, Notifications, Privacy, Invite, Legal and Account; each group is a 0dp-elevation card with 56dp rows and a label only where it adds meaning.
- Leading icons occupy a 24dp column with a 16dp gap; trailing text actions use compact values (On/Off, Update) and never wrap.

## Empty states

- Centred borderless content: circular tinted icon, 20sp title, 14sp body, no card or stroke.
- Icon uses `colorPrimaryContainer` / `colorOnPrimaryContainer`; primary action only when there is something to do.
- Same pattern on the chats list, archived list, search results and group members.

## First-run onboarding

- Three pages before phone login, with Skip / page indicator / Get started.
- Artwork is theme-tinted VectorDrawable inside `drawable/onboarding_*.xml`.
- `OnboardingPrefs` stores `onboarding_done` in `easychat_prefs`; `SplashActivity` routes logged-in → Chats, first run → onboarding, otherwise → phone login.
- No end-to-end-encryption claim anywhere in app text.

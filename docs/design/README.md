# Dsyphr design system

Theme: **Quiet Signal** — near-black canvas, violet/fuchsia brand accent, coral signal color, crisp surfaces and a restrained type scale.

## Tokens

- `ui/theme/Color.kt` — `DsyphrColors`
- `ui/theme/Type.kt` — `DsyphrTypography`
- `ui/theme/Dimens.kt` — spacing and `DsyphrShapes`
- `ui/theme/Theme.kt` — Material 3 scheme, dynamic color disabled

The app ships **System, Light and Dark** appearance modes. Dark remains the
primary Quiet Signal canvas; the light palette uses warm near-white surfaces,
dark text and the same violet/fuchsia brand. System is the default.

## Components

`ui/components/DsyphrComponents.kt`:

- `DsyphrTopBar`
- `PrimaryButton`, `SecondaryButton`
- `DsyphrTextField`
- `SurfaceCard`, `SectionHeader`, `ListRow`, `Chevron`
- `Avatar`, `UnreadBadge`, `StatusTicks`
- `EmptyState`, `LoadingState`, `ErrorBanner`
- `DsyphrDialog`, `DsyphrBottomSheet`

## Stages

| Stage | Scope | Screenshots |
|---|---|---|
| 0 | Tokens + components | `after-stage0-home.png` |
| 1 | Login + navigation motion | `after-stage1-login.png` |
| 2 | Home / Chat | `after-stage2-home.png`, `after-stage2-chat.png` |
| 3 | Settings / language sheet / delete dialog | `after-stage3-*.png` |
| 4 | Accessibility, motion and final gallery | — |
| 5 | Add contact, auth insets and legal footer | `demo/add-contact.png` |
| 6 | First-run onboarding + 18+ gate | `demo/onboarding-welcome.png`, `demo/onboarding-age.png` |
| 7 | Light mode + appearance picker | `demo/onboarding-light.png` |
| 8 | Romanized caveat, View original, diagnostics and Back/IME | `demo/chat-romanized.png`, `demo/settings.png` |

`before/` contains the original captures.

## Demo screenshots

`demo/` holds the seeded marketing set, cropped to remove the status bar:
home, native and romanized chat variants, language picker, settings/legal,
add contact, login, first-run onboarding and a light-mode capture. See
`demo/README.md` for the demo build, profiles and capture notes.

## Accessibility and motion

- Rows have a 56dp minimum target and button role.
- Chat bubbles expose sender, translation and read state, plus long-press and
  explicit **View original** / **View translation** actions. Romanized-source
  translations announce the accuracy caveat.
- Message content animates size when toggling original/translation.
- Chat search expands/collapses with fade + vertical expansion.
- Loading states are centered; list item animations are gated until initial content settles.
- Outgoing screens fade/slide farther out so incoming content does not sit on top of ghost rows.
- Screen transitions use shared-axis fade/slide; buttons crossfade loading state.
- Icon-only controls have content descriptions; status is conveyed by text + icon, not colour alone.
- Error banners are polite live regions; system bars follow the selected theme.
- The chat composer and Add contact respect the IME inset.

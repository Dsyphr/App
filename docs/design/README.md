# Dsyphr design system

Theme: **Quiet Signal** — near-black canvas, violet/fuchsia brand accent, coral signal color, crisp surfaces and a restrained type scale.

## Tokens

- `ui/theme/Color.kt` — `DsyphrColors`
- `ui/theme/Type.kt` — `DsyphrTypography`
- `ui/theme/Dimens.kt` — spacing and `DsyphrShapes`
- `ui/theme/Theme.kt` — Material 3 scheme (dynamic color disabled)

## Components

`ui/components/DsyphrComponents.kt` contains the shared primitives:

- `DsyphrTopBar`
- `PrimaryButton`, `SecondaryButton`
- `DsyphrTextField`
- `SurfaceCard`, `SectionHeader`, `ListRow`, `Chevron`
- `Avatar`, `UnreadBadge`, `StatusTicks`
- `EmptyState`, `LoadingState`, `ErrorBanner`
- `DsyphrDialog`, `DsyphrBottomSheet`

Screens are deliberately not restructured in Stage 0. Later stages consume these primitives one screen group at a time.

## Screenshots

`before/` contains the pre-redesign captures. `after-stage0-home.png` shows the theme foundation; full screen-by-screen before/after captures follow each stage.

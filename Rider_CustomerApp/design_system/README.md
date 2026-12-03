# rider Design System

The supplied rider screenshots are the canonical visual source. The
implementation uses signal orange for primary actions, black for hierarchy,
cool gray surfaces, white cards and limited utility colors for railway,
success, location and safety semantics. See `screenshot_design_spec.md`.

## Flutter architecture

- `app_colors.dart`: semantic light/dark color tokens and neutral scale.
- `app_typography.dart`: screenshot-matched Roboto typography plus fare and ETA extensions.
- `app_spacing.dart`: 8pt-grid spacing constants.
- `app_radius.dart`: component radius tokens.
- `app_elevation.dart`: Material elevation and shadow tokens.
- `component_themes/`: buttons, inputs, cards, and app bars.
- `app_theme.dart`: integration layer and compatibility palette.
- `light_theme.dart` / `dark_theme.dart`: explicit theme entry points.

## Component semantics

- Primary action: signal orange filled button.
- Secondary action: white outlined button with neutral text.
- Utility actions may use railway blue where shown in the screenshots.
- Inputs: neutral filled surface, blue focus border, semantic red error border.
- Station card: soft railway-blue container.
- Driver card: soft railway-green container.
- Fare summary card: soft signal-orange container.
- Navigation: white/dark surface with signal-orange selected state.
- Bottom sheets and dialogs: 24px radius with restrained Material elevation.

## Accessibility

- Text and interactive foregrounds target WCAG AA contrast.
- Minimum interactive height is 48px; primary actions use 56px.
- Never communicate booking status with color alone; pair color with icons and text.
- Support text scaling and avoid fixed-height containers around text.
- Provide semantic labels for map pins, vehicle choices, OTP fields, and loaders.
- Respect reduced-motion preferences for non-essential animations.
- Validate dark-mode contrast on maps and third-party embedded content separately.

## Font deployment

The implementation uses `google_fonts`. For release builds, bundle Roboto in
app assets and disable runtime fetching so typography is available offline and
renders deterministically.

# UI Specification - Material 3 (Google Style)
- **Design System:** Strictly follow Material 3 components (`Scaffold`, `Card`, `Switch`, `FloatingActionButton`, `TimePicker`).
- **Theme:** Use colors and typography defined in `ui/theme/Theme.kt` (do NOT hardcode hex colors inside Composables).
- **Shapes:** Large rounded corners (`24.dp` for Alarm Cards, `CircleShape` / pill-shape for action buttons).
- **Layout & Spacing:** Generous whitespace (`16.dp` screen padding, `12.dp` spacing between alarm cards). Clean, flat surfaces using tonal elevation (`surfaceContainerLow`, `surfaceContainerHigh`) instead of drop shadows.
- **Clock Typography:** `displayLarge` (56.sp - 64.sp) with `fontFeatureSettings = "tnum"` for alarm time.
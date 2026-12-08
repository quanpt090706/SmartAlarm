# Project Context: SmartAlarm (Android Native)

## 1. Tech Stack & Constraints
- **Language:** Kotlin 2.0+
- **UI Framework:** Jetpack Compose (Material 3) - NO XML layouts.
- **Min SDK:** 26 (Android 8.0) | **Target SDK:** 35
- **Key APIs:** `AlarmManager.setAlarmClock()`, `FullScreenIntent`, `ForegroundService`, `CameraX`, `Google ML Kit Barcode Scanning`.
- **Architecture:** Single-Activity MVVM. Keep business logic out of Composable functions.

## 2. Strict UI/UX Rules (Anti-AI Slop)
- Read `docs/UI_SPEC.md` before writing any UI code.
- **Palette:** Strict dark mode (`#0D0D0D` background, `#1A1A1A` surface, `#FAFAFA` primary text, `#FF4D00` accent). NO gradients, NO random colors.
- **Typography:** Use `fontFeatureSettings = "tnum"` for all clock digits to prevent layout jitter.
- **Spacing:** Use multiples of `4.dp` (`8.dp`, `16.dp`, `24.dp`). Minimum touch target `48.dp`.

## 3. Android System Guardrails
- Never use `WorkManager` or `Handler` for exact alarm triggers; always use `AlarmManager.setAlarmClock()`.
- Disable back navigation (`BackHandler(enabled = true) {}`) on the active alarm screen (`WakeScreen`).
- Force `AudioManager.STREAM_ALARM` to max volume when the alarm triggers.

## 4. Agent Workflow
1. Always check `docs/PRD.md` and `docs/ARCHITECTURE.md` before creating new files.
2. Write clean, modular, self-documenting code without placeholder comments (`// TODO: implement`).
3. After modifying Kotlin files, verify syntax and imports carefully.
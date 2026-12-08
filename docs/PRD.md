# Product Requirements Document (PRD): SmartAlarm

## 1. Overview
SmartAlarm is a personal Android alarm clock application designed to prevent oversleeping by requiring physical movement—specifically scanning a pre-registered physical QR/Barcode—before the alarm can be dismissed.

## 2. Core User Flows

### Flow 1: Register Target QR Code (Setup)
- On `HomeScreen`, user taps **"Set Dismissal QR"**.
- Opens a full-screen camera scanner (`QrRegistrationScreen`).
- When a QR code or barcode is detected, the raw string value is saved locally to Jetpack DataStore, a confirmation toast/snackbar is shown, and the screen closes.
- If no QR code is registered yet, display a warning banner on `HomeScreen` prompting the user to set one before enabling an alarm.

### Flow 2: Manage Alarms (`HomeScreen`)
- View a list of saved alarms (Time, Label, Active Switch).
- Create a new alarm or edit an existing one using Material 3 `TimePicker` and an optional text label.
- Toggle an alarm ON/OFF via a Switch (immediately schedules or cancels the system alarm).
- Delete an alarm via swipe or a delete button.

### Flow 3: Active Alarm & Dismissal (`WakeScreen`)
- At the scheduled time, the device wakes up even if the screen is locked or the app was swiped away.
- `WakeScreen` launches over the lock screen (`FullScreenIntent`).
- Alarm audio plays continuously on `AudioManager.STREAM_ALARM` at maximum system volume alongside a repeating vibration pattern.
- **Anti-Cheat Guardrails:**
    - System Back button/gesture is completely disabled.
    - No "Snooze" or manual "Dismiss" button exists.
    - Re-asserts max alarm volume if the user presses hardware volume down buttons.
- **Dismissal Condition:**
    - `WakeScreen` embeds a live `CameraX` preview in the center of the screen.
    - Frames are analyzed in real time by ML Kit Barcode Scanning.
    - Only when `scannedValue == savedTargetQrValue` does the app stop the audio/vibration service and close `WakeScreen`.
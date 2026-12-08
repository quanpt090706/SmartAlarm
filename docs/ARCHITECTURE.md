# System Architecture: SmartAlarm

## 1. Tech Stack & Dependencies (`app/build.gradle.kts`)
- **Language & UI:** Kotlin, Jetpack Compose (Material 3), Navigation Compose.
- **Persistence:** `androidx.datastore:datastore-preferences` (for storing alarm list JSON/proto and `target_qr_value`).
- **Camera & Vision:**
    - `androidx.camera:camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`
    - `com.google.mlkit:barcode-scanning`
- **Permissions:** Accompanist Permissions or native `ActivityResultContracts.RequestPermission`.

## 2. Android System Components & Lifecycle
1. **`AlarmScheduler` (Domain):**
    - Uses `AlarmManager.setAlarmClock(AlarmClockInfo(triggerTime, pendingIntent), operationIntent)` to guarantee exact wake-up bypassing Doze mode.
2. **`AlarmReceiver` (BroadcastReceiver):**
    - Triggered by `AlarmManager` (and `BOOT_COMPLETED` to reschedule active alarms after reboot).
    - Starts `AlarmService` using `ContextCompat.startForegroundService()`.
3. **`AlarmService` (ForegroundService - `mediaPlayback`):**
    - Acquires a partial `WakeLock`.
    - Plays alarm ringtone via `MediaPlayer` configured with `AudioAttributes.USAGE_ALARM` and `isLooping = true`.
    - Triggers `Vibrator` / `VibratorManager` waveform pattern.
    - Posts a high-priority ongoing notification with `setFullScreenIntent(wakeScreenPendingIntent, true)` to launch `WakeActivity` over the lock screen.
4. **`WakeActivity` / `WakeScreen` (UI):**
    - Uses `setShowWhenLocked(true)` and `setTurnScreenOn(true)` plus `FLAG_KEEP_SCREEN_ON`.
    - Hosts `CameraPreview` bound to `ProcessCameraProvider` with an `ImageAnalysis.Analyzer` running ML Kit `BarcodeScanner`.
    - On exact QR match, sends `ACTION_STOP_ALARM` intent to `AlarmService` and calls `finish()`.

## 3. Required `AndroidManifest.xml` Permissions
- `android.permission.SCHEDULE_EXACT_ALARM`
- `android.permission.USE_FULL_SCREEN_INTENT`
- `android.permission.FOREGROUND_SERVICE`
- `android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK`
- `android.permission.WAKE_LOCK`
- `android.permission.VIBRATE`
- `android.permission.CAMERA`
- `android.permission.RECEIVE_BOOT_COMPLETED`
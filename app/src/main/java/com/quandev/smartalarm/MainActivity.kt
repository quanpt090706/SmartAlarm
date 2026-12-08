package com.quandev.smartalarm

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.quandev.smartalarm.common.AlarmActions
import com.quandev.smartalarm.service.AlarmService
import com.quandev.smartalarm.ui.camera.QrScannerPreview
import com.quandev.smartalarm.ui.home.HomeScreen
import com.quandev.smartalarm.ui.home.HomeViewModel
import com.quandev.smartalarm.ui.qr.QrRegistrationScreen
import com.quandev.smartalarm.ui.theme.SmartAlarmTheme
import com.quandev.smartalarm.ui.wake.WakeActivity

private const val TAG = "MainActivity"

private const val SCREEN_HOME = "home"
private const val SCREEN_QR = "qr"

class MainActivity : ComponentActivity() {

    /** Built before the composition so [SmartAlarmRoot] and [onResume] share one instance. */
    private lateinit var viewModel: HomeViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        viewModel = ViewModelProvider(this).get(HomeViewModel::class.java)
        setContent {
            SmartAlarmTheme {
                SmartAlarmRoot(viewModel = viewModel)
            }
        }
    }

    /**
     * Coming back from Settings can flip either system permission, and a resumed app is also the
     * right moment to re-arm alarms that could not be scheduled before.
     */
    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissions()
        viewModel.rescheduleAll()
        // If an alarm is currently ringing, bring forward the wake screen.
        if (AlarmService.isRinging) {
            try {
                startActivity(Intent(this, WakeActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    putExtra(AlarmActions.EXTRA_ALARM_ID, AlarmService.ringingAlarmId)
                })
            } catch (e: Exception) {
                Log.e(TAG, "Unable to launch WakeActivity from onResume: ${e.message}")
            }
        }
    }

    /**
     * Android 13+ requires a runtime grant for the ongoing alarm notification. Without it the
     * foreground service still runs, but its full-screen intent cannot be shown.
     */
    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                REQUEST_POST_NOTIFICATIONS,
            )
        }
    }

    companion object {
        private const val REQUEST_POST_NOTIFICATIONS = 100
    }
}

/**
 * App root: two screens held in a single [rememberSaveable] value. The QR flow is only entered
 * after the runtime CAMERA grant, and every state change goes through [viewModel].
 */
@Composable
private fun SmartAlarmRoot(viewModel: HomeViewModel) {
    val context = LocalContext.current
    var screen by rememberSaveable { mutableStateOf(SCREEN_HOME) }
    val alarms by viewModel.alarms.collectAsState()
    val targetQrValue by viewModel.targetQrValue.collectAsState()
    val exactAlarmAllowed by viewModel.exactAlarmAllowed.collectAsState()
    val fullScreenIntentAllowed by viewModel.fullScreenIntentAllowed.collectAsState()
    val testModeEnabled by viewModel.testMode.collectAsState()
    val ringtoneUri by viewModel.ringtoneUri.collectAsState()
    var cameraPermissionGranted by rememberSaveable {
        mutableStateOf(hasCameraPermission(context))
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        cameraPermissionGranted = granted
        // Denied stays on Home: the QR card keeps offering the request.
        if (granted) screen = SCREEN_QR
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            // Some providers do not support persistable grants; still keep the URI so the
            // service can try to play it for this session.
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }.onFailure { e ->
                Log.w(TAG, "Unable to take persistent URI permission: ${e.message}")
            }
            viewModel.saveRingtoneUri(uri.toString())
        }
    }

    when (screen) {
        SCREEN_QR -> QrRegistrationScreen(
            cameraPermissionGranted = cameraPermissionGranted,
            onRequestCameraPermission = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
            onClose = { screen = SCREEN_HOME },
            cameraPreview = {
                if (cameraPermissionGranted) {
                    QrScannerPreview(
                        onCodeScanned = { value ->
                            viewModel.saveTargetQr(value)
                            showSavedConfirmation(context)
                            screen = SCREEN_HOME
                        },
                    )
                }
            },
        )

        else -> HomeScreen(
            alarms = alarms,
            hasDismissalQr = !targetQrValue.isNullOrBlank(),
            exactAlarmPermissionGranted = exactAlarmAllowed,
            fullScreenIntentPermissionGranted = fullScreenIntentAllowed,
            onToggleAlarm = viewModel::toggleAlarm,
            onDeleteAlarm = viewModel::deleteAlarm,
            onAddAlarm = viewModel::addAlarm,
            onSetDismissalQr = {
                if (hasCameraPermission(context)) {
                    cameraPermissionGranted = true
                    screen = SCREEN_QR
                } else {
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            },
            onRequestExactAlarmPermission = {
                openSettings(context, viewModel.exactAlarmSettingsIntent())
            },
            onRequestFullScreenIntentPermission = {
                openSettings(context, viewModel.fullScreenIntentSettingsIntent())
            },
            testModeEnabled = testModeEnabled,
            ringtoneUri = ringtoneUri,
            onSetTestMode = { viewModel.setTestMode(it) },
            onPickRingtone = {
                ringtonePickerLauncher.launch(arrayOf("audio/*"))
            },
        )
    }
}

/** PRD Flow 1: confirm the scan before the scanner closes, or the user cannot tell it saved. */
private fun showSavedConfirmation(context: Context) {
    Toast.makeText(context, "Đã lưu mã QR tắt báo thức", Toast.LENGTH_SHORT).show()
}

/** Silently swallows a missing Settings activity instead of crashing the screen. */
private fun openSettings(context: Context, intent: Intent) {
    runCatching { context.startActivity(intent) }
        .onFailure { Log.w(TAG, "Unable to open settings: ${it.message}") }
}

private fun hasCameraPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED

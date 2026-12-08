package com.quandev.smartalarm.ui.wake

import android.Manifest
import android.app.KeyguardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.quandev.smartalarm.common.AlarmActions
import com.quandev.smartalarm.data.AlarmRepository
import com.quandev.smartalarm.service.AlarmService
import com.quandev.smartalarm.ui.camera.QrScannerPreview
import com.quandev.smartalarm.ui.theme.SmartAlarmTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Full-screen alarm surface shown over the lock screen via the service's full-screen intent.
 *
 * The only way out is scanning the registered code: the preview keeps analyzing frames until
 * the saved value matches, then the service is stopped and the task is removed.
 */
class WakeActivity : ComponentActivity() {

    private var isDismissing = false

    private var targetQrValue: String? by mutableStateOf<String?>(null)
    private var alarmLabel: String by mutableStateOf(DEFAULT_LABEL)
    private var statusMessage: String? by mutableStateOf<String?>(null)
    private var cameraPermissionGranted by mutableStateOf(false)

    private val alarmId: Long
        get() = intent.getLongExtra(AlarmActions.EXTRA_ALARM_ID, -1L)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Activity.setShowWhenLocked/setTurnScreenOn only exist from API 27; API 26 must use window flags.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        dismissKeyguard()
        cameraPermissionGranted = hasCameraPermission()

        setContent {
            SmartAlarmTheme {
                val cameraLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission(),
                ) { granted ->
                    cameraPermissionGranted = granted
                }
                LaunchedEffect(cameraPermissionGranted) {
                    if (!cameraPermissionGranted) {
                        cameraLauncher.launch(Manifest.permission.CAMERA)
                    }
                }

                val timeText by rememberCurrentTime()
                WakeScreen(
                    timeText = timeText,
                    label = alarmLabel,
                    statusMessage = statusMessage,
                    cameraPreview = {
                        if (cameraPermissionGranted) {
                            QrScannerPreview(onCodeScanned = this@WakeActivity::onCodeScanned)
                        } else {
                            CameraPermissionPanel(
                                onRequest = { cameraLauncher.launch(Manifest.permission.CAMERA) },
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                    },
                )
            }
        }

        loadAlarmContext()
    }

    private fun dismissKeyguard() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return
        try {
            val keyguardManager = getSystemService(KeyguardManager::class.java)
            keyguardManager.requestDismissKeyguard(this, null)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to dismiss keyguard: ${e.message}")
        }
    }

    /** Reads the registered QR and the alarm label once, so the wake screen can explain a miss. */
    private fun loadAlarmContext() {
        val repository = AlarmRepository.getInstance(applicationContext)
        lifecycleScope.launch(Dispatchers.IO) {
            var target: String? = null
            var label: String? = null
            try {
                target = repository.targetQrValue.first()
                label = repository.alarms.first().firstOrNull { it.id == alarmId }?.label
            } catch (e: Exception) {
                Log.w(TAG, "Unable to read alarm context: ${e.message}")
            }
            withContext(Dispatchers.Main) {
                targetQrValue = target
                alarmLabel = label?.ifBlank { DEFAULT_LABEL } ?: DEFAULT_LABEL
                if (target.isNullOrBlank()) {
                    statusMessage = MSG_NO_TARGET_QR
                }
            }
        }
    }

    /** Keeps scanning after a wrong code; only an exact match dismisses the alarm, once. */
    private fun onCodeScanned(scannedValue: String) {
        if (isDismissing) return
        val target = targetQrValue
        if (target.isNullOrBlank()) {
            statusMessage = MSG_NO_TARGET_QR
            return
        }
        if (scannedValue.trim() != target.trim()) {
            statusMessage = MSG_WRONG_CODE
            return
        }
        isDismissing = true
        statusMessage = null
        stopAlarm()
    }

    /** The activity is foreground here, so a plain startService() is safe and adds no startForeground() duty. */
    private fun stopAlarm() {
        val intent = Intent(this, AlarmService::class.java).apply {
            action = AlarmActions.ACTION_STOP_ALARM
        }
        try {
            startService(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Unable to stop AlarmService: ${e.message}")
        }
        // Disposing the preview from here turns the torch off before the task is dropped.
        finishAndRemoveTask()
    }

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    companion object {
        private const val TAG = "WakeActivity"
        private const val DEFAULT_LABEL = "Báo thức"
        private const val MSG_NO_TARGET_QR = "Chưa đăng ký mã QR. Hãy mở SmartAlarm để thiết lập mã tắt báo thức."
        private const val MSG_WRONG_CODE = "Sai mã QR! Hãy quét đúng mã đã đăng ký"
    }
}

/** Live clock with "tnum"-friendly HH:mm text; updates every second without a Handler. */
@Composable
private fun rememberCurrentTime(): State<String> {
    val formatter = remember { DateTimeFormatter.ofPattern("HH:mm") }
    return produceState(initialValue = LocalTime.now().format(formatter)) {
        while (true) {
            delay(1000)
            value = LocalTime.now().format(formatter)
        }
    }
}

/** Shown in place of the camera preview until the runtime CAMERA grant is in place. */
@Composable
private fun CameraPermissionPanel(
    onRequest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Rounded.CameraAlt,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Cần quyền camera",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Quét mã QR để tắt báo thức cần quyền truy cập camera.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onRequest,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = CircleShape,
            ) {
                Text(text = "Cho phép camera")
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CameraPermissionPanelPreview() {
    SmartAlarmTheme {
        CameraPermissionPanel(onRequest = {})
    }
}

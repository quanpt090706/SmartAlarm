package com.quandev.smartalarm.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.quandev.smartalarm.R
import com.quandev.smartalarm.common.AlarmActions
import com.quandev.smartalarm.data.AlarmRepository
import com.quandev.smartalarm.ui.wake.WakeActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Foreground service that owns everything that happens while the alarm rings:
 * full-screen notification, alarm-volume enforcement, looping ringtone and vibration.
 */
class AlarmService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private lateinit var notificationManager: NotificationManager
    private lateinit var audioManager: AudioManager

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var volumeJob: Job? = null
    private var volumePolicyJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        createNotificationChannel()
        acquireWakeLock()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = when (intent?.action) {
        AlarmActions.ACTION_START_ALARM -> {
            startAlarm(intent.getLongExtra(AlarmActions.EXTRA_ALARM_ID, -1L))
            START_STICKY
        }
        AlarmActions.ACTION_STOP_ALARM -> {
            stopAlarm()
            START_NOT_STICKY
        }
        else -> {
            // START_STICKY restart after the process was killed while ringing: resume playback.
            Log.w(TAG, "Restarted without an explicit action, resuming alarm output")
            startAlarm(-1L)
            START_STICKY
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        isRinging = false
        ringingAlarmId = -1L
        serviceScope.cancel()
        volumeJob = null
        volumePolicyJob = null
        releasePlayer()
        cancelVibration()
        releaseWakeLock()
        super.onDestroy()
    }

    private fun startAlarm(alarmId: Long) {
        isRinging = true
        ringingAlarmId = alarmId

        // Notification first: the 5s startForeground() contract runs before any slow work.
        val notification = buildNotification(alarmId)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.e(TAG, "startForeground failed: ${e.message}")
        }

        // Android 14+: full-screen intents can be denied (notifications disabled, etc.).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            !notificationManager.canUseFullScreenIntent()
        ) {
            Log.w(TAG, "Full-screen intent not allowed, launching WakeActivity directly")
            launchWakeScreen(alarmId)
        }

        // Volume enforcement respects test-mode: if test mode is off, enforce max + loop;
        // otherwise do not interfere so the user can lower the alarm volume while testing.
        observeVolumePolicy()
        playRingtone()
        startVibration()
    }

    private fun stopAlarm() {
        isRinging = false
        ringingAlarmId = -1L
        volumePolicyJob?.cancel()
        volumePolicyJob = null
        volumeJob?.cancel()
        volumeJob = null
        releasePlayer()
        cancelVibration()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(alarmId: Long): Notification {
        val fullScreenIntent = PendingIntent.getActivity(
            this,
            alarmId.hashCode(),
            wakeIntent(alarmId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(TITLE)
            .setContentText(CONTENT_TEXT)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(fullScreenIntent, true)
            .setContentIntent(fullScreenIntent)
            .setShowWhen(true)
            .build()
    }

    private fun wakeIntent(alarmId: Long): Intent =
        Intent(this, WakeActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(AlarmActions.EXTRA_ALARM_ID, alarmId)
        }

    private fun launchWakeScreen(alarmId: Long) {
        try {
            startActivity(wakeIntent(alarmId))
        } catch (e: Exception) {
            Log.e(TAG, "Unable to launch WakeActivity: ${e.message}")
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Shown while an alarm is ringing"
            // Sound is handled by MediaPlayer on the alarm stream, not by the channel.
            setSound(null, null)
            enableVibration(false)
        }
        notificationManager.createNotificationChannel(channel)
        if (!notificationManager.areNotificationsEnabled()) {
            Log.w(TAG, "Notifications disabled: full-screen alarm UI may not appear")
        }
    }

    private fun playRingtone() {
        serviceScope.launch(Dispatchers.Main) {
            val repository = AlarmRepository.getInstance(applicationContext)
            val savedUri = runCatching { repository.ringtoneUri.first() }.getOrNull()
            val playedSaved = !savedUri.isNullOrBlank() && playRingtoneUri(Uri.parse(savedUri))
            if (!playedSaved) {
                val fallback = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                if (fallback == null) {
                    Log.w(TAG, "No ringtone available, relying on vibration only")
                } else {
                    playRingtoneUri(fallback)
                }
            }
        }
    }

    /** Starts looping playback for [uri]; returns false when the source cannot be opened. */
    private fun playRingtoneUri(uri: Uri): Boolean {
        releasePlayer()
        val player = MediaPlayer()
        return try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            // Keep the CPU alive for the whole playback, not only while the service starts.
            player.setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
            player.setDataSource(this, uri)
            player.isLooping = true
            player.setOnPreparedListener { it.start() }
            player.prepareAsync()
            mediaPlayer = player
            true
        } catch (e: Exception) {
            Log.e(TAG, "Unable to play ringtone $uri: ${e.message}")
            player.release()
            mediaPlayer = null
            false
        }
    }

    private fun startVibration() {
        val effect = VibrationEffect.createWaveform(VIBRATION_PATTERN, 0)
        val target = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = getSystemService(VibratorManager::class.java) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (target == null) {
            Log.w(TAG, "Device has no vibrator available")
            return
        }
        vibrator = target
        target.vibrate(effect)
    }

    /**
     * Watches the persisted test-mode flag while the alarm rings. Test mode leaves STREAM_ALARM
     * untouched so the user can lower it; production mode pins it to max and re-asserts every 700 ms.
     */
    private fun observeVolumePolicy() {
        volumePolicyJob?.cancel()
        volumePolicyJob = serviceScope.launch(Dispatchers.Main) {
            AlarmRepository.getInstance(applicationContext).testMode.collect { testMode ->
                if (testMode) {
                    volumeJob?.cancel()
                    volumeJob = null
                    Log.d(TAG, "Test mode active: not forcing alarm volume")
                } else {
                    enforceMaxAlarmVolume()
                    startVolumeAssertLoop()
                }
            }
        }
    }

    /** Keeps STREAM_ALARM pinned to max every 700ms while production mode is active. */
    private fun startVolumeAssertLoop() {
        volumeJob?.cancel()
        volumeJob = serviceScope.launch(Dispatchers.Main) {
            while (true) {
                delay(VOLUME_ASSERT_INTERVAL_MS)
                enforceMaxAlarmVolume()
            }
        }
    }

    /** Force STREAM_ALARM to max volume once (production path). */
    private fun enforceMaxAlarmVolume() {
        runCatching {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            if (audioManager.getStreamVolume(AudioManager.STREAM_ALARM) < max) {
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, max, 0)
            }
        }.onFailure { Log.w(TAG, "Unable to force alarm volume: ${it.message}") }
    }

    @SuppressLint("WakelockTimeout") // Intentional: the lock lasts until the alarm is dismissed.
    private fun acquireWakeLock() {
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG).apply {
            setReferenceCounted(false)
            // No timeout: the lock must survive for the whole ring until the user scans the QR.
            if (!isHeld) {
                acquire()
            }
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun releasePlayer() {
        mediaPlayer?.let { player ->
            runCatching { if (player.isPlaying) player.stop() }
            player.release()
        }
        mediaPlayer = null
    }

    private fun cancelVibration() {
        vibrator?.cancel()
        vibrator = null
    }

    companion object {
        private const val TAG = "AlarmService"

        /** Process-wide ring flag so MainActivity can jump straight to the wake screen. */
        @Volatile
        var isRinging: Boolean = false
            private set

        /** Alarm currently ringing, used to show its label on the wake screen. */
        @Volatile
        var ringingAlarmId: Long = -1L
            private set

        const val CHANNEL_ID = "alarm_channel"
        const val NOTIFICATION_ID = 1001

        private const val CHANNEL_NAME = "Active alarm"
        private const val TITLE = "Báo thức đang kêu"
        private const val CONTENT_TEXT = "Quét mã QR đã đăng ký để tắt báo thức"

        private const val WAKE_LOCK_TAG = "SmartAlarm:AlarmWakeLock"
        private const val VOLUME_ASSERT_INTERVAL_MS = 700L

        /** 800ms buzz / 400ms pause, repeats from offset 0 forever. */
        private val VIBRATION_PATTERN = longArrayOf(0, 800, 400)
    }
}

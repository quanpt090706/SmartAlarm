package com.quandev.smartalarm.ui.home

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.quandev.smartalarm.data.Alarm
import com.quandev.smartalarm.data.AlarmRepository
import com.quandev.smartalarm.domain.AlarmScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Single source of truth for the home screen: alarm list, registered dismissal QR and the two
 * system permissions the alarm depends on. Persistence happens in [AlarmRepository], the system
 * side in [AlarmScheduler]; this class only sequences them (store first, then schedule).
 */
class HomeViewModel(private val app: Application) : AndroidViewModel(app) {

    private val repository = AlarmRepository.getInstance(app)
    private val scheduler = AlarmScheduler(app)

    val alarms: StateFlow<List<Alarm>> = repository.alarms.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MILLIS),
        initialValue = emptyList(),
    )

    val targetQrValue: StateFlow<String?> = repository.targetQrValue.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MILLIS),
        initialValue = null,
    )

    /** Test mode state: true = user may lower volume, false = enforce max. Default true. */
    val testMode: StateFlow<Boolean> = repository.testMode.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MILLIS),
        initialValue = true,
    )

    /** Ringtone URI saved by the user, or null for default alarm tone. */
    val ringtoneUri: StateFlow<String?> = repository.ringtoneUri.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MILLIS),
        initialValue = null,
    )

    private val _exactAlarmAllowed = MutableStateFlow(scheduler.canScheduleExactAlarms())
    val exactAlarmAllowed: StateFlow<Boolean> = _exactAlarmAllowed

    private val _fullScreenIntentAllowed = MutableStateFlow(readFullScreenIntentAllowed())
    val fullScreenIntentAllowed: StateFlow<Boolean> = _fullScreenIntentAllowed

    fun addAlarm(hour: Int, minute: Int, label: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val stored = repository.upsert(
                Alarm(id = 0L, hour = hour, minute = minute, label = label.trim(), enabled = true),
            )
            scheduler.schedule(stored)
        }
    }

    fun toggleAlarm(alarm: Alarm, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setEnabled(alarm.id, enabled)
            // schedule() cancels the PendingIntent by itself when the alarm is disabled.
            scheduler.schedule(alarm.copy(enabled = enabled))
        }
    }

    fun deleteAlarm(alarm: Alarm) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.delete(alarm.id)
            scheduler.cancel(alarm.id)
        }
    }

    fun saveTargetQr(rawValue: String) {
        val trimmed = rawValue.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) { repository.setTargetQrValue(trimmed) }
    }

    /** Re-reads the permissions that the user can flip while the app is in Settings. */
    fun refreshPermissions() {
        _exactAlarmAllowed.value = scheduler.canScheduleExactAlarms()
        _fullScreenIntentAllowed.value = readFullScreenIntentAllowed()
    }

    /** Re-arms every stored alarm, e.g. after a reboot-like state change or a permission grant. */
    fun rescheduleAll() {
        viewModelScope.launch(Dispatchers.IO) {
            scheduler.rescheduleAll(repository.alarms.first())
        }
    }

    /** Settings screen for the SCHEDULE_EXACT_ALARM grant. */
    fun exactAlarmSettingsIntent(): Intent = scheduler.exactAlarmPermissionIntent()

    /** Settings screen for the Android 14+ full-screen-intent grant. */
    fun fullScreenIntentSettingsIntent(): Intent {
        val packageUri = Uri.parse("package:${app.packageName}")
        val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT
        } else {
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS
        }
        return Intent(action, packageUri)
    }

    /** Below Android 14 the full-screen intent has no separate grant, so it is always allowed. */
    private fun readFullScreenIntentAllowed(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        return try {
            val notificationManager =
                app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.canUseFullScreenIntent()
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read the full-screen intent grant: ${e.message}")
            true
        }
    }

    /** Enable or disable test mode (no forced max volume). */
    fun setTestMode(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) { repository.setTestMode(enabled) }
    }

    /** Save a ringtone URI chosen by the user via system picker. */
    fun saveRingtoneUri(uri: String?) {
        viewModelScope.launch(Dispatchers.IO) { repository.setRingtoneUri(uri) }
    }

    private companion object {
        const val TAG = "HomeViewModel"
        const val SUBSCRIPTION_TIMEOUT_MILLIS = 5_000L
    }
}

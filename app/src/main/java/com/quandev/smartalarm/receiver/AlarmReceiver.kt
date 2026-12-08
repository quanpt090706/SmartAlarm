package com.quandev.smartalarm.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.quandev.smartalarm.common.AlarmActions
import com.quandev.smartalarm.data.AlarmRepository
import com.quandev.smartalarm.domain.AlarmScheduler
import com.quandev.smartalarm.service.AlarmService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Entry point for the system: AlarmManager trigger plus the reboot / time-change events
 * that would otherwise drop already-scheduled alarms.
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            AlarmActions.ACTION_TRIGGER_ALARM -> handleTrigger(context, intent)
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> handleReschedule(context)
            else -> Log.w(TAG, "Ignoring unexpected action ${intent.action}")
        }
    }

    private fun handleTrigger(context: Context, intent: Intent) {
        val alarmId = intent.getLongExtra(AlarmActions.EXTRA_ALARM_ID, -1L)
        Log.i(TAG, "Alarm $alarmId triggered")

        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            action = AlarmActions.ACTION_START_ALARM
            putExtra(AlarmActions.EXTRA_ALARM_ID, alarmId)
        }
        try {
            ContextCompat.startForegroundService(context, serviceIntent)
        } catch (e: Exception) {
            // Foreground-service launch restrictions must never crash the receiver;
            // without the service the alarm simply stays silent.
            Log.e(TAG, "Unable to start AlarmService for alarm $alarmId: ${e.message}")
        }

        scheduleNextOccurrence(context, alarmId)
    }

    /** Re-arms the daily recurrence right after the alarm fired. */
    private fun scheduleNextOccurrence(context: Context, alarmId: Long) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val alarm = AlarmRepository.getInstance(appContext).alarms.first()
                    .firstOrNull { it.id == alarmId }
                if (alarm != null && alarm.enabled) {
                    AlarmScheduler(appContext).schedule(alarm)
                } else {
                    Log.i(TAG, "Alarm $alarmId is gone or disabled, next occurrence skipped")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to reschedule alarm $alarmId: ${e.message}")
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun handleReschedule(context: Context) {
        val appContext = context.applicationContext
        val scheduler = AlarmScheduler(appContext)
        if (!scheduler.canScheduleExactAlarms()) {
            Log.w(TAG, "SCHEDULE_EXACT_ALARM not granted; alarms will not fire until enabled in Settings")
        }
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val alarms = AlarmRepository.getInstance(appContext).alarms.first()
                scheduler.rescheduleAll(alarms)
                Log.i(TAG, "Rescheduled ${alarms.count { it.enabled }} enabled alarms")
            } catch (e: Exception) {
                Log.e(TAG, "Reschedule after ${context} system change failed: ${e.message}")
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "AlarmReceiver"
    }
}

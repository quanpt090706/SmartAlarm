package com.quandev.smartalarm.domain

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.quandev.smartalarm.MainActivity
import com.quandev.smartalarm.common.AlarmActions
import com.quandev.smartalarm.data.Alarm
import com.quandev.smartalarm.receiver.AlarmReceiver
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Thin wrapper over AlarmManager.setAlarmClock(), the only sanctioned way to fire an
 * exact alarm that wakes the device out of Doze mode (see AGENTS.md).
 */
class AlarmScheduler(context: Context) {

    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    /** Schedules the next occurrence of [alarm]; disabled alarms are cancelled instead. */
    fun schedule(alarm: Alarm) {
        if (!alarm.enabled) {
            cancel(alarm.id)
            return
        }
        val triggerAtMillis = nextTriggerMillis(alarm)
        val operation = PendingIntent.getBroadcast(
            appContext,
            alarm.id.hashCode(),
            triggerIntent(alarm.id),
            PENDING_INTENT_FLAGS,
        )
        val showIntent = PendingIntent.getActivity(
            appContext,
            alarm.id.hashCode(),
            showIntent(),
            PENDING_INTENT_FLAGS,
        )
        try {
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent),
                operation,
            )
            Log.d(TAG, "Scheduled alarm ${alarm.id} for $triggerAtMillis")
        } catch (e: SecurityException) {
            Log.e(TAG, "Missing SCHEDULE_EXACT_ALARM permission, cannot schedule alarm ${alarm.id}", e)
        }
    }

    fun cancel(alarmId: Long) {
        val operation = PendingIntent.getBroadcast(
            appContext,
            alarmId.hashCode(),
            triggerIntent(alarmId),
            PENDING_INTENT_FLAGS,
        )
        alarmManager.cancel(operation)
        operation.cancel()
        Log.d(TAG, "Cancelled alarm $alarmId")
    }

    fun rescheduleAll(alarms: List<Alarm>) {
        alarms.forEach { alarm ->
            if (alarm.enabled) schedule(alarm) else cancel(alarm.id)
        }
    }

    fun canScheduleExactAlarms(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

    /** Settings screen the UI should launch when [canScheduleExactAlarms] is false. */
    fun exactAlarmPermissionIntent(): Intent {
        val packageUri = Uri.parse("package:${appContext.packageName}")
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
        }
    }

    /** Today when the alarm time is still in the future, tomorrow otherwise. */
    private fun nextTriggerMillis(alarm: Alarm): Long {
        val now = ZonedDateTime.now()
        var next = now.toLocalDate()
            .atTime(alarm.hour, alarm.minute)
            .atZone(ZoneId.systemDefault())
        if (!next.isAfter(now)) {
            next = next.plusDays(1)
        }
        return next.toInstant().toEpochMilli()
    }

    private fun triggerIntent(alarmId: Long): Intent =
        Intent(appContext, AlarmReceiver::class.java).apply {
            action = AlarmActions.ACTION_TRIGGER_ALARM
            putExtra(AlarmActions.EXTRA_ALARM_ID, alarmId)
        }

    private fun showIntent(): Intent =
        Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }

    companion object {
        private const val TAG = "AlarmScheduler"
        private const val PENDING_INTENT_FLAGS =
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}

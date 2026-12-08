package com.quandev.smartalarm.common

/**
 * Shared action / extra contract between [com.quandev.smartalarm.domain.AlarmScheduler],
 * [com.quandev.smartalarm.receiver.AlarmReceiver], [com.quandev.smartalarm.service.AlarmService]
 * and the wake UI. Keeping them in one place guarantees the intents always match.
 */
object AlarmActions {

    /** Broadcast sent by AlarmManager when a scheduled alarm fires. */
    const val ACTION_TRIGGER_ALARM = "com.quandev.smartalarm.action.TRIGGER_ALARM"

    /** Service action that starts ringing (foreground + audio + vibration). */
    const val ACTION_START_ALARM = "com.quandev.smartalarm.action.START_ALARM"

    /** Service action that silences the alarm and tears the service down. */
    const val ACTION_STOP_ALARM = "com.quandev.smartalarm.action.STOP_ALARM"

    /** Long extra carrying the alarm id on both broadcast and service intents. */
    const val EXTRA_ALARM_ID = "com.quandev.smartalarm.extra.ALARM_ID"
}

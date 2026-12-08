package com.quandev.smartalarm.data

import org.json.JSONObject

/**
 * A daily recurring alarm. [id] is stable across app restarts and is used as the
 * AlarmManager PendingIntent request code, so it must never change once assigned.
 */
data class Alarm(
    val id: Long,
    val hour: Int,
    val minute: Int,
    val label: String = "",
    val enabled: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put(KEY_ID, id)
        put(KEY_HOUR, hour)
        put(KEY_MINUTE, minute)
        put(KEY_LABEL, label)
        put(KEY_ENABLED, enabled)
    }

    companion object {
        private const val KEY_ID = "id"
        private const val KEY_HOUR = "hour"
        private const val KEY_MINUTE = "minute"
        private const val KEY_LABEL = "label"
        private const val KEY_ENABLED = "enabled"

        /** Returns null when the payload is malformed so one bad entry cannot break the whole list. */
        fun fromJson(json: JSONObject): Alarm? = runCatching {
            val id = json.getLong(KEY_ID)
            if (id <= 0L) return null
            Alarm(
                id = id,
                hour = json.optInt(KEY_HOUR).coerceIn(0, 23),
                minute = json.optInt(KEY_MINUTE).coerceIn(0, 59),
                label = json.optString(KEY_LABEL, ""),
                enabled = json.optBoolean(KEY_ENABLED, true),
            )
        }.getOrNull()
    }
}

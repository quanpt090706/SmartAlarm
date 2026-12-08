package com.quandev.smartalarm.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import java.io.IOException

// Single DataStore instance per process; the property delegate keeps it.
private val Context.alarmDataStore: DataStore<Preferences> by preferencesDataStore(name = "smart_alarm_prefs")

/**
 * Persistence layer backed by Preferences DataStore.
 * The alarm list lives in one JSON string key so it can be read atomically.
 */
class AlarmRepository private constructor(context: Context) {

    private val dataStore = context.applicationContext.alarmDataStore

    /** A corrupted/unreadable preferences file must not crash collectors; fall back to empty. */
    private val preferences = dataStore.data.catch { e ->
        if (e is IOException) {
            Log.w(TAG, "Unable to read alarm preferences: ${e.message}")
            emit(emptyPreferences())
        } else {
            throw e
        }
    }

    val alarms: Flow<List<Alarm>> = preferences.map { prefs -> decodeAlarms(prefs[KEY_ALARMS_JSON]) }

    val targetQrValue: Flow<String?> = preferences.map { prefs -> prefs[KEY_TARGET_QR_VALUE] }

    /** Test mode: true = user may lower volume (no forced max), false = enforce max volume. Default true. */
    private val KEY_TEST_MODE = booleanPreferencesKey("test_mode")

    /** Ringtone URI saved by the user (persisted via SAF + FLAG_GRANT_READ_URI_PERMISSION). */
    private val KEY_RINGTONE_URI = stringPreferencesKey("ringtone_uri")

    val testMode: Flow<Boolean> = preferences.map { prefs -> prefs[KEY_TEST_MODE] ?: true }

    val ringtoneUri: Flow<String?> = preferences.map { prefs -> prefs[KEY_RINGTONE_URI] }

    /** Creates or replaces the alarm with the same id. Returns the stored alarm (with generated id when new). */
    suspend fun upsert(alarm: Alarm): Alarm {
        val stored = if (alarm.id <= 0L) alarm.copy(id = System.currentTimeMillis()) else alarm
        dataStore.edit { prefs ->
            val current = decodeAlarms(prefs[KEY_ALARMS_JSON])
            val updated = if (current.any { it.id == stored.id }) {
                current.map { if (it.id == stored.id) stored else it }
            } else {
                current + stored
            }
            prefs[KEY_ALARMS_JSON] = encodeAlarms(updated.sortedBy { it.hour * 60 + it.minute })
        }
        return stored
    }

    suspend fun delete(alarmId: Long) {
        dataStore.edit { prefs ->
            val remaining = decodeAlarms(prefs[KEY_ALARMS_JSON]).filterNot { it.id == alarmId }
            prefs[KEY_ALARMS_JSON] = encodeAlarms(remaining)
        }
    }

    suspend fun setEnabled(alarmId: Long, enabled: Boolean) {
        dataStore.edit { prefs ->
            val updated = decodeAlarms(prefs[KEY_ALARMS_JSON]).map {
                if (it.id == alarmId) it.copy(enabled = enabled) else it
            }
            prefs[KEY_ALARMS_JSON] = encodeAlarms(updated)
        }
    }

    suspend fun setTargetQrValue(value: String) {
        dataStore.edit { prefs -> prefs[KEY_TARGET_QR_VALUE] = value }
    }

    suspend fun setTestMode(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_TEST_MODE] = enabled }
    }

    suspend fun setRingtoneUri(uri: String?) {
        dataStore.edit { prefs ->
            if (uri == null) {
                prefs.remove(KEY_RINGTONE_URI)
            } else {
                prefs[KEY_RINGTONE_URI] = uri
            }
        }
    }

    private fun decodeAlarms(raw: String?): List<Alarm> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val json = runCatching { array.getJSONObject(index) }.getOrNull() ?: return@mapNotNull null
                Alarm.fromJson(json)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Stored alarm list is corrupted, starting empty: ${e.message}")
            emptyList()
        }
    }

    private fun encodeAlarms(alarms: List<Alarm>): String {
        val array = JSONArray()
        alarms.forEach { array.put(it.toJson()) }
        return array.toString()
    }

    companion object {
        private const val TAG = "AlarmRepository"

        private val KEY_ALARMS_JSON = stringPreferencesKey("alarms_json")
        private val KEY_TARGET_QR_VALUE = stringPreferencesKey("target_qr_value")

        @Volatile
        private var instance: AlarmRepository? = null

        /** Process-wide singleton so Service/Receiver and UI share the same DataStore handle. */
        fun getInstance(context: Context): AlarmRepository = instance ?: synchronized(this) {
            instance ?: AlarmRepository(context.applicationContext).also { instance = it }
        }
    }
}

package com.myrouter.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.deviceMetaDataStore by preferencesDataStore(name = "device_metadata")

class DeviceMetadataStore(private val context: Context) {

    val nicknames: Flow<Map<String, String>> = context.deviceMetaDataStore.data.map { prefs ->
        decodeStringMap(prefs[KEY_NICKNAMES])
    }

    val seenDevices: Flow<Map<String, Long>> = context.deviceMetaDataStore.data.map { prefs ->
        decodeLongMap(prefs[KEY_SEEN])
    }

    suspend fun setNickname(mac: String, nickname: String) {
        context.deviceMetaDataStore.edit { prefs ->
            val current = decodeStringMap(prefs[KEY_NICKNAMES]).toMutableMap()
            val cleaned = nickname.trim()
            if (cleaned.isEmpty()) current.remove(mac) else current[mac] = cleaned
            prefs[KEY_NICKNAMES] = JSONObject(current as Map<*, *>).toString()
        }
    }

    /**
     * Records newly seen MAC addresses and returns the set of MACs that were seen for the first time
     * during this refresh (so the UI can show the "New" badge).
     */
    suspend fun markDevicesSeen(macs: Collection<String>, nowMs: Long = System.currentTimeMillis()): Set<String> {
        val current = seenDevices.first().toMutableMap()
        val isFirstSeed = current.isEmpty()
        val newlySeen = mutableSetOf<String>()

        for (mac in macs) {
            if (!current.containsKey(mac)) {
                current[mac] = nowMs
                if (!isFirstSeed) newlySeen.add(mac)
            }
        }

        context.deviceMetaDataStore.edit { prefs ->
            val obj = JSONObject()
            current.forEach { (k, v) -> obj.put(k, v) }
            prefs[KEY_SEEN] = obj.toString()
        }
        return newlySeen
    }

    suspend fun clearAll() {
        context.deviceMetaDataStore.edit { it.clear() }
    }

    private fun decodeStringMap(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { key -> put(key, obj.optString(key)) }
            }
        }.getOrDefault(emptyMap())
    }

    private fun decodeLongMap(raw: String?): Map<String, Long> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { key -> put(key, obj.optLong(key, 0L)) }
            }
        }.getOrDefault(emptyMap())
    }

    companion object {
        private val KEY_NICKNAMES = stringPreferencesKey("nicknames_json")
        private val KEY_SEEN = stringPreferencesKey("seen_macs_json")
    }
}

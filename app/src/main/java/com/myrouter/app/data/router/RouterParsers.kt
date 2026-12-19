package com.myrouter.app.data.router

import com.myrouter.app.data.model.AclMode
import com.myrouter.app.data.model.AclState
import com.myrouter.app.data.model.BlockedAclEntry
import com.myrouter.app.data.model.RouterDevice
import org.json.JSONArray
import org.json.JSONObject

/**
 * Tolerant parsers for Fiberhome HG6145D2 / HG61xx JSON responses.
 * Unknown or missing fields never crash the app.
 */
object RouterParsers {

    fun normalizeMac(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val hex = raw.replace(Regex("[^0-9A-Fa-f]"), "").uppercase()
        if (hex.length != 12) return ""
        return hex.chunked(2).joinToString(":")
    }

    fun parseDeviceName(rawJson: String, fallback: String = "Fiberhome HG6145D2"): String {
        val root = safeObject(rawJson) ?: return fallback
        val candidates = listOf(
            root.optString("device_name"),
            root.optString("ModelName"),
            root.optString("model_name"),
            root.optString("ProductClass"),
            root.optString("name"),
            root.optJSONObject("data")?.optString("device_name").orEmpty(),
            root.optJSONObject("data")?.optString("ModelName").orEmpty(),
            root.optJSONObject("data")?.optString("ProductClass").orEmpty(),
            root.optJSONObject("data")?.optString("model").orEmpty()
        )
        return candidates.firstOrNull { it.isNotBlank() && it != "null" } ?: fallback
    }

    fun parseConnectedDevices(rawJson: String): List<RouterDevice> {
        val array = findDeviceArray(rawJson) ?: return emptyList()
        val result = mutableListOf<RouterDevice>()
        val seen = mutableSetOf<String>()

        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val mac = normalizeMac(
                firstNonBlank(obj, "MACAddress", "mac", "MacAddress", "mac_addr", "hwaddr", "MAC")
            )
            if (mac.isEmpty() || !seen.add(mac)) continue

            val host = firstNonBlank(obj, "HostName", "host_name", "hostname", "DeviceName", "name")
            val ip = firstNonBlank(obj, "IPAddress", "ip", "ip_addr", "IP", "IpAddress")
            val rawBand = firstNonBlank(obj, "Band", "band", "frequency", "Radio", "ssid", "SSID")
            val band = normalizeBand(rawBand)
            val rssi = parseRssi(firstNonBlank(obj, "RSSI", "rssi", "signal", "SignalStrength", "signal_strength"))

            result.add(
                RouterDevice(
                    mac = mac,
                    hostName = host,
                    ip = ip,
                    band = band,
                    rssi = rssi,
                    isOnline = true
                )
            )
        }
        return result
    }

    fun parseAclState(rawJson: String): AclState {
        val root = safeObject(rawJson) ?: return AclState(AclMode.UNKNOWN, false, emptyList())
        val container = root.optJSONObject("data") ?: root

        val enableRaw = firstNonBlank(container, "acl_enable", "enable", "Enable", "mac_filter_enable", "filter_enable")
        val enabled = enableRaw == "1" || enableRaw.equals("true", ignoreCase = true) || enableRaw.equals("on", ignoreCase = true)

        val modeRaw = firstNonBlank(container, "acl_mode", "mode", "policy", "Policy", "filter_mode", "mac_filter_mode")
            .lowercase()

        val mode = when {
            modeRaw in listOf("allow", "whitelist", "white", "permit", "1", "white_list") -> AclMode.WHITELIST
            modeRaw in listOf("deny", "blacklist", "black", "block", "reject", "2", "0", "black_list") -> AclMode.BLACKLIST
            modeRaw.isBlank() -> AclMode.BLACKLIST
            else -> AclMode.UNKNOWN
        }

        val entriesArray = findFirstArray(
            container,
            listOf("mac_list", "acl_list", "rules", "list", "filter_list", "entries", "MacFilterList")
        )
        val entries = mutableListOf<BlockedAclEntry>()
        val seen = mutableSetOf<String>()

        if (entriesArray != null) {
            for (i in 0 until entriesArray.length()) {
                when (val item = entriesArray.opt(i)) {
                    is String -> {
                        val mac = normalizeMac(item)
                        if (mac.isNotEmpty() && seen.add(mac)) {
                            entries.add(BlockedAclEntry(mac = mac, name = ""))
                        }
                    }
                    is JSONObject -> {
                        val mac = normalizeMac(
                            firstNonBlank(item, "mac", "MACAddress", "mac_addr", "MacAddress", "MAC")
                        )
                        if (mac.isNotEmpty() && seen.add(mac)) {
                            val name = firstNonBlank(item, "name", "description", "comment", "HostName", "device_name")
                            entries.add(BlockedAclEntry(mac = mac, name = name))
                        }
                    }
                }
            }
        }

        return AclState(
            mode = mode,
            enabled = enabled,
            blockedEntries = entries
        )
    }

    fun isSessionExpiredPayload(rawJson: String): Boolean {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return true
        if (trimmed.contains("login_ed.html", ignoreCase = true) ||
            trimmed.contains("login_inter.html", ignoreCase = true) ||
            trimmed.contains("session_timeout", ignoreCase = true) ||
            trimmed.contains("unauthorized", ignoreCase = true)
        ) {
            return true
        }
        val obj = safeObject(trimmed) ?: return false
        val code = obj.opt("session_valid")?.toString()
        if (code == "0" || code.equals("false", ignoreCase = true)) return true
        return false
    }

    private fun safeObject(rawJson: String): JSONObject? =
        runCatching { JSONObject(rawJson.trim()) }.getOrNull()

    private fun findDeviceArray(rawJson: String): JSONArray? {
        val trimmed = rawJson.trim()
        if (trimmed.startsWith("[")) {
            return runCatching { JSONArray(trimmed) }.getOrNull()
        }
        val root = safeObject(trimmed) ?: return null
        val keys = listOf(
            "wifi_clients", "clients", "devices", "host_list", "hosts",
            "lan_devices", "wlan_clients", "associated_devices", "list", "data"
        )
        findFirstArray(root, keys)?.let { return it }
        val dataObj = root.optJSONObject("data")
        if (dataObj != null) {
            findFirstArray(dataObj, keys)?.let { return it }
        }
        return null
    }

    private fun findFirstArray(obj: JSONObject, keys: List<String>): JSONArray? {
        for (key in keys) {
            val arr = obj.optJSONArray(key)
            if (arr != null) return arr
        }
        return null
    }

    private fun firstNonBlank(obj: JSONObject, vararg keys: String): String {
        for (key in keys) {
            if (obj.has(key)) {
                val value = obj.optString(key, "").trim()
                if (value.isNotEmpty() && value != "null") return value
            }
        }
        return ""
    }

    private fun normalizeBand(raw: String): String {
        val lower = raw.lowercase()
        return when {
            lower.contains("5") || lower.contains("ac") || lower.contains("ax5") -> "5 GHz"
            lower.contains("2.4") || lower.contains("2g") || lower.contains("bgn") -> "2.4 GHz"
            else -> "Wi-Fi"
        }
    }

    private fun parseRssi(raw: String): Int? {
        if (raw.isBlank()) return null
        val match = Regex("-?\\d+").find(raw) ?: return null
        val num = match.value.toIntOrNull() ?: return null
        return when {
            num in -110..-10 -> num
            num in 0..100 -> -100 + (num / 2)
            else -> null
        }
    }
}

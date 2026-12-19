package com.myrouter.app.data.model

enum class DeviceIconKind {
    PHONE,
    LAPTOP,
    TV,
    UNKNOWN
}

enum class AclMode {
    BLACKLIST,
    WHITELIST,
    UNKNOWN
}

enum class AppLanguage(val code: String, val isRtl: Boolean) {
    ARABIC("ar", true),
    ENGLISH("en", false);

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: ARABIC
    }
}

enum class AppThemeMode(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class RefreshIntervalOption(val seconds: Int) {
    SEC_15(15),
    SEC_30(30),
    SEC_60(60),
    OFF(0);

    companion object {
        fun fromSeconds(seconds: Int): RefreshIntervalOption =
            entries.firstOrNull { it.seconds == seconds } ?: SEC_30
    }
}

enum class SortOption {
    NAME,
    SIGNAL,
    NEWEST
}

data class RouterCredentials(
    val routerIp: String,
    val username: String,
    val password: String
)

data class RouterDevice(
    val mac: String,
    val hostName: String,
    val ip: String,
    val band: String,
    val rssi: Int?,
    val isOnline: Boolean = true,
    val isBlocked: Boolean = false,
    val isThisPhone: Boolean = false,
    val isNew: Boolean = false,
    val nickname: String? = null,
    val firstSeenEpochMs: Long = 0L
) {
    fun displayName(unknownFallback: String): String {
        val nick = nickname?.trim().orEmpty()
        if (nick.isNotEmpty()) return nick
        val host = hostName.trim()
        if (host.isNotEmpty()) return host
        return unknownFallback
    }

    val iconKind: DeviceIconKind
        get() {
            val probe = (nickname.orEmpty() + " " + hostName).lowercase()
            return when {
                listOf("iphone", "android", "galaxy", "redmi", "xiaomi", "oppo", "realme", "pixel", "phone", "honor", "vivo", "huawei").any { probe.contains(it) } ->
                    DeviceIconKind.PHONE
                listOf("macbook", "laptop", "desktop", "thinkpad", "dell", "hp-", "lenovo", "pc", "windows", "ubuntu").any { probe.contains(it) } ->
                    DeviceIconKind.LAPTOP
                listOf("tv", "samsung-tv", "lgwebos", "bravia", "appletv", "chromecast", "firetv", "box", "smart").any { probe.contains(it) } ->
                    DeviceIconKind.TV
                else -> DeviceIconKind.UNKNOWN
            }
        }

    val signalLevel: Int
        get() = when {
            rssi == null -> 2
            rssi >= -55 -> 4
            rssi >= -67 -> 3
            rssi >= -78 -> 2
            else -> 1
        }
}

data class BlockedAclEntry(
    val mac: String,
    val name: String
)

data class AclState(
    val mode: AclMode,
    val enabled: Boolean,
    val blockedEntries: List<BlockedAclEntry>
)

data class RouterMethodsConfig(
    val wifiClients: String = "",
    val aclGet: String = "",
    val aclAdd: String = "",
    val aclDelete: String = ""
)

data class PendingCertificatePrompt(
    val host: String,
    val fingerprintSha256: String,
    val previousFingerprintSha256: String?,
    val isMismatch: Boolean
)

data class CapturedCall(
    val id: String,
    val timestampMs: Long,
    val httpMethod: String,
    val ajaxMethod: String,
    val requestJson: String,
    val responseJson: String
)

enum class LearnedRole {
    NONE,
    CLIENTS,
    ACL_GET,
    ACL_ADD,
    ACL_DELETE
}

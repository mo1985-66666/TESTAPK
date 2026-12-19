package com.myrouter.app.data.local

import android.content.Context
import android.net.ConnectivityManager
import java.net.Inet4Address

class NetworkInfoHelper(private val context: Context) {

    fun getCurrentPhoneIp(): String? {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return null
        val network = cm.activeNetwork ?: return null
        val props = cm.getLinkProperties(network) ?: return null
        return props.linkAddresses
            .mapNotNull { it.address as? Inet4Address }
            .firstOrNull { !it.isLoopbackAddress }
            ?.hostAddress
    }

    fun isValidLocalIpOrHost(input: String): Boolean {
        val trimmed = input.trim()
        val ipv4 = Regex("^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$")
        if (!ipv4.matches(trimmed)) return false
        return trimmed.startsWith("192.168.") ||
            trimmed.startsWith("10.") ||
            Regex("^172\\.(1[6-9]|2\\d|3[0-1])\\..*").matches(trimmed)
    }
}

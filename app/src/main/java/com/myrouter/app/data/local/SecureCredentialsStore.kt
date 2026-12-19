package com.myrouter.app.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.myrouter.app.data.model.RouterCredentials

class SecureCredentialsStore(context: Context) {

    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        context,
        "router_secure_prefs",
        MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun saveCredentials(credentials: RouterCredentials) {
        prefs.edit()
            .putString(KEY_ROUTER_IP, credentials.routerIp.trim())
            .putString(KEY_USERNAME, credentials.username.trim())
            .putString(KEY_PASSWORD, credentials.password)
            .apply()
    }

    fun loadCredentials(): RouterCredentials? {
        val ip = prefs.getString(KEY_ROUTER_IP, null) ?: return null
        val user = prefs.getString(KEY_USERNAME, null) ?: return null
        val pass = prefs.getString(KEY_PASSWORD, null) ?: return null
        if (ip.isBlank() || user.isBlank()) return null
        return RouterCredentials(ip, user, pass)
    }

    fun hasCredentials(): Boolean = loadCredentials() != null

    fun saveTrustedFingerprint(host: String, sha256: String) {
        prefs.edit().putString("$KEY_CERT_PREFIX${host.lowercase()}", sha256).apply()
    }

    fun getTrustedFingerprint(host: String): String? =
        prefs.getString("$KEY_CERT_PREFIX${host.lowercase()}", null)

    fun clearTrustedFingerprint(host: String) {
        prefs.edit().remove("$KEY_CERT_PREFIX${host.lowercase()}").apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val KEY_ROUTER_IP = "router_ip"
        private const val KEY_USERNAME = "username"
        private const val KEY_PASSWORD = "password"
        private const val KEY_CERT_PREFIX = "cert_sha256_"
    }
}

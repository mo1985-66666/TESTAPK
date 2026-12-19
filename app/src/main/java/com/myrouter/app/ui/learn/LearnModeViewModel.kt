package com.myrouter.app.ui.learn

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myrouter.app.data.di.AppContainer
import com.myrouter.app.data.model.CapturedCall
import com.myrouter.app.data.model.LearnedRole
import com.myrouter.app.data.model.RouterMethodsConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

class LearnModeViewModel(private val container: AppContainer) : ViewModel() {

    private val _calls = MutableStateFlow<List<CapturedCall>>(emptyList())
    val calls: StateFlow<List<CapturedCall>> = _calls.asStateFlow()

    private val _assignments = MutableStateFlow<Map<String, LearnedRole>>(emptyMap())
    val assignments: StateFlow<Map<String, LearnedRole>> = _assignments.asStateFlow()

    private val _savedBanner = MutableStateFlow(false)
    val savedBanner: StateFlow<Boolean> = _savedBanner.asStateFlow()

    val routerIp: String
        get() = container.credentialsStore.loadCredentials()?.routerIp ?: "192.168.1.1"

    fun getTrustedFingerprint(host: String): String? =
        container.credentialsStore.getTrustedFingerprint(host)

    fun recordCall(httpMethod: String, ajaxMethod: String, rawRequest: String, rawResponse: String) {
        val maskedRequest = maskSensitiveFields(rawRequest)
        val entry = CapturedCall(
            id = UUID.randomUUID().toString(),
            timestampMs = System.currentTimeMillis(),
            httpMethod = httpMethod.uppercase(),
            ajaxMethod = ajaxMethod.ifBlank { "unknown" },
            requestJson = maskedRequest,
            responseJson = rawResponse.take(1500)
        )
        _calls.update { listOf(entry) + it.take(99) }
    }

    fun assignRole(ajaxMethod: String, role: LearnedRole) {
        _assignments.update { current ->
            val updated = current.toMutableMap()
            if (role == LearnedRole.NONE) {
                updated.remove(ajaxMethod)
            } else {
                updated[ajaxMethod] = role
            }
            updated
        }
        _savedBanner.value = false
    }

    fun clearLog() {
        _calls.value = emptyList()
    }

    fun saveOverrides() {
        val map = _assignments.value
        val config = RouterMethodsConfig(
            wifiClients = map.entries.firstOrNull { it.value == LearnedRole.CLIENTS }?.key.orEmpty(),
            aclGet = map.entries.firstOrNull { it.value == LearnedRole.ACL_GET }?.key.orEmpty(),
            aclAdd = map.entries.firstOrNull { it.value == LearnedRole.ACL_ADD }?.key.orEmpty(),
            aclDelete = map.entries.firstOrNull { it.value == LearnedRole.ACL_DELETE }?.key.orEmpty()
        )
        viewModelScope.launch {
            container.appPreferences.saveLearnedMethods(config)
            _savedBanner.value = true
        }
    }

    companion object {
        private val SENSITIVE_KEYS = listOf("loginpd", "loginpp", "password", "passwd", "pwd")

        fun maskSensitiveFields(raw: String): String {
            if (raw.isBlank()) return raw
            return runCatching {
                val obj = JSONObject(raw)
                SENSITIVE_KEYS.forEach { key ->
                    if (obj.has(key)) obj.put(key, "***MASKED***")
                }
                obj.toString()
            }.getOrElse {
                var sanitized = raw
                SENSITIVE_KEYS.forEach { key ->
                    sanitized = sanitized.replace(
                        Regex("""("$key"\s*:\s*")[^"]*(")"""),
                        "$1***MASKED***$2"
                    )
                    sanitized = sanitized.replace(
                        Regex("""($key=)[^&]*"""),
                        "$1***MASKED***"
                    )
                }
                sanitized
            }
        }
    }
}

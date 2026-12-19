package com.myrouter.app.data.router

import com.myrouter.app.data.local.AppPreferences
import com.myrouter.app.data.local.SecureCredentialsStore
import com.myrouter.app.data.model.AclMode
import com.myrouter.app.data.model.AclState
import com.myrouter.app.data.model.PendingCertificatePrompt
import com.myrouter.app.data.model.RouterCredentials
import com.myrouter.app.data.model.RouterDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

sealed class RouterLoginOutcome {
    data class Success(val routerModel: String) : RouterLoginOutcome()
    data class Failure(val code: LoginResultCode, val rawHint: String = "") : RouterLoginOutcome()
    data class CertError(val isChanged: Boolean) : RouterLoginOutcome()
    data object Timeout : RouterLoginOutcome()
}

sealed class RouterActionException(message: String) : Exception(message) {
    class MethodsNotConfigured : RouterActionException("METHODS_NOT_CONFIGURED")
    class WhitelistModeBlocked : RouterActionException("WHITELIST_MODE_BLOCKED")
    class SessionExpired : RouterActionException("SESSION_EXPIRED")
    class RemoteError(msg: String) : RouterActionException(msg)
}

class RouterClient(
    private val bridge: WebViewBridge,
    private val credentialsStore: SecureCredentialsStore,
    private val appPreferences: AppPreferences
) {
    private val mutex = Mutex()
    private val _pendingCertPrompt = MutableStateFlow<PendingCertificatePrompt?>(null)
    val pendingCertPrompt: StateFlow<PendingCertificatePrompt?> = _pendingCertPrompt.asStateFlow()

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _routerModel = MutableStateFlow("Fiberhome HG6145D2")
    val routerModel: StateFlow<String> = _routerModel.asStateFlow()

    init {
        bridge.onCertificatePrompt = { prompt ->
            _pendingCertPrompt.value = prompt
        }
    }

    fun respondToCertificatePrompt(trust: Boolean) {
        _pendingCertPrompt.value = null
        bridge.approvePendingCertificate(trust)
    }

    suspend fun login(credentials: RouterCredentials? = null): RouterLoginOutcome = mutex.withLock {
        val creds = credentials ?: credentialsStore.loadCredentials()
            ?: return@withLock RouterLoginOutcome.Failure(LoginResultCode.WRONG_CREDENTIALS)

        return@withLock try {
            val loadedUrl = try {
                bridge.loadPage(creds.routerIp, "/html/login_ed.html")
            } catch (_: IllegalStateException) {
                bridge.loadPage(creds.routerIp, "/html/login_inter.html")
            }

            if (loadedUrl.contains("/html/main_inter.html")) {
                val model = fetchDeviceNameInternal()
                _routerModel.value = model
                _isConnected.value = true
                return@withLock RouterLoginOutcome.Success(model)
            }

            val formOutcome = bridge.submitLoginForm(creds.username, creds.password)
            when (formOutcome) {
                LoginFormOutcome.Success -> {
                    val model = fetchDeviceNameInternal()
                    _routerModel.value = model
                    _isConnected.value = true
                    RouterLoginOutcome.Success(model)
                }
                LoginFormOutcome.MissingForm -> {
                    // Fallback to login_inter.html if login_ed.html had unexpected markup
                    bridge.loadPage(creds.routerIp, "/html/login_inter.html")
                    val retry = bridge.submitLoginForm(creds.username, creds.password)
                    if (retry is LoginFormOutcome.Success) {
                        val model = fetchDeviceNameInternal()
                        _routerModel.value = model
                        _isConnected.value = true
                        RouterLoginOutcome.Success(model)
                    } else {
                        val hint = (retry as? LoginFormOutcome.Failed)?.hint.orEmpty()
                        RouterLoginOutcome.Failure(LoginResultMapper.fromHintText(hint), hint)
                    }
                }
                is LoginFormOutcome.Failed -> {
                    RouterLoginOutcome.Failure(
                        LoginResultMapper.fromHintText(formOutcome.hint),
                        formOutcome.hint
                    )
                }
            }
        } catch (se: SecurityException) {
            _isConnected.value = false
            val isChanged = credentialsStore.getTrustedFingerprint(creds.routerIp) != null
            RouterLoginOutcome.CertError(isChanged = isChanged)
        } catch (_: Exception) {
            _isConnected.value = false
            RouterLoginOutcome.Timeout
        }
    }

    suspend fun getConnectedDevices(): List<RouterDevice> {
        val overrides = appPreferences.learnedMethods.first()
        val method = RouterMethods.resolveClients(overrides)
        if (method.isBlank()) throw RouterActionException.MethodsNotConfigured()

        val raw = executeWithAutoRelogin {
            bridge.callXhrGet(method)
        }
        return RouterParsers.parseConnectedDevices(raw)
    }

    suspend fun getBlockedDevices(): AclState {
        val overrides = appPreferences.learnedMethods.first()
        val method = RouterMethods.resolveAclGet(overrides)
        if (method.isBlank()) throw RouterActionException.MethodsNotConfigured()

        val raw = executeWithAutoRelogin {
            bridge.callXhrGet(method)
        }
        return RouterParsers.parseAclState(raw)
    }

    suspend fun blockDevice(mac: String, name: String): Unit {
        val overrides = appPreferences.learnedMethods.first()
        val addMethod = RouterMethods.resolveAclAdd(overrides)
        if (addMethod.isBlank()) throw RouterActionException.MethodsNotConfigured()

        // Safety invariant: verify router is NOT in whitelist/allow mode before changing anything
        val currentAcl = getBlockedDevices()
        if (currentAcl.mode == AclMode.WHITELIST) {
            throw RouterActionException.WhitelistModeBlocked()
        }

        val payload = JSONObject().apply {
            put("action", "add")
            put("acl_mode", "deny")
            put("mac", RouterParsers.normalizeMac(mac))
            put("name", name)
        }.toString()

        val raw = executeWithAutoRelogin {
            bridge.callXhrPost(addMethod, payload)
        }
        if (raw.contains("__error")) {
            throw RouterActionException.RemoteError(raw)
        }
    }

    suspend fun unblockDevice(mac: String): Unit {
        val overrides = appPreferences.learnedMethods.first()
        val deleteMethod = RouterMethods.resolveAclDelete(overrides)
        if (deleteMethod.isBlank()) throw RouterActionException.MethodsNotConfigured()

        val currentAcl = getBlockedDevices()
        if (currentAcl.mode == AclMode.WHITELIST) {
            throw RouterActionException.WhitelistModeBlocked()
        }

        val payload = JSONObject().apply {
            put("action", "delete")
            put("mac", RouterParsers.normalizeMac(mac))
        }.toString()

        val raw = executeWithAutoRelogin {
            bridge.callXhrPost(deleteMethod, payload)
        }
        if (raw.contains("__error")) {
            throw RouterActionException.RemoteError(raw)
        }
    }

    fun logout() {
        _isConnected.value = false
        bridge.logoutAndClearSession()
    }

    private suspend fun fetchDeviceNameInternal(): String {
        return runCatching {
            val raw = bridge.callXhrGet(RouterMethods.DEVICE_NAME)
            RouterParsers.parseDeviceName(raw)
        }.getOrDefault("Fiberhome HG6145D2")
    }

    private suspend fun executeWithAutoRelogin(call: suspend () -> String): String {
        val firstResponse = call()
        if (!RouterParsers.isSessionExpiredPayload(firstResponse)) {
            return firstResponse
        }
        // Auto-relogin once and retry the call
        val relogin = login()
        if (relogin !is RouterLoginOutcome.Success) {
            throw RouterActionException.SessionExpired()
        }
        val retryResponse = call()
        if (RouterParsers.isSessionExpiredPayload(retryResponse)) {
            throw RouterActionException.SessionExpired()
        }
        return retryResponse
    }
}

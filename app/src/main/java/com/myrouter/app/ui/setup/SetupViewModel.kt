package com.myrouter.app.ui.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myrouter.app.R
import com.myrouter.app.data.di.AppContainer
import com.myrouter.app.data.model.RouterCredentials
import com.myrouter.app.data.router.LoginResultMapper
import com.myrouter.app.data.router.RouterLoginOutcome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SetupUiState(
    val routerIp: String = "192.168.1.1",
    val username: String = "",
    val password: String = "",
    val passwordVisible: Boolean = false,
    val isConnecting: Boolean = false,
    val errorResId: Int? = null,
    val connectedModel: String? = null
)

class SetupViewModel(private val container: AppContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(SetupUiState())
    val uiState: StateFlow<SetupUiState> = _uiState.asStateFlow()

    init {
        container.credentialsStore.loadCredentials()?.let { saved ->
            _uiState.update {
                it.copy(routerIp = saved.routerIp, username = saved.username, password = saved.password)
            }
        }
    }

    fun onRouterIpChange(value: String) {
        _uiState.update { it.copy(routerIp = value, errorResId = null) }
    }

    fun onUsernameChange(value: String) {
        _uiState.update { it.copy(username = value, errorResId = null) }
    }

    fun onPasswordChange(value: String) {
        _uiState.update { it.copy(password = value, errorResId = null) }
    }

    fun togglePasswordVisibility() {
        _uiState.update { it.copy(passwordVisible = !it.passwordVisible) }
    }

    fun connect() {
        val state = _uiState.value
        val ip = state.routerIp.trim()
        val user = state.username.trim()
        val pass = state.password

        if (!container.networkInfoHelper.isValidLocalIpOrHost(ip)) {
            _uiState.update { it.copy(errorResId = R.string.validation_ip) }
            return
        }
        if (user.isBlank() || pass.isBlank()) {
            _uiState.update { it.copy(errorResId = R.string.validation_required) }
            return
        }

        val credentials = RouterCredentials(ip, user, pass)
        _uiState.update { it.copy(isConnecting = true, errorResId = null, connectedModel = null) }

        viewModelScope.launch {
            when (val outcome = container.routerClient.login(credentials)) {
                is RouterLoginOutcome.Success -> {
                    container.credentialsStore.saveCredentials(credentials)
                    _uiState.update {
                        it.copy(isConnecting = false, connectedModel = outcome.routerModel)
                    }
                }
                is RouterLoginOutcome.Failure -> {
                    _uiState.update {
                        it.copy(
                            isConnecting = false,
                            errorResId = LoginResultMapper.toMessageResId(outcome.code)
                        )
                    }
                }
                is RouterLoginOutcome.CertError -> {
                    _uiState.update {
                        it.copy(
                            isConnecting = false,
                            errorResId = if (outcome.isChanged) {
                                R.string.err_login_cert_changed
                            } else {
                                R.string.err_login_cert_rejected
                            }
                        )
                    }
                }
                RouterLoginOutcome.Timeout -> {
                    _uiState.update {
                        it.copy(isConnecting = false, errorResId = R.string.err_login_timeout)
                    }
                }
            }
        }
    }
}

package com.myrouter.app.ui.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myrouter.app.R
import com.myrouter.app.data.di.AppContainer
import com.myrouter.app.data.model.AclMode
import com.myrouter.app.data.model.RouterDevice
import com.myrouter.app.data.model.SortOption
import com.myrouter.app.data.router.RouterActionException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DevicesUiState(
    val routerModel: String = "Fiberhome HG6145D2",
    val isConnected: Boolean = false,
    val isRefreshing: Boolean = false,
    val isWhitelistWarning: Boolean = false,
    val isMethodsMissing: Boolean = false,
    val onlineDevices: List<RouterDevice> = emptyList(),
    val blockedDevices: List<RouterDevice> = emptyList(),
    val searchQuery: String = "",
    val sortOption: SortOption = SortOption.NAME,
    val lastUpdatedText: String = "—",
    val errorResId: Int? = null
)

sealed class DevicesEvent {
    data class ShowMessage(val messageResId: Int, val arg: String? = null) : DevicesEvent()
}

class DevicesViewModel(private val container: AppContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(DevicesUiState())
    val uiState: StateFlow<DevicesUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<DevicesEvent>()
    val events: SharedFlow<DevicesEvent> = _events.asSharedFlow()

    private var autoRefreshJob: Job? = null

    init {
        viewModelScope.launch {
            container.routerClient.routerModel.collect { model ->
                _uiState.update { it.copy(routerModel = model) }
            }
        }
        viewModelScope.launch {
            container.routerClient.isConnected.collect { connected ->
                _uiState.update { it.copy(isConnected = connected) }
            }
        }
        refresh()
    }

    fun startAutoRefresh() {
        autoRefreshJob?.cancel()
        autoRefreshJob = viewModelScope.launch {
            val interval = container.appPreferences.refreshInterval.first()
            if (interval.seconds <= 0) return@launch
            while (isActive) {
                delay(interval.seconds * 1000L)
                refresh()
            }
        }
    }

    fun stopAutoRefresh() {
        autoRefreshJob?.cancel()
        autoRefreshJob = null
    }

    fun onSearchChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun onSortChange(sortOption: SortOption) {
        _uiState.update { it.copy(sortOption = sortOption) }
    }

    fun refresh() {
        if (_uiState.value.isRefreshing) return
        _uiState.update { it.copy(isRefreshing = true, errorResId = null) }

        viewModelScope.launch {
            try {
                if (!_uiState.value.isConnected) {
                    container.routerClient.login()
                }
                val connected = container.routerClient.getConnectedDevices()
                val aclState = container.routerClient.getBlockedDevices()
                val nicknames = container.deviceMetadataStore.nicknames.first()
                val newlySeen = container.deviceMetadataStore.markDevicesSeen(connected.map { it.mac })
                val seenMap = container.deviceMetadataStore.seenDevices.first()
                val phoneIp = container.networkInfoHelper.getCurrentPhoneIp()
                val blockedMacSet = aclState.blockedEntries.map { it.mac }.toSet()

                val onlineMerged = connected.map { device ->
                    device.copy(
                        nickname = nicknames[device.mac],
                        isBlocked = blockedMacSet.contains(device.mac),
                        isThisPhone = !phoneIp.isNullOrBlank() && device.ip == phoneIp,
                        isNew = newlySeen.contains(device.mac),
                        firstSeenEpochMs = seenMap[device.mac] ?: 0L
                    )
                }

                val onlineByMac = onlineMerged.associateBy { it.mac }
                val blockedMerged = aclState.blockedEntries.map { entry ->
                    val live = onlineByMac[entry.mac]
                    live?.copy(isBlocked = true) ?: RouterDevice(
                        mac = entry.mac,
                        hostName = entry.name,
                        ip = "—",
                        band = "—",
                        rssi = null,
                        isOnline = false,
                        isBlocked = true,
                        nickname = nicknames[entry.mac],
                        firstSeenEpochMs = seenMap[entry.mac] ?: 0L
                    )
                }

                val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                _uiState.update {
                    it.copy(
                        isRefreshing = false,
                        isWhitelistWarning = aclState.mode == AclMode.WHITELIST,
                        isMethodsMissing = false,
                        onlineDevices = onlineMerged,
                        blockedDevices = blockedMerged,
                        lastUpdatedText = timeStr
                    )
                }
            } catch (_: RouterActionException.MethodsNotConfigured) {
                _uiState.update {
                    it.copy(
                        isRefreshing = false,
                        isMethodsMissing = true,
                        errorResId = R.string.err_methods_missing
                    )
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isRefreshing = false,
                        errorResId = R.string.err_login_failed
                    )
                }
            }
        }
    }

    fun blockDevice(device: RouterDevice, displayName: String) {
        if (device.isThisPhone) return
        viewModelScope.launch {
            try {
                container.routerClient.blockDevice(device.mac, displayName)
                _events.emit(DevicesEvent.ShowMessage(R.string.msg_blocked_ok, displayName))
                refresh()
            } catch (_: RouterActionException.WhitelistModeBlocked) {
                _uiState.update { it.copy(isWhitelistWarning = true) }
                _events.emit(DevicesEvent.ShowMessage(R.string.err_whitelist_mode))
            } catch (e: Exception) {
                _events.emit(DevicesEvent.ShowMessage(R.string.msg_action_failed, e.message))
            }
        }
    }

    fun unblockDevice(device: RouterDevice, displayName: String) {
        viewModelScope.launch {
            try {
                container.routerClient.unblockDevice(device.mac)
                _events.emit(DevicesEvent.ShowMessage(R.string.msg_unblocked_ok, displayName))
                refresh()
            } catch (_: RouterActionException.WhitelistModeBlocked) {
                _uiState.update { it.copy(isWhitelistWarning = true) }
                _events.emit(DevicesEvent.ShowMessage(R.string.err_whitelist_mode))
            } catch (e: Exception) {
                _events.emit(DevicesEvent.ShowMessage(R.string.msg_action_failed, e.message))
            }
        }
    }

    fun renameDevice(mac: String, newNickname: String) {
        viewModelScope.launch {
            container.deviceMetadataStore.setNickname(mac, newNickname)
            refresh()
        }
    }
}

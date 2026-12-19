package com.myrouter.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myrouter.app.data.di.AppContainer
import com.myrouter.app.data.model.AppLanguage
import com.myrouter.app.data.model.AppThemeMode
import com.myrouter.app.data.model.RefreshIntervalOption
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    val language: StateFlow<AppLanguage> = container.appPreferences.language
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppLanguage.ARABIC)

    val themeMode: StateFlow<AppThemeMode> = container.appPreferences.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppThemeMode.SYSTEM)

    val refreshInterval: StateFlow<RefreshIntervalOption> = container.appPreferences.refreshInterval
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RefreshIntervalOption.SEC_30)

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { container.appPreferences.setLanguage(language) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { container.appPreferences.setThemeMode(mode) }
    }

    fun setRefreshInterval(option: RefreshIntervalOption) {
        viewModelScope.launch { container.appPreferences.setRefreshInterval(option) }
    }

    fun logout() {
        container.routerClient.logout()
    }

    fun forgetRouter(onDone: () -> Unit) {
        viewModelScope.launch {
            container.routerClient.logout()
            container.credentialsStore.clearAll()
            container.deviceMetadataStore.clearAll()
            container.appPreferences.clearAll()
            onDone()
        }
    }
}

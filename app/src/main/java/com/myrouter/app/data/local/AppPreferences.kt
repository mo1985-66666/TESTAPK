package com.myrouter.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.myrouter.app.data.model.AppLanguage
import com.myrouter.app.data.model.AppThemeMode
import com.myrouter.app.data.model.RefreshIntervalOption
import com.myrouter.app.data.model.RouterMethodsConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.appPrefsDataStore by preferencesDataStore(name = "my_router_settings")

class AppPreferences(private val context: Context) {

    val language: Flow<AppLanguage> = context.appPrefsDataStore.data.map { prefs ->
        AppLanguage.fromCode(prefs[KEY_LANGUAGE])
    }

    val themeMode: Flow<AppThemeMode> = context.appPrefsDataStore.data.map { prefs ->
        AppThemeMode.fromKey(prefs[KEY_THEME])
    }

    val refreshInterval: Flow<RefreshIntervalOption> = context.appPrefsDataStore.data.map { prefs ->
        RefreshIntervalOption.fromSeconds(prefs[KEY_REFRESH_SEC] ?: 30)
    }

    val learnedMethods: Flow<RouterMethodsConfig> = context.appPrefsDataStore.data.map { prefs ->
        RouterMethodsConfig(
            wifiClients = prefs[KEY_METHOD_CLIENTS].orEmpty(),
            aclGet = prefs[KEY_METHOD_ACL_GET].orEmpty(),
            aclAdd = prefs[KEY_METHOD_ACL_ADD].orEmpty(),
            aclDelete = prefs[KEY_METHOD_ACL_DELETE].orEmpty()
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.appPrefsDataStore.edit { it[KEY_LANGUAGE] = language.code }
    }

    suspend fun setThemeMode(themeMode: AppThemeMode) {
        context.appPrefsDataStore.edit { it[KEY_THEME] = themeMode.key }
    }

    suspend fun setRefreshInterval(option: RefreshIntervalOption) {
        context.appPrefsDataStore.edit { it[KEY_REFRESH_SEC] = option.seconds }
    }

    suspend fun saveLearnedMethods(config: RouterMethodsConfig) {
        context.appPrefsDataStore.edit {
            it[KEY_METHOD_CLIENTS] = config.wifiClients.trim()
            it[KEY_METHOD_ACL_GET] = config.aclGet.trim()
            it[KEY_METHOD_ACL_ADD] = config.aclAdd.trim()
            it[KEY_METHOD_ACL_DELETE] = config.aclDelete.trim()
        }
    }

    suspend fun clearAll() {
        context.appPrefsDataStore.edit { it.clear() }
    }

    companion object {
        private val KEY_LANGUAGE = stringPreferencesKey("language")
        private val KEY_THEME = stringPreferencesKey("theme_mode")
        private val KEY_REFRESH_SEC = intPreferencesKey("refresh_interval_sec")
        private val KEY_METHOD_CLIENTS = stringPreferencesKey("method_wifi_clients")
        private val KEY_METHOD_ACL_GET = stringPreferencesKey("method_acl_get")
        private val KEY_METHOD_ACL_ADD = stringPreferencesKey("method_acl_add")
        private val KEY_METHOD_ACL_DELETE = stringPreferencesKey("method_acl_delete")
    }
}

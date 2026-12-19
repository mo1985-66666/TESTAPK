package com.myrouter.app.data.di

import android.content.Context
import com.myrouter.app.data.local.AppPreferences
import com.myrouter.app.data.local.DeviceMetadataStore
import com.myrouter.app.data.local.NetworkInfoHelper
import com.myrouter.app.data.local.SecureCredentialsStore
import com.myrouter.app.data.router.RouterClient
import com.myrouter.app.data.router.WebViewBridge

class AppContainer(context: Context) {
    val credentialsStore = SecureCredentialsStore(context)
    val appPreferences = AppPreferences(context)
    val deviceMetadataStore = DeviceMetadataStore(context)
    val networkInfoHelper = NetworkInfoHelper(context)
    val webViewBridge = WebViewBridge(context, credentialsStore)
    val routerClient = RouterClient(webViewBridge, credentialsStore, appPreferences)
}

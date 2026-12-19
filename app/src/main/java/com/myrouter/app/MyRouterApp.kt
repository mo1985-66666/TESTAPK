package com.myrouter.app

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.myrouter.app.data.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MyRouterApp : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var backgroundLogoutJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)

        // Automatically release the single Fiberhome admin session after 2 minutes in background
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                backgroundLogoutJob?.cancel()
                backgroundLogoutJob = null
            }

            override fun onStop(owner: LifecycleOwner) {
                backgroundLogoutJob?.cancel()
                backgroundLogoutJob = appScope.launch {
                    delay(BACKGROUND_LOGOUT_MS)
                    container.routerClient.logout()
                }
            }
        })
    }

    companion object {
        private const val BACKGROUND_LOGOUT_MS = 120_000L
    }
}

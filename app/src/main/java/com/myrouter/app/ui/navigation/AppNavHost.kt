package com.myrouter.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.myrouter.app.data.di.AppContainer
import com.myrouter.app.ui.components.CertificateTrustDialog
import com.myrouter.app.ui.devices.DevicesScreen
import com.myrouter.app.ui.devices.DevicesViewModel
import com.myrouter.app.ui.learn.LearnModeScreen
import com.myrouter.app.ui.learn.LearnModeViewModel
import com.myrouter.app.ui.settings.SettingsScreen
import com.myrouter.app.ui.settings.SettingsViewModel
import com.myrouter.app.ui.setup.SetupScreen
import com.myrouter.app.ui.setup.SetupViewModel
import com.myrouter.app.ui.webview.FullRouterWebViewScreen

object Routes {
    const val SETUP = "setup"
    const val DEVICES = "devices"
    const val SETTINGS = "settings"
    const val LEARN = "learn"
    const val FULL_ROUTER = "full_router"
}

@Composable
fun AppNavHost(container: AppContainer) {
    val navController = rememberNavController()
    val pendingCert by container.routerClient.pendingCertPrompt.collectAsState()

    val startDestination = remember {
        if (container.credentialsStore.hasCredentials()) Routes.DEVICES else Routes.SETUP
    }

    pendingCert?.let { prompt ->
        CertificateTrustDialog(
            prompt = prompt,
            onTrust = { container.routerClient.respondToCertificatePrompt(trust = true) },
            onCancel = { container.routerClient.respondToCertificatePrompt(trust = false) }
        )
    }

    NavHost(navController = navController, startDestination = startDestination) {
        composable(Routes.SETUP) {
            val vm = remember { SetupViewModel(container) }
            SetupScreen(
                viewModel = vm,
                onConnected = {
                    navController.navigate(Routes.DEVICES) {
                        popUpTo(Routes.SETUP) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.DEVICES) {
            val vm = remember { DevicesViewModel(container) }
            DevicesScreen(
                viewModel = vm,
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenLearnMode = { navController.navigate(Routes.LEARN) }
            )
        }

        composable(Routes.SETTINGS) {
            val vm = remember { SettingsViewModel(container) }
            SettingsScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
                onOpenSetup = {
                    navController.navigate(Routes.SETUP) {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onOpenFullRouter = { navController.navigate(Routes.FULL_ROUTER) },
                onOpenLearnMode = { navController.navigate(Routes.LEARN) }
            )
        }

        composable(Routes.LEARN) {
            val vm = remember { LearnModeViewModel(container) }
            LearnModeScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.FULL_ROUTER) {
            FullRouterWebViewScreen(
                container = container,
                onBack = { navController.popBackStack() }
            )
        }
    }
}

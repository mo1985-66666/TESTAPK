package com.myrouter.app

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.myrouter.app.data.model.AppLanguage
import com.myrouter.app.data.model.AppThemeMode
import com.myrouter.app.ui.navigation.AppNavHost
import com.myrouter.app.ui.theme.MyRouterTheme
import java.util.Locale

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as MyRouterApp).container

        setContent {
            val language by container.appPreferences.language.collectAsState(initial = AppLanguage.ARABIC)
            val themeMode by container.appPreferences.themeMode.collectAsState(initial = AppThemeMode.SYSTEM)
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }

            val baseContext = LocalContext.current
            val localizedContext = remember(baseContext, language) {
                val locale = Locale(language.code)
                Locale.setDefault(locale)
                val config = Configuration(baseContext.resources.configuration)
                config.setLocale(locale)
                config.setLayoutDirection(locale)
                baseContext.createConfigurationContext(config)
            }

            val layoutDirection = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalLayoutDirection provides layoutDirection
            ) {
                MyRouterTheme(darkTheme = darkTheme, dynamicColor = true) {
                    AppNavHost(container = container)
                }
            }
        }
    }
}

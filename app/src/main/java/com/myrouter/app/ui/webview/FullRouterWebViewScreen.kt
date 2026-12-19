package com.myrouter.app.ui.webview

import android.annotation.SuppressLint
import android.net.Uri
import android.net.http.SslError
import android.webkit.SslErrorHandler
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import com.myrouter.app.R
import com.myrouter.app.data.di.AppContainer
import com.myrouter.app.data.router.CertificateHelper

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun FullRouterWebViewScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val routerHost = container.credentialsStore.loadCredentials()?.routerIp ?: "192.168.1.1"
    val trustedFp = container.credentialsStore.getTrustedFingerprint(routerHost)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.full_router_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                }
            )
        }
    ) { padding ->
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val host = request?.url?.host ?: return true
                            return !host.equals(routerHost, ignoreCase = true)
                        }

                        override fun onReceivedSslError(
                            view: WebView?,
                            handler: SslErrorHandler?,
                            error: SslError?
                        ) {
                            val host = Uri.parse(error?.url ?: "").host.orEmpty()
                            val fp = CertificateHelper.sha256Fingerprint(error?.certificate)
                            if (host.equals(routerHost, ignoreCase = true) &&
                                trustedFp != null &&
                                trustedFp.equals(fp, ignoreCase = true)
                            ) {
                                handler?.proceed()
                            } else {
                                handler?.cancel()
                            }
                        }
                    }
                    loadUrl("https://$routerHost/html/main_inter.html")
                }
            }
        )
    }
}

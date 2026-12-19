package com.myrouter.app.data.router

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.myrouter.app.BuildConfig
import com.myrouter.app.data.local.SecureCredentialsStore
import com.myrouter.app.data.model.PendingCertificatePrompt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * Manages a single off-screen WebView running the Fiberhome web UI directly so
 * fhencrypt() and XOR response decoding remain inside the router's own JavaScript.
 */
class WebViewBridge(
    private val context: Context,
    private val credentialsStore: SecureCredentialsStore
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var webView: WebView? = null
    private var allowedHost: String = ""
    private var pendingSslHandler: SslErrorHandler? = null
    private var pendingSslFingerprint: String? = null
    private var sslPromptCallback: ((PendingCertificatePrompt) -> Unit)? = null
    private var pageLoadDeferred: CompletableDeferred<String>? = null
    private var loginUrlDeferred: CompletableDeferred<Boolean>? = null

    private val pendingRequests = ConcurrentHashMap<String, CompletableDeferred<String>>()

    var onCertificatePrompt: ((PendingCertificatePrompt) -> Unit)?
        get() = sslPromptCallback
        set(value) { sslPromptCallback = value }

    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    private fun ensureWebView(): WebView {
        val existing = webView
        if (existing != null) return existing

        return WebView(context.applicationContext).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW

            addJavascriptInterface(JsBridge(), "AndroidBridge")
            webViewClient = BridgeWebViewClient()
            webView = this
        }
    }

    fun approvePendingCertificate(trustAndSave: Boolean) {
        mainHandler.post {
            val handler = pendingSslHandler
            val fp = pendingSslFingerprint
            val host = allowedHost
            pendingSslHandler = null
            pendingSslFingerprint = null
            if (trustAndSave && !fp.isNullOrBlank() && host.isNotBlank()) {
                credentialsStore.saveTrustedFingerprint(host, fp)
                handler?.proceed()
            } else {
                handler?.cancel()
                pageLoadDeferred?.completeExceptionally(SecurityException("CERT_REJECTED"))
                loginUrlDeferred?.completeExceptionally(SecurityException("CERT_REJECTED"))
            }
        }
    }

    suspend fun loadPage(routerIp: String, path: String, timeoutMs: Long = 15_000L): String {
        allowedHost = routerIp.trim()
        val deferred = CompletableDeferred<String>()
        pageLoadDeferred = deferred

        mainHandler.post {
            val wv = ensureWebView()
            wv.loadUrl("https://$allowedHost$path")
        }

        return withTimeoutOrNull(timeoutMs) { deferred.await() }
            ?: throw IllegalStateException("TIMEOUT")
    }

    suspend fun submitLoginForm(username: String, password: String, timeoutMs: Long = 15_000L): LoginFormOutcome {
        val deferred = CompletableDeferred<Boolean>()
        loginUrlDeferred = deferred

        val userJs = JSONObject.quote(username)
        val passJs = JSONObject.quote(password)

        val script = """
            (function() {
                var u = document.getElementById('user_name');
                var p = document.getElementById('loginpp');
                if (!u || !p || typeof onlogin !== 'function') {
                    return 'MISSING_FORM';
                }
                u.value = $userJs;
                p.value = $passJs;
                try {
                    onlogin(1);
                    return 'SUBMITTED';
                } catch (e) {
                    return 'ERROR:' + String(e);
                }
            })();
        """.trimIndent()

        val submitResult = evaluateJs(script)
        if (submitResult.contains("MISSING_FORM")) {
            return LoginFormOutcome.MissingForm
        }

        val reachedMain = withTimeoutOrNull(timeoutMs) { deferred.await() } ?: false
        if (reachedMain) return LoginFormOutcome.Success

        val hintScript = """
            (function() {
                var h = document.getElementById('login_error_hint');
                return h ? (h.innerText || h.textContent || '') : '';
            })();
        """.trimIndent()
        val hintText = evaluateJs(hintScript).trim('"')
        return LoginFormOutcome.Failed(hintText)
    }

    suspend fun callXhrGet(method: String, timeoutMs: Long = 15_000L): String {
        return callXhr(isPost = false, method = method, payloadJson = null, timeoutMs = timeoutMs)
    }

    suspend fun callXhrPost(method: String, payloadJson: String, timeoutMs: Long = 15_000L): String {
        return callXhr(isPost = true, method = method, payloadJson = payloadJson, timeoutMs = timeoutMs)
    }

    private suspend fun callXhr(
        isPost: Boolean,
        method: String,
        payloadJson: String?,
        timeoutMs: Long
    ): String {
        val requestId = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<String>()
        pendingRequests[requestId] = deferred

        val methodJs = JSONObject.quote(method)
        val reqIdJs = JSONObject.quote(requestId)
        val payloadExpr = if (payloadJson.isNullOrBlank()) "null" else payloadJson

        val script = if (isPost) {
            """
            (function() {
                if (typeof XHR === 'undefined' || !XHR.post) {
                    AndroidBridge.onResult($reqIdJs, JSON.stringify({__error:'XHR_MISSING'}));
                    return;
                }
                try {
                    XHR.post($methodJs, $payloadExpr, function(data) {
                        var out = (typeof data === 'string') ? data : JSON.stringify(data || {});
                        AndroidBridge.onResult($reqIdJs, out);
                    });
                } catch (e) {
                    AndroidBridge.onResult($reqIdJs, JSON.stringify({__error:String(e)}));
                }
            })();
            """.trimIndent()
        } else {
            """
            (function() {
                if (typeof XHR === 'undefined' || !XHR.get) {
                    AndroidBridge.onResult($reqIdJs, JSON.stringify({__error:'XHR_MISSING'}));
                    return;
                }
                try {
                    XHR.get($methodJs, null, function(data) {
                        var out = (typeof data === 'string') ? data : JSON.stringify(data || {});
                        AndroidBridge.onResult($reqIdJs, out);
                    });
                } catch (e) {
                    AndroidBridge.onResult($reqIdJs, JSON.stringify({__error:String(e)}));
                }
            })();
            """.trimIndent()
        }

        mainHandler.post {
            ensureWebView().evaluateJavascript(script, null)
        }

        return try {
            withTimeoutOrNull(timeoutMs) { deferred.await() }
                ?: throw IllegalStateException("TIMEOUT")
        } finally {
            pendingRequests.remove(requestId)
        }
    }

    suspend fun evaluateJs(script: String): String = suspendCancellableCoroutine { cont ->
        mainHandler.post {
            ensureWebView().evaluateJavascript(script) { value ->
                if (cont.isActive) cont.resume(value ?: "")
            }
        }
    }

    fun logoutAndClearSession() {
        mainHandler.post {
            val wv = webView ?: return@post
            wv.evaluateJavascript(
                "(function(){try{if(typeof onlogout==='function')onlogout();else if(typeof XHR!=='undefined')XHR.post('do_logout',null,function(){});}catch(e){}})();",
                null
            )
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            wv.clearCache(true)
            wv.loadUrl("about:blank")
        }
        pendingRequests.values.forEach { it.cancel() }
        pendingRequests.clear()
    }

    fun destroy() {
        logoutAndClearSession()
        mainHandler.post {
            webView?.destroy()
            webView = null
        }
    }

    private inner class JsBridge {
        @JavascriptInterface
        fun onResult(requestId: String, json: String) {
            if (BuildConfig.DEBUG) {
                Log.d("WebViewBridge", "Result [$requestId]: ${json.take(300)}")
            }
            pendingRequests.remove(requestId)?.complete(json)
        }
    }

    private inner class BridgeWebViewClient : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
            val host = request?.url?.host ?: return true
            // Strictly allow navigation only to the configured router IP
            return host != allowedHost
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            val safeUrl = url.orEmpty()
            pageLoadDeferred?.let { def ->
                if (!def.isCompleted) def.complete(safeUrl)
            }
            if (safeUrl.contains("/html/main_inter.html")) {
                loginUrlDeferred?.let { def ->
                    if (!def.isCompleted) def.complete(true)
                }
            }
        }

        override fun onReceivedError(
            view: WebView?,
            request: WebResourceRequest?,
            error: WebResourceError?
        ) {
            if (request?.isForMainFrame == true) {
                pageLoadDeferred?.let { def ->
                    if (!def.isCompleted) def.completeExceptionally(
                        IllegalStateException(error?.description?.toString() ?: "LOAD_ERROR")
                    )
                }
            }
        }

        override fun onReceivedSslError(
            view: WebView?,
            handler: SslErrorHandler?,
            error: SslError?
        ) {
            if (handler == null || error == null) return
            val host = Uri.parse(error.url ?: "").host.orEmpty()

            // Cancel every host that does not match the user-configured router IP
            if (allowedHost.isBlank() || !host.equals(allowedHost, ignoreCase = true)) {
                handler.cancel()
                return
            }

            val fingerprint = CertificateHelper.sha256Fingerprint(error.certificate)
            if (fingerprint.isNullOrBlank()) {
                handler.cancel()
                return
            }

            val savedFingerprint = credentialsStore.getTrustedFingerprint(allowedHost)
            when {
                savedFingerprint == null -> {
                    pendingSslHandler = handler
                    pendingSslFingerprint = fingerprint
                    sslPromptCallback?.invoke(
                        PendingCertificatePrompt(
                            host = allowedHost,
                            fingerprintSha256 = fingerprint,
                            previousFingerprintSha256 = null,
                            isMismatch = false
                        )
                    )
                }
                savedFingerprint.equals(fingerprint, ignoreCase = true) -> {
                    handler.proceed()
                }
                else -> {
                    // Certificate changed — block by default and warn the user
                    pendingSslHandler = handler
                    pendingSslFingerprint = fingerprint
                    sslPromptCallback?.invoke(
                        PendingCertificatePrompt(
                            host = allowedHost,
                            fingerprintSha256 = fingerprint,
                            previousFingerprintSha256 = savedFingerprint,
                            isMismatch = true
                        )
                    )
                }
            }
        }
    }
}

sealed class LoginFormOutcome {
    data object Success : LoginFormOutcome()
    data object MissingForm : LoginFormOutcome()
    data class Failed(val hint: String) : LoginFormOutcome()
}

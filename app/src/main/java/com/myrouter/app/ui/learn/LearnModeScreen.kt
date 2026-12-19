package com.myrouter.app.ui.learn

import android.annotation.SuppressLint
import android.net.Uri
import android.net.http.SslError
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.myrouter.app.R
import com.myrouter.app.data.model.LearnedRole
import com.myrouter.app.data.router.CertificateHelper

class LearnModeBridge(
    private val onCaptured: (httpMethod: String, ajaxMethod: String, req: String, res: String) -> Unit
) {
    @JavascriptInterface
    fun onCapture(httpMethod: String, ajaxMethod: String, requestJson: String, responseJson: String) {
        onCaptured(httpMethod, ajaxMethod, requestJson, responseJson)
    }
}

private const val LEARN_INTERCEPTOR_JS = """
(function() {
  if (window.__myRouterHooked) return;
  window.__myRouterHooked = true;

  function mask(obj) {
    try {
      var copy = JSON.parse(typeof obj === 'string' ? obj : JSON.stringify(obj || {}));
      ['loginpd','loginpp','password','passwd','pwd'].forEach(function(k) {
        if (copy && Object.prototype.hasOwnProperty.call(copy, k)) copy[k] = '***MASKED***';
      });
      return JSON.stringify(copy);
    } catch (e) {
      return String(obj || '');
    }
  }

  if (typeof XHR !== 'undefined') {
    var origGet = XHR.get;
    if (origGet) {
      XHR.get = function(method, data, cb) {
        return origGet.call(XHR, method, data, function(res) {
          try { LearnBridge.onCapture('GET', String(method), mask(data), typeof res === 'string' ? res : JSON.stringify(res || {})); } catch(e){}
          if (cb) cb(res);
        });
      };
    }
    var origPost = XHR.post;
    if (origPost) {
      XHR.post = function(method, data, cb) {
        return origPost.call(XHR, method, data, function(res) {
          try { LearnBridge.onCapture('POST', String(method), mask(data), typeof res === 'string' ? res : JSON.stringify(res || {})); } catch(e){}
          if (cb) cb(res);
        });
      };
    }
  }

  var origOpen = XMLHttpRequest.prototype.open;
  var origSend = XMLHttpRequest.prototype.send;
  XMLHttpRequest.prototype.open = function(method, url) {
    this.__mrMethod = method;
    this.__mrUrl = url;
    return origOpen.apply(this, arguments);
  };
  XMLHttpRequest.prototype.send = function(body) {
    var self = this;
    this.addEventListener('load', function() {
      var match = (self.__mrUrl || '').match(/ajaxmethod=([^&]+)/);
      var ajaxName = match ? decodeURIComponent(match[1]) : (self.__mrUrl || '');
      try { LearnBridge.onCapture(self.__mrMethod || 'XHR', ajaxName, mask(body), self.responseText || ''); } catch(e){}
    });
    return origSend.apply(this, arguments);
  };
})();
"""

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
@Composable
fun LearnModeScreen(
    viewModel: LearnModeViewModel,
    onBack: () -> Unit
) {
    val calls by viewModel.calls.collectAsState()
    val assignments by viewModel.assignments.collectAsState()
    val saved by viewModel.savedBanner.collectAsState()
    var tab by remember { mutableIntStateOf(0) }
    val routerHost = viewModel.routerIp

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.learn_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (tab == 1) {
                        IconButton(onClick = viewModel::clearLog) {
                            Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.learn_clear))
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Text(
                text = stringResource(R.string.learn_instructions),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                SegmentedButton(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                ) {
                    Text(stringResource(R.string.learn_tab_browser))
                }
                SegmentedButton(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) {
                    Text(stringResource(R.string.learn_tab_calls, calls.size))
                }
            }

            if (tab == 0) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            addJavascriptInterface(
                                LearnModeBridge { m, ajax, req, res ->
                                    viewModel.recordCall(m, ajax, req, res)
                                },
                                "LearnBridge"
                            )
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    view?.evaluateJavascript(LEARN_INTERCEPTOR_JS, null)
                                }

                                override fun onReceivedSslError(
                                    view: WebView?,
                                    handler: SslErrorHandler?,
                                    error: SslError?
                                ) {
                                    val host = Uri.parse(error?.url ?: "").host.orEmpty()
                                    val savedFp = viewModel.getTrustedFingerprint(routerHost)
                                    val currentFp = CertificateHelper.sha256Fingerprint(error?.certificate)
                                    if (host.equals(routerHost, ignoreCase = true) &&
                                        savedFp != null &&
                                        savedFp.equals(currentFp, ignoreCase = true)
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
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (calls.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.learn_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(calls, key = { it.id }) { call ->
                            var expanded by remember { mutableStateOf(false) }
                            val currentRole = assignments[call.ajaxMethod] ?: LearnedRole.NONE

                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${call.httpMethod} · ${call.ajaxMethod}",
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    if (call.requestJson.isNotBlank()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = "REQ: ${call.requestJson}",
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "RES: ${call.responseJson.take(240)}",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    ExposedDropdownMenuBox(
                                        expanded = expanded,
                                        onExpandedChange = { expanded = !expanded }
                                    ) {
                                        OutlinedTextField(
                                            readOnly = true,
                                            value = roleLabel(currentRole),
                                            onValueChange = {},
                                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                                            modifier = Modifier
                                                .menuAnchor(androidx.compose.material3.MenuAnchorType.PrimaryNotEditable)
                                                .fillMaxWidth()
                                        )
                                        ExposedDropdownMenu(
                                            expanded = expanded,
                                            onDismissRequest = { expanded = false }
                                        ) {
                                            LearnedRole.entries.forEach { role ->
                                                DropdownMenuItem(
                                                    text = { Text(roleLabel(role)) },
                                                    onClick = {
                                                        viewModel.assignRole(call.ajaxMethod, role)
                                                        expanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Column(modifier = Modifier.padding(16.dp)) {
                    if (saved) {
                        Text(
                            text = stringResource(R.string.learn_saved),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                    Button(
                        onClick = viewModel::saveOverrides,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Text(stringResource(R.string.learn_save_overrides))
                    }
                }
            }
        }
    }
}

@Composable
private fun roleLabel(role: LearnedRole): String = when (role) {
    LearnedRole.NONE -> stringResource(R.string.assign_none)
    LearnedRole.CLIENTS -> stringResource(R.string.assign_clients)
    LearnedRole.ACL_GET -> stringResource(R.string.assign_acl_get)
    LearnedRole.ACL_ADD -> stringResource(R.string.assign_acl_add)
    LearnedRole.ACL_DELETE -> stringResource(R.string.assign_acl_delete)
}

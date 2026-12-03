package ru.bezkupyur.app.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ru.bezkupyur.app.data.YandexMusicApi

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YandexAuthDialog(
    onToken: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var manualMode by remember { mutableStateOf(false) }
    var manualToken by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Вход в Яндекс ID", modifier = Modifier.weight(1f))
                    TextButton(onClick = { manualMode = !manualMode }) {
                        Text(if (manualMode) "Браузер" else "Токен вручную")
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Закрыть")
                    }
                }

                if (manualMode) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Вставьте OAuth-токен Яндекс Музыки:")
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = manualToken,
                            onValueChange = { manualToken = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("y0_AgA...") },
                            singleLine = true
                        )
                        Spacer(Modifier.height(12.dp))
                        Row {
                            Button(
                                onClick = { onToken(manualToken) },
                                enabled = manualToken.isNotBlank()
                            ) {
                                Text("Войти")
                            }
                            Spacer(Modifier.width(8.dp))
                            OutlinedButton(onClick = onDismiss) {
                                Text("Отмена")
                            }
                        }
                    }
                } else {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            CookieManager.getInstance().setAcceptCookie(true)
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                webViewClient = object : WebViewClient() {
                                    private fun checkUrl(url: String?): Boolean {
                                        if (url == null) return false
                                        val match = Regex("""access_token=([^&]+)""").find(url)
                                        if (match != null) {
                                            onToken(match.groupValues[1])
                                            return true
                                        }
                                        return false
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView,
                                        request: WebResourceRequest
                                    ): Boolean = checkUrl(request.url.toString())

                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        checkUrl(url)
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        checkUrl(url)
                                    }
                                }
                                loadUrl(YandexMusicApi.OAUTH_URL)
                            }
                        }
                    )
                }
            }
        }
    }
}

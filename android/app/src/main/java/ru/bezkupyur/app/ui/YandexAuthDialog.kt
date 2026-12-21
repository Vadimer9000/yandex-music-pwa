package ru.bezkupyur.app.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.widget.TextView
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
    var submitted by remember { mutableStateOf(false) }
    var browserError by remember { mutableStateOf(false) }
    val submit: (String) -> Unit = { token ->
        if (!submitted && token.isNotBlank()) {
            submitted = true
            onToken(token)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val view = LocalView.current
        val lightSystemBars = BgDark.luminance() >= 0.5f
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                if (android.os.Build.VERSION.SDK_INT >= 29) {
                    window.isStatusBarContrastEnforced = false
                    window.isNavigationBarContrastEnforced = false
                }
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = lightSystemBars
                    isAppearanceLightNavigationBars = lightSystemBars
                }
            }
        }
        Surface(modifier = Modifier.fillMaxSize(), color = BgDark, contentColor = Ink) {
            Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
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
                    Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                        Text(if (browserError) "Браузер недоступен. Можно войти с OAuth-токеном Яндекс Музыки" else "Вставьте OAuth-токен Яндекс Музыки")
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = manualToken,
                            onValueChange = { manualToken = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("y0_AgA...") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation()
                        )
                        Spacer(Modifier.height(12.dp))
                        Row {
                            Button(
                                onClick = { submit(manualToken.trim()) },
                                enabled = manualToken.isNotBlank() && !submitted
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
                        onRelease = { view -> if (view is WebView) view.destroy() },
                        factory = { ctx ->
                            try {
                                CookieManager.getInstance().setAcceptCookie(true)
                                WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                webViewClient = object : WebViewClient() {
                                    private fun checkUrl(url: String?): Boolean {
                                        if (url == null) return false
                                        val token = extractOAuthToken(url)
                                        if (token != null) {
                                            submit(token)
                                            return true
                                        }
                                        return false
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView,
                                        request: WebResourceRequest
                                    ): Boolean = checkUrl(request.url.toString()) ||
                                        request.url.scheme !in listOf("https", "http")

                                    override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                                        browserError = true
                                        manualMode = true
                                        return true
                                    }

                                    override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                                        if (request?.isForMainFrame == true) {
                                            browserError = true
                                            manualMode = true
                                        }
                                    }

                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        checkUrl(url)
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        checkUrl(url)
                                    }
                                }
                                loadUrl(YandexMusicApi.OAUTH_URL)
                            }
                            } catch (_: Exception) {
                                browserError = true
                                manualMode = true
                                TextView(ctx)
                            }
                        }
                    )
                }
            }
        }
    }
}

internal fun clearWebAuthCookies() {
    runCatching {
        CookieManager.getInstance().apply {
            removeAllCookies(null)
            flush()
        }
    }
}

// OAuth callbacks can be reported by several WebView hooks; submission is guarded above.
internal fun extractOAuthToken(url: String): String? = runCatching {
    val uri = Uri.parse(url)
    val host = uri.host.orEmpty().lowercase()
    if (uri.scheme != "https" || listOf("yandex.ru", "yandex.com").none { host == it || host.endsWith(".$it") }) return null
    val fragment = uri.fragment ?: return null
    Uri.parse("https://callback.invalid/?$fragment").getQueryParameter("access_token")?.takeIf { it.isNotBlank() }
}.getOrNull()

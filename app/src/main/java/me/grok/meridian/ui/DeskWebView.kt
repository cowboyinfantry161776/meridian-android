package me.grok.meridian.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import me.grok.meridian.data.DeskUrlPolicy
import me.grok.meridian.ui.theme.Accent
import me.grok.meridian.ui.theme.Ink
import me.grok.meridian.ui.theme.Muted
import me.grok.meridian.ui.theme.Paper
import java.io.ByteArrayInputStream

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun DeskWebView(baseUrl: String, modifier: Modifier = Modifier) {
    var progress by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var loadedUrl by remember { mutableStateOf(baseUrl) }
    val httpsUrl = baseUrl.takeIf { DeskUrlPolicy.isHttps(it) }

    Column(modifier = modifier.fillMaxSize().background(Ink)) {
        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier.fillMaxWidth(),
                color = Accent,
                trackColor = Paper,
            )
        }
        error?.let {
            Text(it, color = Muted, modifier = Modifier.padding(12.dp))
        }
        if (httpsUrl == null) {
            Text(
                "The Desk plate loads HTTPS URLs only.",
                color = Muted,
                modifier = Modifier.padding(12.dp),
            )
        } else {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    WebView(context).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        setBackgroundColor(0xFF141210.toInt())
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.javaScriptCanOpenWindowsAutomatically = true
                        settings.loadsImagesAutomatically = true
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.userAgentString = settings.userAgentString + " MeridianAndroid/1.0.1"
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val next = request?.url?.toString()
                                return !DeskUrlPolicy.isHttps(next)
                            }

                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): WebResourceResponse? {
                                val next = request?.url?.toString().orEmpty()
                                if (!DeskUrlPolicy.isAllowedResource(next)) {
                                    return WebResourceResponse(
                                        "text/plain",
                                        "utf-8",
                                        ByteArrayInputStream(ByteArray(0)),
                                    )
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (!DeskUrlPolicy.isHttps(url)) {
                                    view?.stopLoading()
                                    error = "The Desk plate loads HTTPS URLs only."
                                    return
                                }
                                error = null
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                resourceError: WebResourceError?,
                            ) {
                                if (request?.isForMainFrame == true) {
                                    error = "Could not load the desk plate. ${resourceError?.description ?: ""}".trim()
                                }
                            }
                        }
                        loadUrl(httpsUrl)
                        loadedUrl = httpsUrl
                    }
                },
                update = { view ->
                    if (loadedUrl != httpsUrl) {
                        view.loadUrl(httpsUrl)
                        loadedUrl = httpsUrl
                    }
                },
            )
        }
    }
}

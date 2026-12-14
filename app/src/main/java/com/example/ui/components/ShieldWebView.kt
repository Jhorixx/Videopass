package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.example.shield.AdBlockEngine
import com.example.shield.BlockReason
import com.example.shield.ShieldSettings
import com.example.ui.WebViewCommand
import java.io.ByteArrayInputStream

private class StreamShieldJsBridge(
    private val mainHandler: Handler,
    private val onCaptured: (url: String, sourceTag: String, mimeHint: String) -> Unit,
) {
    @JavascriptInterface
    fun onMediaCaptured(url: String?, sourceTag: String?, mimeHint: String?) {
        if (url.isNullOrBlank()) return
        mainHandler.post {
            onCaptured(url, sourceTag ?: "DOM scanner", mimeHint.orEmpty())
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ShieldWebView(
    modifier: Modifier = Modifier,
    lockedRootDomain: String?,
    settings: ShieldSettings,
    pendingCommand: WebViewCommand?,
    onCommandConsumed: () -> Unit,
    onProgressChanged: (Int) -> Unit,
    onPageStateChanged: (
        url: String?,
        title: String?,
        canGoBack: Boolean,
        canGoForward: Boolean,
        isLoading: Boolean,
    ) -> Unit,
    onBlockedEvent: (url: String, reason: BlockReason) -> Unit,
    onMediaCaptured: (url: String, sourceTag: String, mimeHint: String) -> Unit,
    onDownloadRequested: (url: String, mimeType: String) -> Unit,
    onCustomViewChanged: (View?, WebChromeClient.CustomViewCallback?) -> Unit,
) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    val latestLockedDomain by rememberUpdatedState(lockedRootDomain)
    val latestSettings by rememberUpdatedState(settings)
    val latestOnProgress by rememberUpdatedState(onProgressChanged)
    val latestOnPageState by rememberUpdatedState(onPageStateChanged)
    val latestOnBlocked by rememberUpdatedState(onBlockedEvent)
    val latestOnMedia by rememberUpdatedState(onMediaCaptured)
    val latestOnDownload by rememberUpdatedState(onDownloadRequested)
    val latestOnCustomView by rememberUpdatedState(onCustomViewChanged)

    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(pendingCommand, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        val cmd = pendingCommand ?: return@LaunchedEffect
        when (cmd) {
            is WebViewCommand.LoadUrl -> {
                wv.onResume()
                wv.loadUrl(cmd.url)
            }
            WebViewCommand.GoBack -> if (wv.canGoBack()) wv.goBack()
            WebViewCommand.GoForward -> if (wv.canGoForward()) wv.goForward()
            WebViewCommand.Reload -> wv.reload()
            WebViewCommand.StopLoading -> {
                wv.stopLoading()
                wv.loadUrl("about:blank")
            }
        }
        onCommandConsumed()
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                removeJavascriptInterface("StreamShieldBridge")
                destroy()
            }
            webViewRef = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = {
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                setBackgroundColor(android.graphics.Color.parseColor("#0B0E14"))

                this.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    javaScriptCanOpenWindowsAutomatically = false
                    setSupportMultipleWindows(true)
                    mediaPlaybackRequiresUserGesture = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    builtInZoomControls = true
                    displayZoomControls = false
                }

                addJavascriptInterface(
                    StreamShieldJsBridge(mainHandler) { url, sourceTag, mimeHint ->
                        latestOnMedia(url, sourceTag, mimeHint)
                    },
                    "StreamShieldBridge",
                )

                setDownloadListener { url, _, _, mimetype, _ ->
                    if (!url.isNullOrBlank() && AdBlockEngine.isHttpOrHttps(url)) {
                        latestOnDownload(url, mimetype.orEmpty())
                    }
                }

                webViewClient = object : WebViewClient() {
                    private fun injectShieldScript(view: WebView?) {
                        val s = latestSettings
                        val js = AdBlockEngine.buildShieldAndScannerScript(
                            adBlockCssEnabled = s.adBlockerEnabled,
                            antiAdblockEnabled = s.antiAdblockBypassEnabled,
                            popupBlockerEnabled = s.popupBlockerEnabled,
                        )
                        view?.evaluateJavascript(js, null)
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): Boolean {
                        val url = request?.url?.toString().orEmpty()
                        if (url.isBlank()) return false

                        val s = latestSettings
                        if (!AdBlockEngine.isHttpOrHttps(url)) {
                            if (s.popupBlockerEnabled) {
                                latestOnBlocked(url, BlockReason.EXTERNAL_SCHEME)
                                return true
                            }
                        }

                        if (s.adBlockerEnabled && AdBlockEngine.isAdUrl(url)) {
                            latestOnBlocked(url, BlockReason.AD_NETWORK)
                            return true
                        }

                        val locked = latestLockedDomain
                        if (
                            s.domainLockEnabled &&
                            request?.isForMainFrame == true &&
                            !locked.isNullOrBlank() &&
                            !AdBlockEngine.isSameRootDomain(url, locked)
                        ) {
                            latestOnBlocked(url, BlockReason.OFF_DOMAIN_REDIRECT)
                            return true
                        }

                        return false
                    }

                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): WebResourceResponse? {
                        val url = request?.url?.toString().orEmpty()
                        if (url.isBlank()) return null

                        val acceptHeader = request?.requestHeaders?.get("Accept").orEmpty()
                        val mimeHint = if (acceptHeader.contains("video/", ignoreCase = true)) {
                            "video/*"
                        } else {
                            ""
                        }

                        if (AdBlockEngine.detectStreamFormat(url, mimeHint) != null) {
                            mainHandler.post {
                                latestOnMedia(url, "Network intercept", mimeHint)
                            }
                        }

                        if (latestSettings.adBlockerEnabled && AdBlockEngine.isAdUrl(url)) {
                            mainHandler.post {
                                latestOnBlocked(url, BlockReason.AD_NETWORK)
                            }
                            return WebResourceResponse(
                                "text/plain",
                                "utf-8",
                                ByteArrayInputStream(ByteArray(0)),
                            )
                        }

                        return null
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        super.onPageStarted(view, url, favicon)
                        latestOnPageState(
                            url,
                            view?.title,
                            view?.canGoBack() == true,
                            view?.canGoForward() == true,
                            true,
                        )
                    }

                    override fun onPageCommitVisible(view: WebView?, url: String?) {
                        super.onPageCommitVisible(view, url)
                        injectShieldScript(view)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        injectShieldScript(view)
                        latestOnPageState(
                            url,
                            view?.title,
                            view?.canGoBack() == true,
                            view?.canGoForward() == true,
                            false,
                        )
                    }
                }

                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        super.onProgressChanged(view, newProgress)
                        latestOnProgress(newProgress)
                    }

                    override fun onReceivedTitle(view: WebView?, title: String?) {
                        super.onReceivedTitle(view, title)
                        latestOnPageState(
                            view?.url,
                            title,
                            view?.canGoBack() == true,
                            view?.canGoForward() == true,
                            false,
                        )
                    }

                    override fun onCreateWindow(
                        view: WebView?,
                        isDialog: Boolean,
                        isUserGesture: Boolean,
                        resultMsg: Message?,
                    ): Boolean {
                        if (latestSettings.popupBlockerEnabled) {
                            latestOnBlocked("window.open / pop-up", BlockReason.POPUP_WINDOW)
                            return false
                        }
                        return super.onCreateWindow(view, isDialog, isUserGesture, resultMsg)
                    }

                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                        latestOnCustomView(view, callback)
                    }

                    override fun onHideCustomView() {
                        latestOnCustomView(null, null)
                    }
                }

                webViewRef = this
            }
        },
        update = { view ->
            webViewRef = view
        },
    )
}

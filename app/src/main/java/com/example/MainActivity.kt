package com.example

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.BrowserViewModel
import com.example.ui.components.BrowserStartScreen
import com.example.ui.components.BrowserTopBar
import com.example.ui.components.MediaStreamsSheet
import com.example.ui.components.ShieldControlSheet
import com.example.ui.components.ShieldWebView
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StreamShieldTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            StreamShieldTheme {
                StreamShieldApp()
            }
        }
    }
}

@Composable
fun StreamShieldApp(
    viewModel: BrowserViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pendingCommand by viewModel.pendingCommand.collectAsStateWithLifecycle()
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showMediaSheet by remember { mutableStateOf(false) }
    var showShieldSheet by remember { mutableStateOf(false) }
    var customVideoView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    BackHandler(enabled = customVideoView != null || state.hasLoadedPage) {
        when {
            customVideoView != null -> {
                customViewCallback?.onCustomViewHidden()
                customVideoView = null
                customViewCallback = null
            }
            state.canGoBack -> viewModel.goBack()
            state.hasLoadedPage -> viewModel.returnHome()
        }
    }

    val handlePasteAndGo: () -> Unit = {
        val text = clipboardManager.getText()?.text?.trim().orEmpty()
        if (text.isNotEmpty()) {
            viewModel.submitUrl(text)
        } else {
            viewModel.showMessage("Clipboard is empty. Copy a streaming URL first.")
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBg,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.navigationBarsPadding(),
                )
            },
            topBar = {
                BrowserTopBar(
                    urlInput = state.urlInput,
                    lockedRootDomain = state.lockedRootDomain,
                    domainLockEnabled = state.settings.domainLockEnabled,
                    hasLoadedPage = state.hasLoadedPage,
                    canGoBack = state.canGoBack,
                    canGoForward = state.canGoForward,
                    progress = state.progress,
                    blockedCount = state.totalBlockedCount,
                    capturedStreamCount = state.capturedStreams.size,
                    downloadState = state.downloadState,
                    onUrlInputChanged = viewModel::onUrlInputChanged,
                    onSubmitUrl = { viewModel.submitUrl() },
                    onPasteAndGo = handlePasteAndGo,
                    onBackClick = viewModel::goBack,
                    onForwardClick = viewModel::goForward,
                    onReloadClick = viewModel::reload,
                    onHomeClick = viewModel::returnHome,
                    onOpenMediaSheet = { showMediaSheet = true },
                    onOpenShieldSheet = { showShieldSheet = true },
                )
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding(),
            ) {
                // Keep ShieldWebView mounted so WebView commands execute cleanly on URL submit
                ShieldWebView(
                    modifier = Modifier.fillMaxSize(),
                    lockedRootDomain = state.lockedRootDomain,
                    settings = state.settings,
                    pendingCommand = pendingCommand,
                    onCommandConsumed = viewModel::consumeCommand,
                    onProgressChanged = viewModel::onPageProgress,
                    onPageStateChanged = viewModel::onPageStateChanged,
                    onBlockedEvent = viewModel::recordBlockedEvent,
                    onMediaCaptured = viewModel::onMediaCaptured,
                    onCustomViewChanged = { view, callback ->
                        customVideoView = view
                        customViewCallback = callback
                    },
                )

                if (!state.hasLoadedPage) {
                    BrowserStartScreen(
                        onPasteAndGo = handlePasteAndGo,
                        onOpenShieldSettings = { showShieldSheet = true },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        // Fullscreen HTML5 video view overlay
        customVideoView?.let { videoView ->
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBg),
                factory = {
                    (videoView.parent as? ViewGroup)?.removeView(videoView)
                    videoView
                },
            )
        }

        if (showMediaSheet) {
            MediaStreamsSheet(
                streams = state.capturedStreams,
                downloadState = state.downloadState,
                onDismiss = { showMediaSheet = false },
                onDownloadStream = { stream ->
                    showMediaSheet = false
                    viewModel.downloadDirectMedia(stream)
                },
                onCopyStreamUrl = { stream ->
                    clipboardManager.setText(AnnotatedString(stream.url))
                    showMediaSheet = false
                    viewModel.showMessage("Stream URL copied to clipboard")
                },
                onClearStreams = viewModel::clearCapturedStreams,
            )
        }

        if (showShieldSheet) {
            ShieldControlSheet(
                totalBlockedCount = state.totalBlockedCount,
                lockedRootDomain = state.lockedRootDomain,
                settings = state.settings,
                blockedEvents = state.blockedEvents,
                onToggleDomainLock = viewModel::toggleDomainLock,
                onToggleAdBlocker = viewModel::toggleAdBlocker,
                onToggleAntiAdblock = viewModel::toggleAntiAdblockBypass,
                onTogglePopupBlocker = viewModel::togglePopupBlocker,
                onClearLog = viewModel::clearBlockedLog,
                onDismiss = { showShieldSheet = false },
            )
        }
    }
}

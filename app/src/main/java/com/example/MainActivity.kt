package com.example

import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.BrowserViewModel
import com.example.ui.components.BrowserStartScreen
import com.example.ui.components.BrowserTopBar
import com.example.ui.components.HlsQualityDialog
import com.example.ui.components.MediaStreamsSheet
import com.example.ui.components.SavedSitesSheet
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
    val savedSites by viewModel.savedSites.collectAsStateWithLifecycle()
    val pendingCommand by viewModel.pendingCommand.collectAsStateWithLifecycle()
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }

    val isCurrentSiteSaved = remember(savedSites, state.activeUrl) {
        state.activeUrl.isNotBlank() && savedSites.any { it.url == state.activeUrl }
    }

    var showMediaSheet by remember { mutableStateOf(false) }
    var showShieldSheet by remember { mutableStateOf(false) }
    var showSavedSitesSheet by remember { mutableStateOf(false) }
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

    val openUrlExternally: (String) -> Unit = { targetUrl ->
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            viewModel.showMessage("No external browser found to open link")
        }
    }

    val shareUrlToApps: (String) -> Unit = { targetUrl ->
        runCatching {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, targetUrl)
            }
            val chooser = Intent.createChooser(sendIntent, "Send link to FDM / ADM / App").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }.onFailure {
            viewModel.showMessage("Unable to open share sheet")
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
                    isCurrentSiteSaved = isCurrentSiteSaved,
                    savedSiteCount = savedSites.size,
                    canGoBack = state.canGoBack,
                    canGoForward = state.canGoForward,
                    progress = state.progress,
                    blockedCount = state.totalBlockedCount,
                    capturedStreamCount = state.capturedStreams.size,
                    downloadState = state.downloadState,
                    onUrlInputChanged = viewModel::onUrlInputChanged,
                    onSubmitUrl = { viewModel.submitUrl() },
                    onPasteAndGo = handlePasteAndGo,
                    onToggleBookmark = viewModel::toggleBookmarkCurrentSite,
                    onOpenSavedSitesSheet = { showSavedSitesSheet = true },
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
                    onDownloadRequested = viewModel::onWebViewDownloadRequested,
                    onCustomViewChanged = { view, callback ->
                        customVideoView = view
                        customViewCallback = callback
                    },
                )

                if (!state.hasLoadedPage) {
                    BrowserStartScreen(
                        savedSites = savedSites,
                        onPasteAndGo = handlePasteAndGo,
                        onOpenSavedSites = { showSavedSitesSheet = true },
                        onOpenSite = viewModel::openSavedSite,
                        onDeleteSite = viewModel::deleteSavedSite,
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

        if (showSavedSitesSheet) {
            SavedSitesSheet(
                savedSites = savedSites,
                hasLoadedPage = state.hasLoadedPage,
                isCurrentSiteSaved = isCurrentSiteSaved,
                onSaveCurrentSite = viewModel::toggleBookmarkCurrentSite,
                onSaveCustomSite = viewModel::saveCustomSite,
                onOpenSite = { site ->
                    showSavedSitesSheet = false
                    viewModel.openSavedSite(site)
                },
                onDeleteSite = viewModel::deleteSavedSite,
                onDismiss = { showSavedSitesSheet = false },
            )
        }

        if (showMediaSheet) {
            MediaStreamsSheet(
                streams = state.capturedStreams,
                downloadState = state.downloadState,
                isInspectingQualities = state.isInspectingQualities,
                onDismiss = { showMediaSheet = false },
                onDownloadStream = { stream ->
                    showMediaSheet = false
                    viewModel.requestStreamDownload(stream)
                },
                onOpenInBrowser = { stream ->
                    showMediaSheet = false
                    openUrlExternally(stream.url)
                },
                onShareStream = { stream ->
                    showMediaSheet = false
                    shareUrlToApps(stream.url)
                },
                onCopyStreamUrl = { stream ->
                    clipboardManager.setText(AnnotatedString(stream.url))
                    showMediaSheet = false
                    viewModel.showMessage("Stream URL copied to clipboard")
                },
                onClearStreams = viewModel::clearCapturedStreams,
            )
        }

        state.pendingHlsChoice?.let { choice ->
            HlsQualityDialog(
                choice = choice,
                onSelectVariant = viewModel::downloadSelectedVariant,
                onCopyVariant = { variant ->
                    clipboardManager.setText(AnnotatedString(variant.url))
                    viewModel.dismissQualityPicker()
                    viewModel.showMessage("Variant stream URL copied to clipboard")
                },
                onDismiss = viewModel::dismissQualityPicker,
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

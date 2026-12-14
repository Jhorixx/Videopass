package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SavedSiteEntity
import com.example.data.SavedSiteRepository
import com.example.data.StreamShieldDatabase
import com.example.shield.AdBlockEngine
import com.example.shield.BlockReason
import com.example.shield.BlockedEvent
import com.example.shield.CapturedStream
import com.example.shield.DownloadState
import com.example.shield.HlsVariant
import com.example.shield.ShieldSettings
import com.example.shield.StreamDownloader
import com.example.shield.StreamFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PendingHlsChoice(
    val stream: CapturedStream,
    val variants: List<HlsVariant>,
)

data class BrowserUiState(
    val urlInput: String = "",
    val activeUrl: String = "",
    val pageTitle: String = "",
    val lockedRootDomain: String? = null,
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val hasLoadedPage: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val totalBlockedCount: Int = 0,
    val blockedEvents: List<BlockedEvent> = emptyList(),
    val capturedStreams: List<CapturedStream> = emptyList(),
    val settings: ShieldSettings = ShieldSettings(),
    val downloadState: DownloadState = DownloadState(),
    val isInspectingQualities: Boolean = false,
    val pendingHlsChoice: PendingHlsChoice? = null,
    val snackbarMessage: String? = null,
)

sealed interface WebViewCommand {
    data class LoadUrl(val url: String) : WebViewCommand
    data object GoBack : WebViewCommand
    data object GoForward : WebViewCommand
    data object Reload : WebViewCommand
    data object StopLoading : WebViewCommand
}

class BrowserViewModel(application: Application) : AndroidViewModel(application) {

    private val downloader = StreamDownloader(application.applicationContext)
    private val savedSiteRepository = SavedSiteRepository(
        StreamShieldDatabase.getInstance(application.applicationContext).savedSiteDao(),
    )

    val savedSites: StateFlow<List<SavedSiteEntity>> = savedSiteRepository.savedSites
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList(),
        )

    private val _uiState = MutableStateFlow(BrowserUiState())
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    private val _pendingCommand = MutableStateFlow<WebViewCommand?>(null)
    val pendingCommand: StateFlow<WebViewCommand?> = _pendingCommand.asStateFlow()

    fun consumeCommand() {
        _pendingCommand.value = null
    }

    fun onUrlInputChanged(value: String) {
        _uiState.update { it.copy(urlInput = value) }
    }

    fun submitUrl(rawInput: String = _uiState.value.urlInput) {
        val normalized = AdBlockEngine.normalizeUserUrl(rawInput)
        if (normalized == null) {
            _uiState.update {
                it.copy(snackbarMessage = "Invalid URL. Paste a valid streaming site link.")
            }
            return
        }
        val host = runCatching { Uri.parse(normalized).host }.getOrNull().orEmpty()
        val rootDomain = AdBlockEngine.extractRootDomain(host)

        _uiState.update {
            it.copy(
                urlInput = normalized,
                activeUrl = normalized,
                pageTitle = host,
                lockedRootDomain = rootDomain,
                hasLoadedPage = true,
                isLoading = true,
                progress = 5,
                totalBlockedCount = 0,
                blockedEvents = emptyList(),
                capturedStreams = emptyList(),
            )
        }
        viewModelScope.launch {
            savedSiteRepository.touchVisitedIfSaved(normalized, host)
        }
        _pendingCommand.value = WebViewCommand.LoadUrl(normalized)
    }

    fun openSavedSite(site: SavedSiteEntity) {
        submitUrl(site.url)
    }

    fun toggleBookmarkCurrentSite() {
        val state = _uiState.value
        val url = state.activeUrl.takeIf { it.isNotBlank() } ?: return
        val title = state.pageTitle.ifBlank { AdBlockEngine.extractRootDomainFromUrl(url) }
        viewModelScope.launch {
            val savedNow = savedSiteRepository.saveOrToggleSite(url = url, title = title)
            _uiState.update {
                it.copy(
                    snackbarMessage = if (savedNow) {
                        "Website saved locally"
                    } else {
                        "Removed from saved websites"
                    },
                )
            }
        }
    }

    fun saveCustomSite(rawUrl: String, customTitle: String) {
        val normalized = AdBlockEngine.normalizeUserUrl(rawUrl)
        if (normalized == null) {
            showMessage("Enter a valid website URL to save.")
            return
        }
        viewModelScope.launch {
            savedSiteRepository.saveSiteExplicit(normalized, customTitle)
            showMessage("Website saved locally")
        }
    }

    fun deleteSavedSite(id: Long) {
        viewModelScope.launch {
            savedSiteRepository.deleteSite(id)
            showMessage("Saved website removed")
        }
    }

    fun returnHome() {
        _pendingCommand.value = WebViewCommand.StopLoading
        _uiState.update {
            it.copy(
                hasLoadedPage = false,
                isLoading = false,
                progress = 0,
                activeUrl = "",
                pageTitle = "",
                lockedRootDomain = null,
                canGoBack = false,
                canGoForward = false,
                capturedStreams = emptyList(),
            )
        }
    }

    fun goBack() {
        _pendingCommand.value = WebViewCommand.GoBack
    }

    fun goForward() {
        _pendingCommand.value = WebViewCommand.GoForward
    }

    fun reload() {
        _pendingCommand.value = WebViewCommand.Reload
    }

    fun onPageProgress(progress: Int) {
        _uiState.update {
            it.copy(
                progress = progress,
                isLoading = progress in 1..99,
            )
        }
    }

    fun onPageStateChanged(
        url: String?,
        title: String?,
        canGoBack: Boolean,
        canGoForward: Boolean,
        isLoading: Boolean,
    ) {
        val updatedUrl = if (!url.isNullOrBlank() && url != "about:blank") url else _uiState.value.activeUrl
        val updatedTitle = title?.takeIf { it.isNotBlank() && it != "about:blank" } ?: _uiState.value.pageTitle
        _uiState.update { current ->
            current.copy(
                activeUrl = updatedUrl,
                urlInput = updatedUrl.ifBlank { current.urlInput },
                pageTitle = updatedTitle,
                canGoBack = canGoBack,
                canGoForward = canGoForward,
                isLoading = isLoading,
            )
        }
        if (!isLoading && updatedUrl.isNotBlank()) {
            viewModelScope.launch {
                savedSiteRepository.touchVisitedIfSaved(updatedUrl, updatedTitle)
            }
        }
    }

    fun recordBlockedEvent(url: String, reason: BlockReason) {
        _uiState.update { current ->
            val event = BlockedEvent(url = url, reason = reason)
            val updatedLog = (listOf(event) + current.blockedEvents).take(50)
            current.copy(
                totalBlockedCount = current.totalBlockedCount + 1,
                blockedEvents = updatedLog,
            )
        }
    }

    fun onMediaCaptured(url: String, sourceTag: String, mimeHint: String = "") {
        val format = AdBlockEngine.detectStreamFormat(url, mimeHint) ?: return
        addCapturedStream(url, format, sourceTag)
    }

    fun onWebViewDownloadRequested(url: String, mimeType: String) {
        val format = AdBlockEngine.detectStreamFormat(url, mimeType) ?: StreamFormat.GENERIC_VIDEO
        val stream = CapturedStream(url = url, format = format, sourceTag = "Browser download")
        addCapturedStream(url, format, "Browser download")
        requestStreamDownload(stream)
    }

    private fun addCapturedStream(url: String, format: StreamFormat, sourceTag: String) {
        _uiState.update { current ->
            if (current.capturedStreams.any { it.url == url }) {
                current
            } else {
                val stream = CapturedStream(
                    url = url,
                    format = format,
                    sourceTag = sourceTag,
                )
                current.copy(capturedStreams = listOf(stream) + current.capturedStreams)
            }
        }
    }

    fun requestStreamDownload(stream: CapturedStream) {
        if (_uiState.value.downloadState.isDownloading || _uiState.value.isInspectingQualities) {
            showMessage("A video task is already in progress")
            return
        }

        if (stream.format != StreamFormat.M3U8) {
            downloadStream(stream)
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isInspectingQualities = true) }
            val result = downloader.inspectHlsVariants(
                manifestUrl = stream.url,
                refererUrl = _uiState.value.activeUrl,
            )
            result.fold(
                onSuccess = { variants ->
                    if (variants.size > 1) {
                        _uiState.update {
                            it.copy(
                                isInspectingQualities = false,
                                pendingHlsChoice = PendingHlsChoice(stream = stream, variants = variants),
                            )
                        }
                    } else {
                        _uiState.update { it.copy(isInspectingQualities = false) }
                        val targetStream = variants.firstOrNull()?.let {
                            stream.copy(url = it.url)
                        } ?: stream
                        downloadStream(targetStream)
                    }
                },
                onFailure = {
                    _uiState.update { it.copy(isInspectingQualities = false) }
                    downloadStream(stream)
                },
            )
        }
    }

    fun downloadSelectedVariant(variant: HlsVariant) {
        val base = _uiState.value.pendingHlsChoice?.stream ?: return
        _uiState.update { it.copy(pendingHlsChoice = null) }
        downloadStream(base.copy(url = variant.url))
    }

    fun dismissQualityPicker() {
        _uiState.update { it.copy(pendingHlsChoice = null) }
    }

    fun downloadStream(stream: CapturedStream) {
        if (_uiState.value.downloadState.isDownloading) {
            showMessage("A video download is already in progress")
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    downloadState = DownloadState(
                        isDownloading = true,
                        activeUrl = stream.url,
                        fileName = "stream.${stream.format.extension}",
                        progressFraction = null,
                        statusDetail = if (stream.format.isStreamManifest) "Parsing manifest…" else "",
                    ),
                )
            }

            val result = downloader.downloadMedia(
                url = stream.url,
                refererUrl = _uiState.value.activeUrl,
                format = stream.format,
            ) { bytesRead, totalBytes, detail ->
                val fraction = if (totalBytes > 0L) {
                    (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                } else {
                    null
                }
                _uiState.update {
                    it.copy(
                        downloadState = it.downloadState.copy(
                            bytesDownloaded = bytesRead,
                            totalBytes = totalBytes,
                            progressFraction = fraction,
                            statusDetail = detail,
                        ),
                    )
                }
            }

            result.fold(
                onSuccess = { savedLocation ->
                    _uiState.update {
                        it.copy(
                            downloadState = DownloadState(),
                            snackbarMessage = "Saved to $savedLocation",
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            downloadState = DownloadState(),
                            snackbarMessage = "Download failed: ${error.localizedMessage ?: "Network error"}",
                        )
                    }
                },
            )
        }
    }

    fun toggleDomainLock(enabled: Boolean) {
        _uiState.update { it.copy(settings = it.settings.copy(domainLockEnabled = enabled)) }
    }

    fun toggleAdBlocker(enabled: Boolean) {
        _uiState.update { it.copy(settings = it.settings.copy(adBlockerEnabled = enabled)) }
    }

    fun toggleAntiAdblockBypass(enabled: Boolean) {
        _uiState.update { it.copy(settings = it.settings.copy(antiAdblockBypassEnabled = enabled)) }
    }

    fun togglePopupBlocker(enabled: Boolean) {
        _uiState.update { it.copy(settings = it.settings.copy(popupBlockerEnabled = enabled)) }
    }

    fun clearBlockedLog() {
        _uiState.update { it.copy(totalBlockedCount = 0, blockedEvents = emptyList()) }
    }

    fun clearCapturedStreams() {
        _uiState.update { it.copy(capturedStreams = emptyList()) }
    }

    fun showMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }
}

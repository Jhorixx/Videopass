package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.shield.AdBlockEngine
import com.example.shield.BlockReason
import com.example.shield.BlockedEvent
import com.example.shield.CapturedStream
import com.example.shield.DownloadState
import com.example.shield.ShieldSettings
import com.example.shield.StreamDownloader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
        _pendingCommand.value = WebViewCommand.LoadUrl(normalized)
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
        _uiState.update { current ->
            val updatedUrl = if (!url.isNullOrBlank() && url != "about:blank") url else current.activeUrl
            current.copy(
                activeUrl = updatedUrl,
                urlInput = updatedUrl.ifBlank { current.urlInput },
                pageTitle = title?.takeIf { it.isNotBlank() } ?: current.pageTitle,
                canGoBack = canGoBack,
                canGoForward = canGoForward,
                isLoading = isLoading,
            )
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

    fun onMediaCaptured(url: String, sourceTag: String) {
        val format = AdBlockEngine.detectStreamFormat(url) ?: return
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

    fun downloadDirectMedia(stream: CapturedStream) {
        if (!stream.format.isDirectDownload || _uiState.value.downloadState.isDownloading) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    downloadState = DownloadState(
                        isDownloading = true,
                        activeUrl = stream.url,
                        fileName = "stream.${stream.format.extension}",
                        progressFraction = null,
                    ),
                )
            }

            val result = downloader.downloadDirectMedia(
                url = stream.url,
                refererUrl = _uiState.value.activeUrl,
                format = stream.format,
            ) { bytesRead, totalBytes ->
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

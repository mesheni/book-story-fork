/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.presentation.about

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ua.acclorite.book_story.R
import ua.acclorite.book_story.data.update.UpdateApkInvalidReason
import ua.acclorite.book_story.data.update.UpdateApkValidation
import ua.acclorite.book_story.data.update.UpdateDownloadOutcome
import ua.acclorite.book_story.data.update.UpdateManager
import ua.acclorite.book_story.data.update.UpdateStatus
import java.io.File
import javax.inject.Inject

@HiltViewModel
class AboutModel @Inject constructor(
    private val updateManager: UpdateManager
) : ViewModel() {

    private val _effects = MutableSharedFlow<AboutEffect>()
    val effects = _effects.asSharedFlow()

    private val _state = MutableStateFlow(AboutState())
    val state = _state.asStateFlow()

    private var downloadJob: Job? = null
    @Volatile
    private var downloadToken = 0

    init {
        viewModelScope.launch {
            updateManager.status.collect { status ->
                _state.update { it.copy(updateStatus = status) }
            }
        }
    }

    private fun cleanupDownloaded() {
        _state.value.downloadedApkPath?.let { path ->
            updateManager.deleteDownloadedApk(File(path))
        }
    }

    fun onEvent(event: AboutEvent) {
        viewModelScope.launch {
            when (event) {
                is AboutEvent.OnNavigateToBrowserPage -> {
                    _effects.emit(AboutEffect.OnNavigateToBrowserPage(event.page))
                }

                is AboutEvent.OnNavigateToLicenses -> {
                    _effects.emit(AboutEffect.OnNavigateToLicenses)
                }

                is AboutEvent.OnNavigateToCredits -> {
                    _effects.emit(AboutEffect.OnNavigateToCredits)
                }

                is AboutEvent.OnNavigateBack -> {
                    _effects.emit(AboutEffect.OnNavigateBack)
                }

                is AboutEvent.OnCheckUpdates -> {
                    downloadToken++
                    downloadJob?.cancel()
                    downloadJob = null
                    cleanupDownloaded()
                    _state.update {
                        it.copy(
                            showUpdateDialog = false,
                            downloadProgress = null,
                            downloadedApkPath = null,
                            errorMessageRes = null
                        )
                    }
                    val status = updateManager.check(force = true)
                    if (status is UpdateStatus.Available) {
                        _state.update {
                            it.copy(
                                showUpdateDialog = true,
                                downloadProgress = null,
                                downloadedApkPath = null,
                                errorMessageRes = null
                            )
                        }
                    }
                }

                is AboutEvent.OnShowUpdateDialog -> {
                    if (_state.value.updateStatus is UpdateStatus.Available) {
                        _state.update {
                            it.copy(
                                showUpdateDialog = true,
                                downloadProgress = null,
                                errorMessageRes = null
                            )
                        }
                    }
                }

                is AboutEvent.OnDismissUpdateDialog -> {
                    downloadToken++
                    downloadJob?.cancel()
                    downloadJob = null
                    cleanupDownloaded()
                    _state.update {
                        it.copy(
                            showUpdateDialog = false,
                            downloadProgress = null,
                            downloadedApkPath = null,
                            errorMessageRes = null
                        )
                    }
                }

                is AboutEvent.OnDownloadUpdate -> {
                    val available = _state.value.updateStatus as? UpdateStatus.Available
                        ?: return@launch
                    val release = available.release
                    downloadJob?.cancel()
                    val token = ++downloadToken
                    cleanupDownloaded()
                    _state.update {
                        it.copy(
                            downloadProgress = 0f,
                            downloadedApkPath = null,
                            errorMessageRes = null
                        )
                    }
                    downloadJob = viewModelScope.launch {
                        try {
                            val outcome = updateManager.download(release) { progress ->
                                if (token == downloadToken) {
                                    _state.update { current ->
                                        if (current.showUpdateDialog) {
                                            current.copy(downloadProgress = progress)
                                        } else current
                                    }
                                }
                            }
                            if (token != downloadToken) {
                                if (outcome is UpdateDownloadOutcome.Ready) {
                                    updateManager.deleteDownloadedApk(outcome.file)
                                }
                                return@launch
                            }
                            when (outcome) {
                                is UpdateDownloadOutcome.Ready -> {
                                    _state.update {
                                        it.copy(
                                            downloadProgress = null,
                                            downloadedApkPath = outcome.file.absolutePath,
                                            errorMessageRes = null
                                        )
                                    }
                                }
                                UpdateDownloadOutcome.HashMismatch -> {
                                    _state.update {
                                        it.copy(
                                            downloadProgress = null,
                                            errorMessageRes = R.string.update_error_hash
                                        )
                                    }
                                }
                                is UpdateDownloadOutcome.Invalid -> {
                                    _state.update {
                                        it.copy(
                                            downloadProgress = null,
                                            errorMessageRes = outcome.reason.messageRes()
                                        )
                                    }
                                }
                                UpdateDownloadOutcome.Failed -> {
                                    _state.update {
                                        it.copy(
                                            downloadProgress = null,
                                            errorMessageRes = R.string.update_error_download
                                        )
                                    }
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            if (token == downloadToken) {
                                _state.update {
                                    it.copy(
                                        downloadProgress = null,
                                        errorMessageRes = R.string.update_error_download
                                    )
                                }
                            }
                        }
                    }
                }

                is AboutEvent.OnInstallUpdate -> {
                    val path = _state.value.downloadedApkPath ?: return@launch
                    val file = File(path)
                    if (!file.isFile) {
                        _state.update {
                            it.copy(
                                downloadedApkPath = null,
                                errorMessageRes = R.string.update_error_invalid_apk
                            )
                        }
                        return@launch
                    }
                    when (val validation = updateManager.validateDownloadedApk(file)) {
                        UpdateApkValidation.Valid -> Unit
                        is UpdateApkValidation.Invalid -> {
                            updateManager.deleteDownloadedApk(file)
                            _state.update {
                                it.copy(
                                    downloadedApkPath = null,
                                    errorMessageRes = validation.reason.messageRes()
                                )
                            }
                            return@launch
                        }
                    }
                    if (!updateManager.canInstallPackages()) {
                        _effects.emit(AboutEffect.OnRequestInstallPermission)
                        return@launch
                    }
                    val uri = updateManager.installerUri(file)
                    if (uri == null) {
                        _state.update { it.copy(errorMessageRes = R.string.update_error_install) }
                    } else {
                        _effects.emit(AboutEffect.OnInstallApk(uri))
                    }
                }
            }
        }
    }

    private fun UpdateApkInvalidReason.messageRes(): Int = when (this) {
        UpdateApkInvalidReason.PACKAGE_MISMATCH -> R.string.update_error_package_mismatch
        UpdateApkInvalidReason.VERSION_NOT_NEWER -> R.string.update_error_version_not_newer
        UpdateApkInvalidReason.SIGNER_MISMATCH -> R.string.update_error_signer_mismatch
        UpdateApkInvalidReason.UNREADABLE -> R.string.update_error_invalid_apk
    }
}

/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.update

import android.app.Application
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ua.acclorite.book_story.BuildConfig
import ua.acclorite.book_story.data.settings.SettingsManager
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UpdateManager @Inject constructor(
    private val application: Application,
    private val settings: SettingsManager,
    private val client: GitHubReleaseClient,
    private val downloader: UpdateDownloader,
    private val inspector: UpdateApkInspector
) {
    private val checkMutex = Mutex()
    private val downloadMutex = Mutex()

    private val _status = MutableStateFlow<UpdateStatus>(UpdateStatus.Idle)
    val status = _status.asStateFlow()

    suspend fun checkIfDue() {
        if (_status.value != UpdateStatus.Idle) return
        if (!isUpdateCheckDue(
                settings.updateLastCheckMillis.lastValue,
                System.currentTimeMillis()
            )
        ) {
            return
        }
        check(force = false)
    }

    suspend fun check(force: Boolean): UpdateStatus = checkMutex.withLock {
        val now = System.currentTimeMillis()
        if (!force &&
            !isUpdateCheckDue(settings.updateLastCheckMillis.lastValue, now)
        ) {
            return@withLock _status.value
        }
        val previous = _status.value.takeUnless { it == UpdateStatus.Checking } ?: UpdateStatus.Idle
        _status.value = UpdateStatus.Checking
        try {
            val result = client.fetchLatest()
            settings.updateLastCheckMillis.update(System.currentTimeMillis())
            val status = result.fold(
                onSuccess = { release ->
                    val current = parseAppVersion(BuildConfig.VERSION_NAME)
                    if (current != null && release.version > current) {
                        UpdateStatus.Available(release)
                    } else {
                        UpdateStatus.UpToDate
                    }
                },
                onFailure = { error ->
                    UpdateStatus.Failed(error.message)
                }
            )
            _status.value = status
            status
        } catch (e: CancellationException) {
            _status.value = previous
            throw e
        }
    }

    suspend fun download(
        release: UpdateRelease,
        onProgress: (Float) -> Unit
    ): UpdateDownloadOutcome = downloadMutex.withLock {
        withContext(Dispatchers.IO) {
            val directory = File(application.cacheDir, UPDATE_CACHE_DIRECTORY)
            check(directory.isDirectory || directory.mkdirs()) {
                "Unable to create update cache"
            }
            directory.listFiles()?.forEach { it.deleteRecursively() }
            val destination = File(directory, "BookStory-${release.version}.apk")
            try {
                downloader.download(
                    url = release.asset.downloadUrl,
                    destination = destination,
                    expectedSize = release.asset.size.takeIf { it > 0L },
                    expectedSha256 = release.asset.sha256,
                    onProgress = onProgress
                )
            } catch (e: CancellationException) {
                destination.delete()
                throw e
            } catch (e: UpdateDigestMismatchException) {
                destination.delete()
                return@withContext UpdateDownloadOutcome.HashMismatch
            } catch (e: Exception) {
                destination.delete()
                return@withContext UpdateDownloadOutcome.Failed
            }
            val validation = validateUpdateApk(
                downloaded = inspector.archiveIdentity(destination),
                installed = inspector.installedIdentity()
            )
            when (validation) {
                UpdateApkValidation.Valid -> UpdateDownloadOutcome.Ready(destination)
                is UpdateApkValidation.Invalid -> {
                    destination.delete()
                    UpdateDownloadOutcome.Invalid(validation.reason)
                }
            }
        }
    }

    suspend fun validateDownloadedApk(file: File): UpdateApkValidation =
        withContext(Dispatchers.IO) {
            validateUpdateApk(
                downloaded = inspector.archiveIdentity(file),
                installed = inspector.installedIdentity()
            )
        }

    fun clearStaleUpdateCache(nowMillis: Long = System.currentTimeMillis()) {
        val directory = File(application.cacheDir, UPDATE_CACHE_DIRECTORY)
        val cutoff = nowMillis - STALE_CACHE_MILLIS
        directory.listFiles()
            ?.filter { it.lastModified() < cutoff }
            ?.forEach { it.deleteRecursively() }
    }

    fun deleteDownloadedApk(file: File) {
        file.delete()
    }

    fun canInstallPackages(): Boolean = inspector.canRequestPackageInstalls()

    fun installerUri(file: File): String? = inspector.contentUri(file)

    private companion object {
        const val UPDATE_CACHE_DIRECTORY = "apk-update"
        const val STALE_CACHE_MILLIS = 60L * 60 * 1000
    }
}

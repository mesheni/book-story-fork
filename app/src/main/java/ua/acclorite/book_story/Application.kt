/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import ua.acclorite.book_story.core.crash.CrashHandler
import ua.acclorite.book_story.data.backup.BackupScheduler
import ua.acclorite.book_story.data.repository.LibrarySearchIndexer
import ua.acclorite.book_story.data.settings.SettingsManager
import ua.acclorite.book_story.data.update.UpdateManager
import java.io.File
import javax.inject.Inject
import kotlin.concurrent.thread

private val uuidName = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

/**
 * Leftovers of the previous process in cacheDir: full book copies made by
 * `CachedFile.rawFile` (UUID names) and PDF viewer fallback copies. Nothing uses
 * them across processes, so they are safe to drop on startup.
 */
internal fun isStaleCacheFile(name: String): Boolean =
    uuidName.matches(name) || (name.startsWith("pdf-view-") && name.endsWith(".pdf"))

@HiltAndroidApp
class Application : Application() {
    @Inject
    lateinit var settings: SettingsManager

    @Inject
    lateinit var backupScheduler: BackupScheduler

    @Inject
    lateinit var updateManager: UpdateManager

    @Inject
    lateinit var searchIndexer: LibrarySearchIndexer

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        Thread.setDefaultUncaughtExceptionHandler(CrashHandler(this))
        clearStaleCache(cacheDir)
        appScope.launch {
            updateManager.clearStaleUpdateCache()
            settings.initialized.first { it }
            backupScheduler.sync()
            updateManager.checkIfDue()
            searchIndexer.requestIndex()
        }
    }

    private fun clearStaleCache(directory: File) {
        // Only files from before this process started: a parse may already be
        // creating a fresh copy while the cleanup runs
        val processStart = System.currentTimeMillis()
        thread(name = "cache-cleanup", isDaemon = true) {
            runCatching {
                directory.listFiles { file ->
                    file.isFile && isStaleCacheFile(file.name) && file.lastModified() < processStart
                }
                    ?.forEach { it.delete() }
            }
        }
    }
}

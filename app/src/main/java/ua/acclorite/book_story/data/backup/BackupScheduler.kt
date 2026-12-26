/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.backup

import android.app.Application
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import ua.acclorite.book_story.data.settings.SettingsManager
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private const val AUTO_BACKUP_WORK_NAME = "bookstory-auto-backup"
private const val BACKUP_NOW_WORK_NAME = "bookstory-backup-now"

@Singleton
class BackupScheduler @Inject constructor(
    private val application: Application,
    private val settings: SettingsManager
) {
    fun sync() {
        val workManager = WorkManager.getInstance(application)
        val enabled = settings.backupAutoEnabled.lastValue
        val folderUri = settings.backupFolderUri.lastValue
        if (!enabled || folderUri.isBlank()) {
            workManager.cancelUniqueWork(AUTO_BACKUP_WORK_NAME)
            return
        }
        val intervalHours = settings.backupIntervalHours.lastValue.coerceIn(1, 720).toLong()
        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(intervalHours, TimeUnit.HOURS)
            .setInitialDelay(intervalHours, TimeUnit.HOURS)
            .build()
        workManager.enqueueUniquePeriodicWork(
            AUTO_BACKUP_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun runNow() {
        if (settings.backupFolderUri.lastValue.isBlank()) return
        WorkManager.getInstance(application).enqueueUniqueWork(
            BACKUP_NOW_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<AutoBackupWorker>().build()
        )
    }
}

@Singleton
class AutoBackupConfigProvider @Inject constructor(
    private val settings: SettingsManager
) {
    suspend fun current(): AutoBackupConfig {
        settings.initialized.first { it }
        return AutoBackupConfig(
            enabled = settings.backupAutoEnabled.lastValue,
            folderUri = settings.backupFolderUri.lastValue,
            intervalHours = settings.backupIntervalHours.lastValue,
            keepCount = settings.backupKeepCount.lastValue,
            includeBooks = settings.backupIncludeBooks.lastValue
        )
    }
}

@Singleton
class DefaultBackupArchiveSnapshotValidator @Inject constructor(
    private val restorer: BackupDatabaseRestorer,
    private val settings: SettingsManager
) : BackupArchiveSnapshotValidator {
    override suspend fun validateSnapshot(snapshot: BackupSnapshot) {
        restorer.validate(snapshot.tables)
        settings.validateRestorePreferences(snapshot.preferences)
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface AutoBackupEntryPoint {
    fun autoBackupRunner(): AutoBackupRunner
    fun autoBackupConfigProvider(): AutoBackupConfigProvider
}

class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            AutoBackupEntryPoint::class.java
        )
        return try {
            val config = entryPoint.autoBackupConfigProvider().current()
            if (!config.enabled) return Result.success()
            when (val outcome = entryPoint.autoBackupRunner().run(config)) {
                is AutoBackupOutcome.Success -> Result.success()
                is AutoBackupOutcome.Failure -> when (outcome.reason) {
                    BackupErrors.ACCESS_REVOKED,
                    BackupErrors.NO_FOLDER,
                    BackupErrors.DISABLED -> Result.failure()
                    else -> Result.retry()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.retry()
        }
    }
}

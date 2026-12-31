/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.di

import android.app.Application
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.commonmark.node.BlockQuote
import org.commonmark.node.FencedCodeBlock
import org.commonmark.node.Heading
import org.commonmark.node.HtmlBlock
import org.commonmark.node.IndentedCodeBlock
import org.commonmark.node.ThematicBreak
import org.commonmark.parser.Parser
import ua.acclorite.book_story.data.backup.AutoBackupTempDirectory
import ua.acclorite.book_story.data.local.room.BookDatabase
import ua.acclorite.book_story.data.local.room.DatabaseHelper
import ua.acclorite.book_story.domain.repository.ReadingStatisticsRepository
import ua.acclorite.book_story.domain.service.ReadingClock
import ua.acclorite.book_story.domain.service.ReadingSessionTracker
import ua.acclorite.book_story.domain.service.ReadingSessionTrackerScope
import java.io.File
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ListeningSessionTracker

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class SpeechPlaybackScope

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideCommonmarkParser(): Parser {
        return Parser
            .builder()
            .enabledBlockTypes(
                setOf(
                    Heading::class.java,
                    HtmlBlock::class.java,
                    ThematicBreak::class.java,
                    BlockQuote::class.java,
                    FencedCodeBlock::class.java,
                    IndentedCodeBlock::class.java,
                    ThematicBreak::class.java
                )
            )
            .build()
    }

    @Provides
    @Singleton
    @ReadingSessionTrackerScope
    fun provideReadingSessionTrackerScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Provides
    @Singleton
    @SpeechPlaybackScope
    fun provideSpeechPlaybackScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Provides
    @Singleton
    @ListeningSessionTracker
    fun provideListeningSessionTracker(
        repository: ReadingStatisticsRepository,
        clock: ReadingClock,
        @ReadingSessionTrackerScope scope: CoroutineScope
    ): ReadingSessionTracker = ReadingSessionTracker(repository, clock, scope)

    @Provides
    @Singleton
    @AutoBackupTempDirectory
    fun provideAutoBackupTempDirectory(app: Application): File =
        File(app.cacheDir, "auto-backup")

    @Provides
    @Singleton
    fun provideBookDatabase(app: Application): BookDatabase {
        return Room.databaseBuilder(
            app,
            BookDatabase::class.java,
            "book_db"
        ).addMigrations(*DatabaseHelper.MANUAL_MIGRATIONS).allowMainThreadQueries().build().also { database ->
            // Additional Migrations
            DatabaseHelper.AUTO_MIGRATION_7_8.removeBooksDir(app)
            database.categoryDao.ensureDefaultCategory()
        }
    }
}
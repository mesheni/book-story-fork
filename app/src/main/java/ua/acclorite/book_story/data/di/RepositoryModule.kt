/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import ua.acclorite.book_story.data.backup.BackupArchiveSnapshotValidator
import ua.acclorite.book_story.data.backup.BackupExportWriter
import ua.acclorite.book_story.data.backup.BackupExporter
import ua.acclorite.book_story.data.backup.BackupFolderStore
import ua.acclorite.book_story.data.backup.BackupStatusSink
import ua.acclorite.book_story.data.backup.BackupStatusStore
import ua.acclorite.book_story.data.backup.DefaultBackupArchiveSnapshotValidator
import ua.acclorite.book_story.data.backup.SafBackupFolderStore
import ua.acclorite.book_story.data.local.data_store.DataStore
import ua.acclorite.book_story.data.local.data_store.DataStoreImpl
import ua.acclorite.book_story.data.mapper.book.BookMapper
import ua.acclorite.book_story.data.mapper.book.BookMapperImpl
import ua.acclorite.book_story.data.mapper.bookmark.BookmarkMapper
import ua.acclorite.book_story.data.mapper.bookmark.BookmarkMapperImpl
import ua.acclorite.book_story.data.mapper.category.CategoryMapper
import ua.acclorite.book_story.data.mapper.category.CategoryMapperImpl
import ua.acclorite.book_story.data.mapper.color_preset.ColorPresetMapper
import ua.acclorite.book_story.data.mapper.color_preset.ColorPresetMapperImpl
import ua.acclorite.book_story.data.mapper.file.FileMapper
import ua.acclorite.book_story.data.mapper.file.FileMapperImpl
import ua.acclorite.book_story.data.mapper.history.HistoryMapper
import ua.acclorite.book_story.data.mapper.history.HistoryMapperImpl
import ua.acclorite.book_story.data.mapper.note.NoteMapper
import ua.acclorite.book_story.data.mapper.note.NoteMapperImpl
import ua.acclorite.book_story.data.mapper.study.StudyCardMapper
import ua.acclorite.book_story.data.mapper.study.StudyCardMapperImpl
import ua.acclorite.book_story.data.parser.cover.CoverParser
import ua.acclorite.book_story.data.parser.cover.CoverParserImpl
import ua.acclorite.book_story.data.parser.file.FileParser
import ua.acclorite.book_story.data.parser.file.FileParserImpl
import ua.acclorite.book_story.data.parser.text.TextParser
import ua.acclorite.book_story.data.parser.text.TextParserImpl
import ua.acclorite.book_story.data.repository.BookRepositoryImpl
import ua.acclorite.book_story.data.repository.BookmarkRepositoryImpl
import ua.acclorite.book_story.data.repository.CategoryRepositoryImpl
import ua.acclorite.book_story.data.repository.ColorPresetRepositoryImpl
import ua.acclorite.book_story.data.repository.FileSystemRepositoryImpl
import ua.acclorite.book_story.data.repository.HistoryRepositoryImpl
import ua.acclorite.book_story.data.repository.LibrarySearchRepositoryImpl
import ua.acclorite.book_story.data.repository.NoteRepositoryImpl
import ua.acclorite.book_story.data.repository.StudyCardRepositoryImpl
import ua.acclorite.book_story.data.repository.PermissionRepositoryImpl
import ua.acclorite.book_story.data.repository.PdfPageTextRepositoryImpl
import ua.acclorite.book_story.data.repository.PdfWordBoxRepositoryImpl
import ua.acclorite.book_story.data.repository.ReadingStatisticsRepositoryImpl
import ua.acclorite.book_story.domain.repository.BookRepository
import ua.acclorite.book_story.domain.repository.BookmarkRepository
import ua.acclorite.book_story.domain.repository.CategoryRepository
import ua.acclorite.book_story.domain.repository.ColorPresetRepository
import ua.acclorite.book_story.domain.repository.FileSystemRepository
import ua.acclorite.book_story.domain.repository.HistoryRepository
import ua.acclorite.book_story.domain.repository.LibrarySearchRepository
import ua.acclorite.book_story.domain.repository.NoteRepository
import ua.acclorite.book_story.domain.repository.StudyCardRepository
import ua.acclorite.book_story.domain.repository.PermissionRepository
import ua.acclorite.book_story.domain.repository.PdfPageTextRepository
import ua.acclorite.book_story.domain.repository.PdfWordBoxRepository
import ua.acclorite.book_story.domain.repository.ReadingStatisticsRepository
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    abstract fun bindDataStore(
        dataStoreImpl: DataStoreImpl
    ): DataStore

    @Binds
    @Singleton
    abstract fun bindBookRepository(
        bookRepositoryImpl: BookRepositoryImpl
    ): BookRepository

    @Binds
    @Singleton
    abstract fun bindHistoryRepository(
        historyRepositoryImpl: HistoryRepositoryImpl
    ): HistoryRepository

    @Binds
    @Singleton
    abstract fun bindReadingStatisticsRepository(
        readingStatisticsRepositoryImpl: ReadingStatisticsRepositoryImpl
    ): ReadingStatisticsRepository

    @Binds
    @Singleton
    abstract fun bindPdfPageTextRepository(
        pdfPageTextRepositoryImpl: PdfPageTextRepositoryImpl
    ): PdfPageTextRepository

    @Binds
    @Singleton
    abstract fun bindNoteRepository(
        noteRepositoryImpl: NoteRepositoryImpl
    ): NoteRepository

    @Binds
    @Singleton
    abstract fun bindBookmarkRepository(
        bookmarkRepositoryImpl: BookmarkRepositoryImpl
    ): BookmarkRepository

    @Binds
    @Singleton
    abstract fun bindStudyCardRepository(
        studyCardRepositoryImpl: StudyCardRepositoryImpl
    ): StudyCardRepository

    @Binds
    @Singleton
    abstract fun bindLibrarySearchRepository(
        librarySearchRepositoryImpl: LibrarySearchRepositoryImpl
    ): LibrarySearchRepository

    @Binds
    @Singleton
    abstract fun bindStudyCardMapper(
        studyCardMapperImpl: StudyCardMapperImpl
    ): StudyCardMapper

    @Binds
    @Singleton
    abstract fun bindPdfWordBoxRepository(
        pdfWordBoxRepositoryImpl: PdfWordBoxRepositoryImpl
    ): PdfWordBoxRepository

    @Binds
    @Singleton
    abstract fun bindColorPresetRepository(
        colorPresetRepositoryImpl: ColorPresetRepositoryImpl
    ): ColorPresetRepository

    @Binds
    @Singleton
    abstract fun bindFileSystemRepository(
        fileSystemRepositoryImpl: FileSystemRepositoryImpl
    ): FileSystemRepository

    @Binds
    @Singleton
    abstract fun bindPermissionRepository(
        permissionRepositoryImpl: PermissionRepositoryImpl
    ): PermissionRepository

    @Binds
    @Singleton
    abstract fun bindCategoryRepository(
        categoryRepositoryImpl: CategoryRepositoryImpl
    ): CategoryRepository

    @Binds
    @Singleton
    abstract fun bindBookMapper(
        bookMapperImpl: BookMapperImpl
    ): BookMapper

    @Binds
    @Singleton
    abstract fun bindHistoryMapper(
        historyMapperImpl: HistoryMapperImpl
    ): HistoryMapper

    @Binds
    @Singleton
    abstract fun bindColorPresetMapper(
        colorPresetMapperImpl: ColorPresetMapperImpl
    ): ColorPresetMapper

    @Binds
    @Singleton
    abstract fun bindCategoryMapper(
        categoryMapperImpl: CategoryMapperImpl
    ): CategoryMapper

    @Binds
    @Singleton
    abstract fun bindNoteMapper(
        noteMapperImpl: NoteMapperImpl
    ): NoteMapper

    @Binds
    @Singleton
    abstract fun bindBookmarkMapper(
        bookmarkMapperImpl: BookmarkMapperImpl
    ): BookmarkMapper

    @Binds
    @Singleton
    abstract fun bindFileMapper(
        fileMapperImpl: FileMapperImpl
    ): FileMapper

    @Binds
    @Singleton
    abstract fun bindFileParser(
        fileParserImpl: FileParserImpl
    ): FileParser

    @Binds
    @Singleton
    abstract fun bindCoverParser(
        coverParserImpl: CoverParserImpl
    ): CoverParser

    @Binds
    @Singleton
    abstract fun bindTextParser(
        textParserImpl: TextParserImpl
    ): TextParser

    @Binds
    @Singleton
    abstract fun bindBackupExportWriter(
        backupExporter: BackupExporter
    ): BackupExportWriter

    @Binds
    @Singleton
    abstract fun bindBackupFolderStore(
        safBackupFolderStore: SafBackupFolderStore
    ): BackupFolderStore

    @Binds
    @Singleton
    abstract fun bindBackupStatusSink(
        backupStatusStore: BackupStatusStore
    ): BackupStatusSink

    @Binds
    @Singleton
    abstract fun bindBackupArchiveSnapshotValidator(
        defaultBackupArchiveSnapshotValidator: DefaultBackupArchiveSnapshotValidator
    ): BackupArchiveSnapshotValidator
}
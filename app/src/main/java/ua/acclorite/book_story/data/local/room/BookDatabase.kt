/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.local.room

import android.app.Application
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.DeleteColumn
import androidx.room.DeleteTable
import androidx.room.RoomDatabase
import androidx.room.migration.AutoMigrationSpec
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import ua.acclorite.book_story.data.local.dto.BookEntity
import ua.acclorite.book_story.data.local.dto.BookSearchIndexEntity
import ua.acclorite.book_story.data.local.dto.BookmarkEntity
import ua.acclorite.book_story.data.local.dto.CategoryEntity
import ua.acclorite.book_story.data.local.dto.ColorPresetEntity
import ua.acclorite.book_story.data.local.dto.HistoryEntity
import ua.acclorite.book_story.data.local.dto.NoteEntity
import ua.acclorite.book_story.data.local.dto.PdfPageTextEntity
import ua.acclorite.book_story.data.local.dto.ReadingSessionEntity
import ua.acclorite.book_story.data.local.dto.StudyCardEntity
import java.io.File

@Database(
    entities = [
        BookEntity::class,
        HistoryEntity::class,
        ColorPresetEntity::class,
        CategoryEntity::class,
        ReadingSessionEntity::class,
        PdfPageTextEntity::class,
        NoteEntity::class,
        BookmarkEntity::class,
        StudyCardEntity::class,
        BookSearchIndexEntity::class
    ],
    version = 26,
    autoMigrations = [
        AutoMigration(1, 2),
        AutoMigration(2, 3),
        AutoMigration(3, 4, spec = DatabaseHelper.AUTO_MIGRATION_3_4::class),
        AutoMigration(4, 5),
        AutoMigration(5, 6),
        AutoMigration(6, 7),
        AutoMigration(7, 8, spec = DatabaseHelper.AUTO_MIGRATION_7_8::class),
        AutoMigration(8, 9, spec = DatabaseHelper.AUTO_MIGRATION_8_9::class),
        AutoMigration(9, 10, spec = DatabaseHelper.AUTO_MIGRATION_9_10::class),
        AutoMigration(10, 11),
        AutoMigration(11, 12),
        AutoMigration(12, 13),
        AutoMigration(13, 14),
        AutoMigration(14, 15),
        AutoMigration(15, 16, spec = DatabaseHelper.AUTO_MIGRATION_15_16::class),
    ],
    exportSchema = true
)
abstract class BookDatabase : RoomDatabase() {
    abstract val bookDao: BookDao
    abstract val historyDao: HistoryDao
    abstract val colorPresetDao: ColorPresetDao
    abstract val categoryDao: CategoryDao
    abstract val readingSessionDao: ReadingSessionDao
    abstract val pdfPageTextDao: PdfPageTextDao
    abstract val noteDao: NoteDao
    abstract val bookmarkDao: BookmarkDao
    abstract val studyCardDao: StudyCardDao
    abstract val bookSearchIndexDao: BookSearchIndexDao
}

@Suppress("ClassName")
object DatabaseHelper {

    val MANUAL_MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `LanguageHistoryEntity` (" +
                        "`languageCode` TEXT NOT NULL," +
                        " `order` INTEGER NOT NULL," +
                        " PRIMARY KEY(`languageCode`)" +
                        ")"
            )
        }
    }

    @DeleteColumn("BookEntity", "enableTranslator")
    @DeleteColumn("BookEntity", "translateFrom")
    @DeleteColumn("BookEntity", "translateTo")
    @DeleteColumn("BookEntity", "doubleClickTranslation")
    @DeleteColumn("BookEntity", "translateWhenOpen")
    @DeleteTable("LanguageHistoryEntity")
    class AUTO_MIGRATION_3_4 : AutoMigrationSpec

    val MANUAL_MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `ColorPresetEntity` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT, " +
                        "`name` TEXT, " +
                        "`backgroundColor` INTEGER NOT NULL, " +
                        "`fontColor` INTEGER NOT NULL, " +
                        "`isSelected` INTEGER NOT NULL, " +
                        "`order` INTEGER NOT NULL" +
                        ")"
            )
        }
    }

    val MANUAL_MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `FavoriteDirectoryEntity` (" +
                        "`path` TEXT NOT NULL, " +
                        "PRIMARY KEY(`path`)" +
                        ")"
            )
        }
    }

    @DeleteColumn("BookEntity", "textPath")
    @DeleteColumn("BookEntity", "chapters")
    class AUTO_MIGRATION_7_8 : AutoMigrationSpec {
        companion object {
            /**
             * Along with textPath deletion,
             * books directory with text does not
             * serve any purpose.
             */
            fun removeBooksDir(application: Application) {
                val booksDir = File(application.filesDir, "books")

                if (booksDir.exists()) {
                    booksDir.deleteRecursively()
                }
            }
        }
    }

    @DeleteTable("FavoriteDirectoryEntity")
    class AUTO_MIGRATION_8_9 : AutoMigrationSpec

    @DeleteColumn("BookEntity", "category")
    class AUTO_MIGRATION_9_10 : AutoMigrationSpec

    val MANUAL_MIGRATION_13_14 = object : Migration(13, 14) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL(
                """
                    CREATE TABLE IF NOT EXISTS ColorPresetEntity_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        name TEXT NOT NULL,
                        backgroundColor INTEGER NOT NULL,
                        fontColor INTEGER NOT NULL,
                        isSelected INTEGER NOT NULL,
                        `order` INTEGER NOT NULL
                    )
                """
            )
            database.execSQL(
                """
                    INSERT INTO ColorPresetEntity_new (id, name, backgroundColor, fontColor, isSelected, `order`)
                    SELECT 
                        id,
                        COALESCE(name, ''),
                        backgroundColor,
                        fontColor,
                        isSelected,
                        `order`
                    FROM ColorPresetEntity
                """
            )
            database.execSQL("DROP TABLE ColorPresetEntity")
            database.execSQL("ALTER TABLE ColorPresetEntity_new RENAME TO ColorPresetEntity")
        }
    }

    val MANUAL_MIGRATION_14_15 = object : Migration(14, 15) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL(
                """
                    CREATE TABLE BookEntity_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        author TEXT NOT NULL,
                        description TEXT,
                        filePath TEXT NOT NULL,
                        scrollIndex INTEGER NOT NULL,
                        scrollOffset INTEGER NOT NULL,
                        progress REAL NOT NULL,
                        image TEXT,
                        categories TEXT NOT NULL DEFAULT '[]'
                    )
                """
            )
            database.execSQL(
                """
                    INSERT INTO BookEntity_new (id, title, author, description, filePath, scrollIndex, scrollOffset, progress, image, categories)
                    SELECT id, title, COALESCE(author, ''), description, filePath, scrollIndex, scrollOffset, progress, image, categories
                    FROM BookEntity
                """
            )
            database.execSQL("DROP TABLE BookEntity")
            database.execSQL("ALTER TABLE BookEntity_new RENAME TO BookEntity")
        }
    }

    @DeleteTable("CategorySortEntity")
    class AUTO_MIGRATION_15_16 : AutoMigrationSpec

    val MANUAL_MIGRATION_15_16 = object : Migration(15, 16) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL(
                """
                    CREATE TABLE IF NOT EXISTS CategoryEntity_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        `order` INTEGER NOT NULL,
                        sortOrder TEXT NOT NULL DEFAULT 'LAST_READ',
                        sortOrderDescending INTEGER NOT NULL DEFAULT 1
                    )
                """
            )
            database.execSQL(
                """
                    INSERT INTO CategoryEntity_new (id, title, `order`, sortOrder, sortOrderDescending)
                    SELECT 
                        c.id,
                        c.title,
                        c.`order`,
                        COALESCE(cs.sortOrder, 'LAST_READ'),
                        COALESCE(cs.sortOrderDescending, 1)
                    FROM CategoryEntity c
                    LEFT JOIN CategorySortEntity cs
                        ON c.id = cs.categoryId
                """
            )
            database.execSQL(
                """
                    INSERT INTO CategoryEntity_new (id, title, `order`, sortOrder, sortOrderDescending)
                    SELECT 
                        -1,
                        '',
                        -1,
                        COALESCE(cs.sortOrder, 'LAST_READ'),
                        COALESCE(cs.sortOrderDescending, 1)
                    FROM CategorySortEntity cs
                    WHERE cs.categoryId = -1
                      AND NOT EXISTS (
                        SELECT 1 FROM CategoryEntity WHERE id = -1
                      )
                """
            )
            database.execSQL("DROP TABLE CategoryEntity")
            database.execSQL("DROP TABLE CategorySortEntity")
            database.execSQL("ALTER TABLE CategoryEntity_new RENAME TO CategoryEntity")
        }
    }

    val MANUAL_MIGRATION_16_17 = object : Migration(16, 17) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("ALTER TABLE BookEntity ADD COLUMN sourceUri TEXT DEFAULT NULL")
            database.execSQL("ALTER TABLE BookEntity ADD COLUMN pdfOpenMode TEXT DEFAULT NULL")
            database.execSQL("ALTER TABLE BookEntity ADD COLUMN pdfPage INTEGER NOT NULL DEFAULT 0")
            database.execSQL("ALTER TABLE BookEntity ADD COLUMN pdfProgress REAL NOT NULL DEFAULT 0.0")
        }
    }

    val MANUAL_MIGRATION_17_18 = object : Migration(17, 18) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ReadingSessionEntity` (
                    `sessionId` TEXT NOT NULL,
                    `dayEpoch` INTEGER NOT NULL,
                    `bookId` INTEGER,
                    `bookTitle` TEXT NOT NULL,
                    `startedAt` INTEGER NOT NULL,
                    `durationMillis` INTEGER NOT NULL,
                    `format` TEXT NOT NULL,
                    `startProgress` REAL NOT NULL,
                    `endProgress` REAL NOT NULL,
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL
                )
                """.trimIndent()
            )
            database.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_ReadingSessionEntity_sessionId_dayEpoch` " +
                        "ON `ReadingSessionEntity` (`sessionId`, `dayEpoch`)"
            )
        }
    }

    val MANUAL_MIGRATION_18_19 = object : Migration(18, 19) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `PdfPageTextEntity` (
                    `bookId` INTEGER NOT NULL,
                    `pageIndex` INTEGER NOT NULL,
                    `sourceSignature` TEXT NOT NULL,
                    `text` TEXT NOT NULL,
                    PRIMARY KEY(`bookId`, `pageIndex`)
                )
                """.trimIndent()
            )
        }
    }

    val MANUAL_MIGRATION_19_20 = object : Migration(19, 20) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `NoteEntity` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `bookId` INTEGER NOT NULL,
                    `selectedText` TEXT NOT NULL,
                    `note` TEXT NOT NULL,
                    `color` INTEGER NOT NULL,
                    `chapterIndex` INTEGER,
                    `segmentsJson` TEXT,
                    `pageIndex` INTEGER,
                    `rectsJson` TEXT,
                    `createdAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            database.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_NoteEntity_bookId` ON `NoteEntity` (`bookId`)"
            )
        }
    }

    val MANUAL_MIGRATION_20_21 = object : Migration(20, 21) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `BookmarkEntity` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `bookId` INTEGER NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `scrollIndex` INTEGER NOT NULL,
                    `scrollOffset` INTEGER NOT NULL,
                    `progress` REAL NOT NULL,
                    `previewText` TEXT NOT NULL,
                    `chapterTitle` TEXT,
                    `pageIndex` INTEGER
                )
                """.trimIndent()
            )
            database.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_BookmarkEntity_bookId` ON `BookmarkEntity` (`bookId`)"
            )
        }
    }

    /**
     * Adds nullable identity columns used by 1.9: content fingerprint for exact
     * duplicate detection and the entry name for books inside FB2.ZIP archives.
     * Kept internal and callable with any execSQL so it can be tested on SQLite.
     */
    fun applyMigration21To22(execSql: (String) -> Unit) {
        execSql("ALTER TABLE BookEntity ADD COLUMN contentHash TEXT DEFAULT NULL")
        execSql("ALTER TABLE BookEntity ADD COLUMN archiveEntry TEXT DEFAULT NULL")
    }

    val MANUAL_MIGRATION_21_22 = object : Migration(21, 22) {
        override fun migrate(database: SupportSQLiteDatabase) {
            applyMigration21To22(database::execSQL)
        }
    }

    /**
     * Adds the contentHash index in its own version so databases created by
     * earlier 1.9 builds (schema 22 without the index) migrate instead of
     * failing Room's identity check on open.
     */
    fun applyMigration22To23(execSql: (String) -> Unit) {
        execSql("CREATE INDEX IF NOT EXISTS `index_BookEntity_contentHash` ON `BookEntity` (`contentHash`)")
    }

    val MANUAL_MIGRATION_22_23 = object : Migration(22, 23) {
        override fun migrate(database: SupportSQLiteDatabase) {
            applyMigration22To23(database::execSQL)
        }
    }

    /**
     * Adds 1.9.1 book metadata: series/volume order, user tags and the cached
     * remaining reading estimate used by smart collections.
     */
    fun applyMigration23To24(execSql: (String) -> Unit) {
        execSql("ALTER TABLE BookEntity ADD COLUMN series TEXT DEFAULT NULL")
        execSql("ALTER TABLE BookEntity ADD COLUMN seriesIndex REAL DEFAULT NULL")
        execSql("ALTER TABLE BookEntity ADD COLUMN manualSeriesOrder INTEGER DEFAULT NULL")
        execSql("ALTER TABLE BookEntity ADD COLUMN tags TEXT DEFAULT NULL")
        execSql("ALTER TABLE BookEntity ADD COLUMN estimatedMinutesLeft INTEGER DEFAULT NULL")
    }

    val MANUAL_MIGRATION_23_24 = object : Migration(23, 24) {
        override fun migrate(database: SupportSQLiteDatabase) {
            applyMigration23To24(database::execSQL)
        }
    }

    /**
     * Marks how a reading session was spent (reading or listening). Nullable so
     * rows from older backups without this column remain valid.
     */
    fun applyMigration24To25(execSql: (String) -> Unit) {
        execSql("ALTER TABLE ReadingSessionEntity ADD COLUMN activity TEXT DEFAULT NULL")
    }

    val MANUAL_MIGRATION_24_25 = object : Migration(24, 25) {
        override fun migrate(database: SupportSQLiteDatabase) {
            applyMigration24To25(database::execSQL)
        }
    }

    /**
     * Adds note tags/favorite and the 1.9.3 study-card and full-text search
     * tables. New note columns are nullable so v25 backups stay restorable.
     */
    fun applyMigration25To26(execSql: (String) -> Unit) {
        execSql("ALTER TABLE NoteEntity ADD COLUMN tagsJson TEXT")
        execSql("ALTER TABLE NoteEntity ADD COLUMN favorite INTEGER")
        execSql(
            """
            CREATE TABLE IF NOT EXISTS `StudyCardEntity` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `kind` TEXT NOT NULL,
                `bookId` INTEGER,
                `noteId` INTEGER,
                `front` TEXT NOT NULL,
                `back` TEXT NOT NULL,
                `context` TEXT NOT NULL,
                `tagsJson` TEXT,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                `reviewCount` INTEGER NOT NULL,
                `knownCount` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        execSql(
            "CREATE INDEX IF NOT EXISTS `index_StudyCardEntity_bookId` ON `StudyCardEntity` (`bookId`)"
        )
        execSql(
            "CREATE INDEX IF NOT EXISTS `index_StudyCardEntity_noteId` ON `StudyCardEntity` (`noteId`)"
        )
        execSql(
            """
            CREATE TABLE IF NOT EXISTS `BookSearchIndexEntity` (
                `bookId` INTEGER NOT NULL,
                `locationType` TEXT NOT NULL,
                `locationValue` INTEGER NOT NULL,
                `text` TEXT NOT NULL,
                `normalizedText` TEXT NOT NULL,
                `chapterTitle` TEXT,
                `signature` TEXT NOT NULL,
                PRIMARY KEY(`bookId`, `locationType`, `locationValue`)
            )
            """.trimIndent()
        )
        execSql(
            "CREATE INDEX IF NOT EXISTS `index_BookSearchIndexEntity_bookId` ON `BookSearchIndexEntity` (`bookId`)"
        )
    }

    val MANUAL_MIGRATION_25_26 = object : Migration(25, 26) {
        override fun migrate(database: SupportSQLiteDatabase) {
            applyMigration25To26(database::execSQL)
        }
    }

    val MANUAL_MIGRATIONS: Array<Migration>
        get() = arrayOf(
            MANUAL_MIGRATION_2_3, // creates LanguageHistoryEntity table(if does not exist)
            MANUAL_MIGRATION_4_5, // creates ColorPresetEntity table(if does not exist)
            MANUAL_MIGRATION_5_6, // creates FavoriteDirectoryEntity table(if does not exist)
            MANUAL_MIGRATION_13_14, // remove nullability from ColorPresetEntity
            MANUAL_MIGRATION_14_15, // remove author nullability from BookEntity
            MANUAL_MIGRATION_15_16, // merge CategoryEntity and CategorySortEntity
            MANUAL_MIGRATION_16_17, // add PDF source and reader state
            MANUAL_MIGRATION_17_18, // add local reading statistics
            MANUAL_MIGRATION_18_19, // cache extracted PDF page text
            MANUAL_MIGRATION_19_20, // reader notes with highlights
            MANUAL_MIGRATION_20_21, // reading bookmarks
            MANUAL_MIGRATION_21_22, // content hash and FB2.ZIP archive entry
            MANUAL_MIGRATION_22_23, // index contentHash for exact duplicate lookup
            MANUAL_MIGRATION_23_24, // series, tags and remaining reading estimate
            MANUAL_MIGRATION_24_25, // reading vs listening session activity
            MANUAL_MIGRATION_25_26 // note tags/favorite, study cards, library search index
        )
}
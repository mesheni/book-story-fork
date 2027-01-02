/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.local.room

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.sql.DriverManager
import java.sql.Statement

/**
 * Runs the real migration SQL against SQLite databases matching the exported
 * v21/v22 BookEntity schemas.
 */
class BookMigrationTest {

    private val createV21BookEntity = """
        CREATE TABLE BookEntity (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `title` TEXT NOT NULL,
            `author` TEXT NOT NULL,
            `description` TEXT,
            `filePath` TEXT NOT NULL,
            `scrollIndex` INTEGER NOT NULL,
            `scrollOffset` INTEGER NOT NULL,
            `progress` REAL NOT NULL,
            `image` TEXT,
            `categories` TEXT NOT NULL DEFAULT '[]',
            `sourceUri` TEXT DEFAULT NULL,
            `pdfOpenMode` TEXT DEFAULT NULL,
            `pdfPage` INTEGER NOT NULL DEFAULT 0,
            `pdfProgress` REAL NOT NULL DEFAULT 0.0
        )
    """.trimIndent()

    /** Exact BookEntity schema exported by the first 1.9 builds (version 22, no index). */
    private val createV22BookEntity = """
        CREATE TABLE BookEntity (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `title` TEXT NOT NULL,
            `author` TEXT NOT NULL,
            `description` TEXT,
            `filePath` TEXT NOT NULL,
            `scrollIndex` INTEGER NOT NULL,
            `scrollOffset` INTEGER NOT NULL,
            `progress` REAL NOT NULL,
            `image` TEXT,
            `categories` TEXT NOT NULL DEFAULT '[]',
            `sourceUri` TEXT DEFAULT NULL,
            `pdfOpenMode` TEXT DEFAULT NULL,
            `pdfPage` INTEGER NOT NULL DEFAULT 0,
            `pdfProgress` REAL NOT NULL DEFAULT 0.0,
            `contentHash` TEXT DEFAULT NULL,
            `archiveEntry` TEXT DEFAULT NULL
        )
    """.trimIndent()

    private val createV22NoteEntity = """
        CREATE TABLE NoteEntity (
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

    private fun schemaJson(version: Int): JsonObject {
        val relative = "schemas/ua.acclorite.book_story.data.local.room.BookDatabase/$version.json"
        val file = listOf(File(relative), File("app/$relative")).firstOrNull { it.isFile }
            ?: error("Missing exported Room schema: $relative")
        return Json.parseToJsonElement(file.readText()).jsonObject
            .getValue("database").jsonObject
    }

    private fun bookEntityIndexNames(schema: JsonObject): List<String> {
        val bookEntity = schema.getValue("entities").jsonArray
            .map { it.jsonObject }
            .first { it.getValue("tableName").jsonPrimitive.content == "BookEntity" }
        return bookEntity["indices"]?.jsonArray
            ?.map { it.jsonObject.getValue("name").jsonPrimitive.content }
            .orEmpty()
    }

    @Test
    fun exportedSchemasAndRegisteredMigrationsPreserveVersion22Compatibility() {
        val v22 = schemaJson(22)
        assertEquals(22, v22.getValue("version").jsonPrimitive.int)
        // The identity hash must stay exactly the one shipped by earlier 1.9 builds.
        assertEquals("479ed494a872d4ab07f82d88b2a923b1", v22.getValue("identityHash").jsonPrimitive.content)
        assertFalse("index_BookEntity_contentHash" in bookEntityIndexNames(v22))

        val v23 = schemaJson(23)
        assertEquals(23, v23.getValue("version").jsonPrimitive.int)
        assertTrue("index_BookEntity_contentHash" in bookEntityIndexNames(v23))

        val v24 = schemaJson(24)
        assertEquals(24, v24.getValue("version").jsonPrimitive.int)
        val bookColumns = v24.getValue("entities").jsonArray
            .map { it.jsonObject }
            .first { it.getValue("tableName").jsonPrimitive.content == "BookEntity" }
            .getValue("fields").jsonArray
            .map { it.jsonObject.getValue("columnName").jsonPrimitive.content }
            .toSet()
        assertTrue(
            "v24 BookEntity missing metadata columns: $bookColumns",
            bookColumns.containsAll(
                setOf("series", "seriesIndex", "manualSeriesOrder", "tags", "estimatedMinutesLeft")
            )
        )

        val v25 = schemaJson(25)
        assertEquals(25, v25.getValue("version").jsonPrimitive.int)
        val sessionFields = v25.getValue("entities").jsonArray
            .map { it.jsonObject }
            .first { it.getValue("tableName").jsonPrimitive.content == "ReadingSessionEntity" }
            .getValue("fields").jsonArray
            .map { it.jsonObject }
        val activityField = sessionFields.first { it.getValue("columnName").jsonPrimitive.content == "activity" }
        assertEquals("TEXT", activityField.getValue("affinity").jsonPrimitive.content)
        assertTrue(activityField["notNull"]?.jsonPrimitive?.content != "true")

        val v26 = schemaJson(26)
        assertEquals(26, v26.getValue("version").jsonPrimitive.int)
        val v26Entities = v26.getValue("entities").jsonArray.associate {
            val entity = it.jsonObject
            entity.getValue("tableName").jsonPrimitive.content to entity
        }
        val noteFields = v26Entities.getValue("NoteEntity").getValue("fields").jsonArray
            .map { it.jsonObject.getValue("columnName").jsonPrimitive.content }
        assertTrue("tagsJson" in noteFields)
        assertTrue("favorite" in noteFields)
        assertTrue("StudyCardEntity" in v26Entities)
        assertTrue("BookSearchIndexEntity" in v26Entities)

        val migrations = DatabaseHelper.MANUAL_MIGRATIONS
        assertTrue(migrations.any { it.startVersion == 21 && it.endVersion == 22 })
        assertTrue(migrations.any { it.startVersion == 22 && it.endVersion == 23 })
        assertTrue(migrations.any { it.startVersion == 23 && it.endVersion == 24 })
        assertTrue(migrations.any { it.startVersion == 24 && it.endVersion == 25 })
        assertTrue(migrations.any { it.startVersion == 25 && it.endVersion == 26 })
    }

    @Test
    fun migration25To26AddsNoteMetadataAndStudySearchTables() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { connection ->
            connection.createStatement().use { statement ->
                statement.execute(createV22NoteEntity)
                statement.execute(
                    """
                    INSERT INTO NoteEntity
                        (bookId, selectedText, note, color, chapterIndex, createdAt)
                    VALUES
                        (1, 'Цитата', 'Заметка', 1, 2, 1000)
                    """.trimIndent()
                )
            }

            DatabaseHelper.applyMigration25To26 { sql ->
                connection.createStatement().use { it.execute(sql) }
            }

            connection.createStatement().use { statement ->
                statement.executeQuery(
                    "SELECT selectedText, tagsJson, favorite FROM NoteEntity WHERE bookId = 1"
                ).use { cursor ->
                    assertTrue(cursor.next())
                    assertEquals("Цитата", cursor.getString("selectedText"))
                    assertNull(cursor.getString("tagsJson"))
                    assertNull(cursor.getObject("favorite"))
                    assertFalse(cursor.next())
                }
                statement.execute(
                    "UPDATE NoteEntity SET tagsJson = '[\"важное\"]', favorite = 1 WHERE bookId = 1"
                )
                statement.executeQuery(
                    "SELECT tagsJson, favorite FROM NoteEntity WHERE bookId = 1"
                ).use { cursor ->
                    assertTrue(cursor.next())
                    assertEquals("[\"важное\"]", cursor.getString("tagsJson"))
                    assertEquals(1, cursor.getInt("favorite"))
                }
                statement.execute(
                    """
                    INSERT INTO StudyCardEntity
                        (kind, bookId, noteId, front, back, context, createdAt, updatedAt, reviewCount, knownCount)
                    VALUES
                        ('FLASHCARD', 1, 1, 'Вопрос', 'Ответ', 'Цитата', 1000, 1000, 0, 0)
                    """.trimIndent()
                )
                statement.executeQuery(
                    "SELECT front, back, context FROM StudyCardEntity WHERE bookId = 1"
                ).use { cursor ->
                    assertTrue(cursor.next())
                    assertEquals("Вопрос", cursor.getString("front"))
                    assertEquals("Ответ", cursor.getString("back"))
                    assertEquals("Цитата", cursor.getString("context"))
                }
                statement.execute(
                    """
                    INSERT INTO BookSearchIndexEntity
                        (bookId, locationType, locationValue, text, normalizedText, signature)
                    VALUES
                        (1, 'TEXT', 3, 'Цитата', 'цитата', 'sig')
                    """.trimIndent()
                )
                statement.executeQuery(
                    "SELECT text, normalizedText FROM BookSearchIndexEntity WHERE bookId = 1"
                ).use { cursor ->
                    assertTrue(cursor.next())
                    assertEquals("Цитата", cursor.getString("text"))
                    assertEquals("цитата", cursor.getString("normalizedText"))
                }
                assertTrue(hasIndex(statement, "StudyCardEntity", "index_StudyCardEntity_bookId"))
                assertTrue(hasIndex(statement, "BookSearchIndexEntity", "index_BookSearchIndexEntity_bookId"))
            }
        }
    }

    @Test
    fun migration24To25AddsNullableActivityAndPreservesSessions() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { connection ->
            connection.createStatement().use { statement ->
                statement.execute(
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
                statement.execute(
                    """
                    INSERT INTO ReadingSessionEntity
                        (sessionId, dayEpoch, bookId, bookTitle, startedAt, durationMillis,
                         format, startProgress, endProgress)
                    VALUES
                        ('s1', 20000, 1, 'Книга', 1700000000000, 90000, 'EPUB', 0.1, 0.2)
                    """.trimIndent()
                )
            }

            DatabaseHelper.applyMigration24To25 { sql ->
                connection.createStatement().use { it.execute(sql) }
            }

            connection.createStatement().use { statement ->
                statement.executeQuery(
                    "SELECT sessionId, bookTitle, format, durationMillis, activity FROM ReadingSessionEntity WHERE sessionId = 's1'"
                ).use { cursor ->
                    assertTrue(cursor.next())
                    assertEquals("Книга", cursor.getString("bookTitle"))
                    assertEquals("EPUB", cursor.getString("format"))
                    assertEquals(90_000L, cursor.getLong("durationMillis"))
                    assertNull(cursor.getString("activity"))
                    assertFalse(cursor.next())
                }

                statement.execute("UPDATE ReadingSessionEntity SET activity = 'LISTENING' WHERE sessionId = 's1'")
                statement.executeQuery("SELECT activity FROM ReadingSessionEntity WHERE sessionId = 's1'")
                    .use { cursor ->
                        assertTrue(cursor.next())
                        assertEquals("LISTENING", cursor.getString("activity"))
                    }
            }
        }
    }

    @Test
    fun migration23To24AddsNullableMetadataColumnsAndPreservesBookAndNotes() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { connection ->
            connection.createStatement().use { statement ->
                statement.execute(createV22BookEntity)
                statement.execute(createV22NoteEntity)
                statement.execute(
                    """
                    INSERT INTO BookEntity
                        (id, title, author, filePath, scrollIndex, scrollOffset, progress,
                         categories, contentHash, archiveEntry)
                    VALUES
                        (1, 'Идиот', 'Достоевский', '/books/idiot.epub', 4, 12, 0.35,
                         '[]', 'hash-1', NULL)
                    """.trimIndent()
                )
                statement.execute(
                    """
                    INSERT INTO NoteEntity
                        (bookId, selectedText, note, color, createdAt)
                    VALUES
                        (1, 'Цитата', 'Заметка', 1, 2000)
                    """.trimIndent()
                )
            }

            DatabaseHelper.applyMigration23To24 { sql ->
                connection.createStatement().use { it.execute(sql) }
            }

            connection.createStatement().use { statement ->
                statement.executeQuery(
                    """
                    SELECT b.title, b.scrollIndex, b.scrollOffset, b.progress,
                           b.series, b.seriesIndex, b.manualSeriesOrder,
                           b.tags, b.estimatedMinutesLeft, n.note
                    FROM BookEntity b
                    JOIN NoteEntity n ON n.bookId = b.id
                    WHERE b.id = 1
                    """.trimIndent()
                ).use { cursor ->
                    assertTrue(cursor.next())
                    assertEquals("Идиот", cursor.getString("title"))
                    assertEquals(4, cursor.getInt("scrollIndex"))
                    assertEquals(12, cursor.getInt("scrollOffset"))
                    assertEquals(0.35, cursor.getDouble("progress"), 0.0001)
                    assertNull(cursor.getString("series"))
                    assertNull(cursor.getObject("seriesIndex"))
                    assertNull(cursor.getObject("manualSeriesOrder"))
                    assertNull(cursor.getString("tags"))
                    assertNull(cursor.getObject("estimatedMinutesLeft"))
                    assertEquals("Заметка", cursor.getString("note"))
                    assertFalse(cursor.next())
                }
            }
        }
    }

    private fun hasIndex(statement: Statement, table: String, indexName: String): Boolean {
        statement.executeQuery("PRAGMA index_list('$table')").use { cursor ->
            val nameIndex = cursor.findColumn("name")
            while (cursor.next()) {
                if (cursor.getString(nameIndex) == indexName) return true
            }
        }
        return false
    }

    @Test
    fun migration21To22AddsNullableColumnsWithoutChangingSchema22Indexes() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { connection ->
            connection.createStatement().use { statement ->
                statement.execute(createV21BookEntity)
                statement.execute(
                    """
                    INSERT INTO BookEntity
                        (title, author, filePath, scrollIndex, scrollOffset, progress, categories)
                    VALUES
                        ('Преступление и наказание', 'Достоевский', '/books/crime.epub', 3, 10, 0.42, '[]')
                    """.trimIndent()
                )
            }

            DatabaseHelper.applyMigration21To22 { sql ->
                connection.createStatement().use { it.execute(sql) }
            }

            connection.createStatement().use { statement ->
                statement.executeQuery(
                    "SELECT title, author, progress, contentHash, archiveEntry FROM BookEntity"
                ).use { cursor ->
                    assertTrue(cursor.next())
                    assertEquals("Преступление и наказание", cursor.getString("title"))
                    assertEquals("Достоевский", cursor.getString("author"))
                    assertEquals(0.42, cursor.getDouble("progress"), 0.0001)
                    assertNull(cursor.getString("contentHash"))
                    assertNull(cursor.getString("archiveEntry"))
                    assertFalse(cursor.next())
                }

                statement.execute(
                    "UPDATE BookEntity SET contentHash = 'abc', archiveEntry = 'book.fb2' WHERE id = 1"
                )
                statement.executeQuery(
                    "SELECT contentHash, archiveEntry FROM BookEntity WHERE id = 1"
                ).use { cursor ->
                    assertTrue(cursor.next())
                    assertEquals("abc", cursor.getString("contentHash"))
                    assertEquals("book.fb2", cursor.getString("archiveEntry"))
                }

                // Schema 22 must stay byte-for-byte compatible with earlier 1.9 builds;
                // the index belongs to migration 22 -> 23 only.
                assertFalse(
                    "index_BookEntity_contentHash must not be created by migration 21 -> 22",
                    hasIndex(statement, "BookEntity", "index_BookEntity_contentHash")
                )
            }
        }
    }

    @Test
    fun migration22To23AddsIndexAndPreservesBookPositionAndNotes() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { connection ->
            connection.createStatement().use { statement ->
                statement.execute(createV22BookEntity)
                statement.execute(createV22NoteEntity)
                statement.execute(
                    """
                    INSERT INTO BookEntity
                        (id, title, author, filePath, scrollIndex, scrollOffset, progress,
                         categories, contentHash, archiveEntry)
                    VALUES
                        (1, 'Преступление и наказание', 'Достоевский', '/books/crime.fb2.zip',
                         7, 42, 0.63, '[]', 'abc', 'crime.fb2')
                    """.trimIndent()
                )
                statement.execute(
                    """
                    INSERT INTO NoteEntity
                        (bookId, selectedText, note, color, chapterIndex, createdAt)
                    VALUES
                        (1, 'Раскольников', 'Важная заметка', 1, 2, 1000)
                    """.trimIndent()
                )
            }

            DatabaseHelper.applyMigration22To23 { sql ->
                connection.createStatement().use { it.execute(sql) }
            }

            connection.createStatement().use { statement ->
                assertTrue(
                    hasIndex(statement, "BookEntity", "index_BookEntity_contentHash")
                )
                statement.executeQuery(
                    """
                    SELECT b.title, b.scrollIndex, b.scrollOffset, b.progress,
                           b.contentHash, b.archiveEntry, n.note
                    FROM BookEntity b
                    JOIN NoteEntity n ON n.bookId = b.id
                    WHERE b.id = 1
                    """.trimIndent()
                ).use { cursor ->
                    assertTrue(cursor.next())
                    assertEquals("Преступление и наказание", cursor.getString("title"))
                    assertEquals(7, cursor.getInt("scrollIndex"))
                    assertEquals(42, cursor.getInt("scrollOffset"))
                    assertEquals(0.63, cursor.getDouble("progress"), 0.0001)
                    assertEquals("abc", cursor.getString("contentHash"))
                    assertEquals("crime.fb2", cursor.getString("archiveEntry"))
                    assertEquals("Важная заметка", cursor.getString("note"))
                    assertFalse(cursor.next())
                }
            }
        }
    }

    @Test
    fun upgradingFrom21RunsBothStepsAndCreatesIndex() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { connection ->
            connection.createStatement().use { statement ->
                statement.execute(createV21BookEntity)
                statement.execute(
                    """
                    INSERT INTO BookEntity
                        (title, author, filePath, scrollIndex, scrollOffset, progress, categories)
                    VALUES
                        ('Идиот', 'Достоевский', '/books/idiot.epub', 2, 5, 0.1, '[]')
                    """.trimIndent()
                )
            }

            DatabaseHelper.applyMigration21To22 { sql ->
                connection.createStatement().use { it.execute(sql) }
            }
            DatabaseHelper.applyMigration22To23 { sql ->
                connection.createStatement().use { it.execute(sql) }
            }

            connection.createStatement().use { statement ->
                assertTrue(
                    hasIndex(statement, "BookEntity", "index_BookEntity_contentHash")
                )
                statement.executeQuery(
                    "SELECT title, progress, contentHash, archiveEntry FROM BookEntity WHERE id = 1"
                ).use { cursor ->
                    assertTrue(cursor.next())
                    assertEquals("Идиот", cursor.getString("title"))
                    assertEquals(0.1, cursor.getDouble("progress"), 0.0001)
                    assertNull(cursor.getString("contentHash"))
                    assertNull(cursor.getString("archiveEntry"))
                    assertFalse(cursor.next())
                }
            }
        }
    }
}

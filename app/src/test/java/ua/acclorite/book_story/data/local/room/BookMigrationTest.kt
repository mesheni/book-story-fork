/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.local.room

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.sql.DriverManager

/**
 * Runs the real 21 -> 22 migration SQL against a SQLite database created with
 * the exported v21 BookEntity schema.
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

    @Test
    fun migration21To22AddsNullableColumnsAndPreservesExistingRows() {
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

                val indexes = mutableSetOf<String>()
                statement.executeQuery("PRAGMA index_list('BookEntity')").use { cursor ->
                    val nameIndex = cursor.findColumn("name")
                    while (cursor.next()) indexes.add(cursor.getString(nameIndex))
                }
                assertTrue("Missing contentHash index: $indexes", "index_BookEntity_contentHash" in indexes)
            }
        }
    }
}

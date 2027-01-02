package ua.acclorite.book_story.data.backup

import org.junit.Assert.assertThrows
import org.junit.Test

class BackupValidationTest {
    private val schema = mapOf(
        "BookEntity" to mapOf("id" to BackupColumn("INTEGER", true)),
        "NoteEntity" to mapOf("id" to BackupColumn("INTEGER", true), "bookId" to BackupColumn("INTEGER", true))
    )
    private fun row(id: Long) = mapOf("id" to BackupValue.Integer(id))

    @Test fun acceptsValidReferences() {
        validateBackupTables(mapOf("BookEntity" to listOf(row(1)), "NoteEntity" to listOf(row(2) + ("bookId" to BackupValue.Integer(1)))), schema)
    }

    @Test fun rejectsUnknownColumnsAndMissingBooks() {
        assertThrows(IllegalArgumentException::class.java) {
            validateBackupTables(mapOf("BookEntity" to listOf(row(1) + ("extra" to BackupValue.Text("x"))), "NoteEntity" to emptyList()), schema)
        }
        assertThrows(IllegalArgumentException::class.java) {
            validateBackupTables(mapOf("BookEntity" to listOf(row(1)), "NoteEntity" to listOf(row(2) + ("bookId" to BackupValue.Integer(99)))), schema)
        }
    }

    @Test fun acceptsOlderRowsMissingNullableColumns() {
        val schemaWithNewColumns = mapOf(
            "BookEntity" to mapOf(
                "id" to BackupColumn("INTEGER", true),
                "contentHash" to BackupColumn("TEXT", false),
                "archiveEntry" to BackupColumn("TEXT", false),
                "series" to BackupColumn("TEXT", false),
                "seriesIndex" to BackupColumn("REAL", false),
                "manualSeriesOrder" to BackupColumn("INTEGER", false),
                "tags" to BackupColumn("TEXT", false),
                "estimatedMinutesLeft" to BackupColumn("INTEGER", false)
            ),
            "NoteEntity" to mapOf("id" to BackupColumn("INTEGER", true), "bookId" to BackupColumn("INTEGER", true))
        )
        validateBackupTables(
            mapOf("BookEntity" to listOf(row(1)), "NoteEntity" to emptyList()),
            schemaWithNewColumns
        )
        assertThrows(IllegalArgumentException::class.java) {
            validateBackupTables(
                mapOf(
                    "BookEntity" to listOf(mapOf("contentHash" to BackupValue.Text("hash"))),
                    "NoteEntity" to emptyList()
                ),
                schemaWithNewColumns
            )
        }
    }

    @Test fun acceptsOldReadingSessionRowWithoutActivity() {
        val schemaWithActivity = mapOf(
            "BookEntity" to mapOf("id" to BackupColumn("INTEGER", true)),
            "ReadingSessionEntity" to mapOf(
                "id" to BackupColumn("INTEGER", true),
                "bookId" to BackupColumn("INTEGER", false),
                "activity" to BackupColumn("TEXT", false)
            )
        )
        validateBackupTables(
            mapOf(
                "BookEntity" to listOf(row(1)),
                "ReadingSessionEntity" to listOf(
                    mapOf("id" to BackupValue.Integer(1), "bookId" to BackupValue.Integer(1))
                )
            ),
            schemaWithActivity
        )
        validateBackupTables(
            mapOf(
                "BookEntity" to listOf(row(1)),
                "ReadingSessionEntity" to listOf(
                    mapOf(
                        "id" to BackupValue.Integer(1),
                        "bookId" to BackupValue.Integer(1),
                        "activity" to BackupValue.Text("LISTENING")
                    )
                )
            ),
            schemaWithActivity
        )
    }

    @Test fun acceptsOldBackupMissingNewTablesAndNoteColumns() {
        val schemaWithStudy = mapOf(
            "BookEntity" to mapOf("id" to BackupColumn("INTEGER", true)),
            "NoteEntity" to mapOf(
                "id" to BackupColumn("INTEGER", true),
                "bookId" to BackupColumn("INTEGER", true),
                "tagsJson" to BackupColumn("TEXT", false),
                "favorite" to BackupColumn("INTEGER", false)
            ),
            "StudyCardEntity" to mapOf(
                "id" to BackupColumn("INTEGER", true),
                "front" to BackupColumn("TEXT", true)
            )
        )
        // v25 backup: only two tables and old NoteEntity rows without new columns.
        validateBackupTables(
            mapOf(
                "BookEntity" to listOf(row(1)),
                "NoteEntity" to listOf(row(2) + ("bookId" to BackupValue.Integer(1)))
            ),
            schemaWithStudy
        )
        // Unknown table is still rejected.
        assertThrows(IllegalArgumentException::class.java) {
            validateBackupTables(
                mapOf(
                    "BookEntity" to listOf(row(1)),
                    "NoteEntity" to emptyList(),
                    "UnknownEntity" to emptyList()
                ),
                schemaWithStudy
            )
        }
        // Missing mandatory tables (notes/bookmarks) is a corrupt backup and
        // must be rejected instead of wiping existing data.
        assertThrows(IllegalArgumentException::class.java) {
            validateBackupTables(
                mapOf("BookEntity" to listOf(row(1))),
                schemaWithStudy
            )
        }
    }

    @Test fun rejectsWrongValueTypesAndDuplicateIds() {
        assertThrows(IllegalArgumentException::class.java) {
            validateBackupTables(mapOf("BookEntity" to listOf(mapOf("id" to BackupValue.Text("1"))), "NoteEntity" to emptyList()), schema)
        }
        assertThrows(IllegalArgumentException::class.java) {
            validateBackupTables(mapOf("BookEntity" to listOf(row(1), row(1)), "NoteEntity" to emptyList()), schema)
        }
    }
}

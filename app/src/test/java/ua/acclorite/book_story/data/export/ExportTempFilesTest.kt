package ua.acclorite.book_story.data.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File

class ExportTempFilesTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun preparedExportSurvivesAndCopiesToDestination() {
        val directory = File(temp.root, "notes")
        val file = createPendingExportFile(directory, "заметки для Obsidian")

        assertTrue(file.isFile)
        val output = ByteArrayOutputStream()
        copyPendingExportTo(file, output)
        assertEquals("заметки для Obsidian", output.toString(Charsets.UTF_8.name()))

        deletePendingExportFile(file)
        assertFalse(file.exists())
    }

    @Test
    fun missingPreparedExportFailsInsteadOfWritingEmptyFile() {
        val missing = File(temp.root, "missing-export.md")
        assertThrows(IllegalArgumentException::class.java) {
            copyPendingExportTo(missing, ByteArrayOutputStream())
        }
    }
}

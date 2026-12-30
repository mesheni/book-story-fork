package ua.acclorite.book_story.data.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalPdfSnapshotTest {
    @Test fun filenameIsStableAndCannotEscapeItsDirectory() {
        val name = externalPdfSnapshotName("content://provider/../file?name=../../test.pdf")
        assertEquals(name, externalPdfSnapshotName("content://provider/../file?name=../../test.pdf"))
        assertTrue(name.matches(Regex("[0-9a-f]{64}\\.pdf")))
        assertNotEquals(name, externalPdfSnapshotName("content://provider/other"))
    }

    @Test fun importLeasesAreReferenceCountedAndReleaseOnce() {
        val registry = ImportLeaseRegistry()
        val first = registry.retain("base")
        val second = registry.retain("base")

        assertTrue(registry.isActive("base"))
        assertEquals(setOf("base"), registry.activeBases())

        first.release()
        first.release() // idempotent: the second lease still protects the snapshot
        assertTrue(registry.isActive("base"))
        assertEquals(setOf("base"), registry.activeBases())

        second.release()
        second.release()
        assertEquals(false, registry.isActive("base"))
        assertEquals(emptySet<String>(), registry.activeBases())
    }
}

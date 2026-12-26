/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.core.helpers

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.security.MessageDigest

class ContentHasherTest {
    @Test
    fun hashesKnownVector() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            ContentHasher.sha256Hex(ByteArrayInputStream("abc".toByteArray()))
        )
    }

    @Test
    fun hashesLargeStreamsInChunks() {
        val bytes = ByteArray(100_000) { index -> (index % 251).toByte() }
        val expected = MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        assertEquals(expected, ContentHasher.sha256Hex(ByteArrayInputStream(bytes)))
    }
}

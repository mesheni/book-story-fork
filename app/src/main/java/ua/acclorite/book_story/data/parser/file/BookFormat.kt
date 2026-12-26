/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.parser.file

import java.util.Locale

enum class BookFormat(
    val extensions: List<String>,
    val mimeTypes: Set<String>,
    val preferredExtension: String,
    val storageExtension: String
) {
    PDF(listOf(".pdf"), setOf("application/pdf", "application/x-pdf"), ".pdf", "pdf"),
    EPUB(listOf(".epub"), setOf("application/epub+zip"), ".epub", "epub"),
    FB2(
        listOf(".fb2"),
        setOf("application/x-fictionbook+xml", "application/x-fictionbook", "text/x-fictionbook", "application/fb2"),
        ".fb2",
        "fb2"
    ),
    FB2_ZIP(
        listOf(".fb2.zip", ".zip"),
        setOf("application/zip", "application/x-zip-compressed"),
        ".fb2.zip",
        "fb2.zip"
    ),
    TXT(listOf(".txt"), setOf("text/plain"), ".txt", "txt"),
    HTML(listOf(".html", ".htm"), setOf("text/html", "application/xhtml+xml"), ".html", "html"),
    MARKDOWN(listOf(".md", ".markdown"), setOf("text/markdown", "text/x-markdown"), ".md", "md");

    fun matchesName(name: String): Boolean {
        val lower = name.trim().lowercase(Locale.ROOT)
        return extensions.any { lower.endsWith(it) }
    }

    fun matchesMime(mimeType: String?): Boolean {
        val normalized = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT) ?: return false
        return normalized in mimeTypes
    }
}

fun bookFormatFromName(name: String?): BookFormat? {
    if (name.isNullOrBlank()) return null
    return BookFormat.entries.firstOrNull { it.matchesName(name) }
}

fun bookFormatFromMime(mimeType: String?): BookFormat? {
    if (mimeType.isNullOrBlank()) return null
    return BookFormat.entries.firstOrNull { it.matchesMime(mimeType) }
}

fun isZipMagicBytes(bytes: ByteArray): Boolean {
    if (bytes.size < 4 || bytes[0] != 'P'.code.toByte() || bytes[1] != 'K'.code.toByte()) return false
    val third = bytes[2].toInt() and 0xFF
    val fourth = bytes[3].toInt() and 0xFF
    return (third == 3 && fourth == 4) || (third == 5 && fourth == 6) || (third == 7 && fourth == 8)
}

/**
 * Resolves the book format from extension, magic bytes and MIME hint.
 * Strong magic (PDF/ZIP) wins over wrong or generic MIME; a ZIP is classified
 * by its entries when they are known.
 */
fun resolveBookFormat(
    displayName: String?,
    mimeType: String?,
    headBytes: ByteArray?,
    zipEntries: List<String>? = null
): BookFormat? {
    val byName = bookFormatFromName(displayName)
    val head = headBytes ?: ByteArray(0)

    if (head.isNotEmpty()) {
        if (head.startsWithBytes("%PDF-")) return BookFormat.PDF
        if (isZipMagicBytes(head)) {
            if (zipEntries != null) {
                val entries = zipEntries.map { it.lowercase(Locale.ROOT) }
                if (entries.any { it == "meta-inf/container.xml" || it.endsWith(".opf") }) return BookFormat.EPUB
                if (entries.any { it.endsWith(".fb2") }) return BookFormat.FB2_ZIP
                return null
            }
            return byName?.takeIf { it == BookFormat.EPUB || it == BookFormat.FB2_ZIP }
                ?: bookFormatFromMime(mimeType)?.takeIf { it == BookFormat.EPUB || it == BookFormat.FB2_ZIP }
        }
    }

    if (head.isNotEmpty() && looksLikeText(head)) {
        val text = String(head, Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        if (text.contains("<FictionBook", ignoreCase = true)) return BookFormat.FB2
        if (byName != null) return byName
        if (text.startsWith("<!DOCTYPE html", ignoreCase = true) || text.startsWith("<html", ignoreCase = true)) {
            return BookFormat.HTML
        }
        val byMime = bookFormatFromMime(mimeType)
        if (byMime == BookFormat.HTML || byMime == BookFormat.MARKDOWN || byMime == BookFormat.TXT || byMime == BookFormat.FB2) {
            return byMime
        }
        return BookFormat.TXT
    }

    if (byName != null) return byName
    return bookFormatFromMime(mimeType)
}

private fun ByteArray.startsWithBytes(prefix: String): Boolean {
    val bytes = prefix.toByteArray(Charsets.US_ASCII)
    if (size < bytes.size) return false
    return bytes.indices.all { this[it] == bytes[it] }
}

private fun looksLikeText(bytes: ByteArray): Boolean {
    if (bytes.any { it == 0.toByte() }) return false
    val control = bytes.count { value ->
        val code = value.toInt() and 0xFF
        code < 0x20 && code != '\n'.code && code != '\r'.code && code != '\t'.code
    }
    return control * 10 <= bytes.size
}

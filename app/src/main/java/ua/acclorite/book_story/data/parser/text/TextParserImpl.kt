/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.parser.text

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ua.acclorite.book_story.core.log.logE
import ua.acclorite.book_story.data.model.file.CachedFile
import ua.acclorite.book_story.data.parser.archive.ZipFb2Reader
import ua.acclorite.book_story.domain.model.reader.ReaderText
import java.io.ByteArrayInputStream
import javax.inject.Inject

private const val TAG = "TextParser"

class TextParserImpl @Inject constructor(
    // Markdown parser (Markdown)
    private val txtTextParser: TxtTextParser,
    private val pdfTextParser: PdfTextParser,

    // Document parser (HTML+Markdown)
    private val epubTextParser: EpubTextParser,
    private val htmlTextParser: HtmlTextParser,
    private val xmlTextParser: XmlTextParser
) : TextParser {

    override suspend fun parse(cachedFile: CachedFile, onProgress: (Float) -> Unit): List<ReaderText> {
        if (!cachedFile.canAccess()) {
            logE(TAG, "File does not exist or no read access is granted.")
            throw IllegalStateException("File does not exist or no read access is granted.")
        }

        val fileFormat = ".${cachedFile.name.substringAfterLast(".")}".lowercase().trim()
        return withContext(Dispatchers.IO) {
            when (fileFormat) {
                ".pdf" -> {
                    pdfTextParser.parse(cachedFile, onProgress)
                }

                ".epub" -> {
                    epubTextParser.parse(cachedFile)
                }

                ".txt" -> {
                    txtTextParser.parse(cachedFile)
                }

                ".fb2" -> {
                    xmlTextParser.parse(cachedFile)
                }

                ".html" -> {
                    htmlTextParser.parse(cachedFile)
                }

                ".htm" -> {
                    htmlTextParser.parse(cachedFile)
                }

                ".md" -> {
                    htmlTextParser.parse(cachedFile)
                }

                ".markdown" -> {
                    htmlTextParser.parse(cachedFile)
                }

                else -> {
                    logE(TAG, "Wrong file format, could not find supported extension.")
                    throw IllegalArgumentException("Unsupported file format: $fileFormat")
                }
            }
        }
    }

    override suspend fun parseArchive(
        cachedFile: CachedFile,
        archiveEntry: String,
        onProgress: (Float) -> Unit
    ): List<ReaderText> {
        if (!cachedFile.canAccess()) {
            logE(TAG, "File does not exist or no read access is granted.")
            throw IllegalStateException("File does not exist or no read access is granted.")
        }
        val lowerName = cachedFile.name.lowercase().trim()
        if (!lowerName.endsWith(".fb2.zip") && !lowerName.endsWith(".zip")) {
            return parse(cachedFile, onProgress)
        }
        return withContext(Dispatchers.IO) {
            val rawFile = cachedFile.rawFile
                ?: throw IllegalStateException("Unable to read archive file.")
            try {
                val entries = ZipFb2Reader.readFb2Entries(rawFile)
                val entry = entries.firstOrNull { it.name == archiveEntry }
                    ?: throw IllegalStateException("Archive entry not found: $archiveEntry")
                xmlTextParser.parseXmlStream(ByteArrayInputStream(entry.bytes))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                logE(TAG, "Could not parse archive entry with message: ${e.message}.")
                throw IllegalStateException("Could not parse archive entry: ${e.message}", e)
            } finally {
                rawFile.delete()
            }
        }
    }
}
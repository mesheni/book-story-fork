/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.parser.text

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.yield
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import ua.acclorite.book_story.core.log.logE
import ua.acclorite.book_story.core.log.logI
import ua.acclorite.book_story.data.model.file.CachedFile
import ua.acclorite.book_story.data.parser.document.DocumentParser
import ua.acclorite.book_story.domain.model.reader.ReaderText
import java.io.InputStream
import javax.inject.Inject

private const val TAG = "XmlTextParser"

class XmlTextParser @Inject constructor(
    private val documentParser: DocumentParser
) : TextParser {

    override suspend fun parse(cachedFile: CachedFile, onProgress: (Float) -> Unit): List<ReaderText> {
        logI(TAG, "Started XML parsing: ${cachedFile.name}.")

        return parseXmlStream(cachedFile.openInputStream())
    }

    suspend fun parseXmlStream(stream: InputStream?): List<ReaderText> {
        return try {
            if (stream == null) throw IllegalStateException("XML file could not be opened.")
            val readerText = stream.use { input ->
                documentParser.parseDocument(Jsoup.parse(input, null, "", Parser.xmlParser()))
            }

            yield()

            if (
                readerText.isNullOrEmpty() ||
                readerText.filterIsInstance<ReaderText.Text>().isEmpty() ||
                readerText.filterIsInstance<ReaderText.Chapter>().isEmpty()
            ) {
                logE(TAG, "Could not extract text from XML.")
                throw IllegalStateException("Could not extract text from XML.")
            }

            logI(TAG, "Successfully finished XML parsing.")
            readerText
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logE(TAG, "Could not parse text with message: ${e.message}.")
            throw IllegalStateException("Could not parse XML: ${e.message}", e)
        }
    }
}
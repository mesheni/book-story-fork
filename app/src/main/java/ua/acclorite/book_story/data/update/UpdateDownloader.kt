/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.data.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import kotlin.coroutines.coroutineContext

class UpdateDigestMismatchException : Exception("Downloaded APK digest mismatch")

class UpdateDownloader @Inject constructor() {

    suspend fun download(
        url: String,
        destination: File,
        expectedSize: Long?,
        expectedSha256: String?,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        require(url.startsWith("https://", ignoreCase = true)) {
            "Update download must use HTTPS"
        }
        val parent = destination.parentFile ?: error("Update destination has no parent")
        check(parent.isDirectory || parent.mkdirs()) { "Unable to create update directory" }
        val temporary = File(parent, "${destination.name}.tmp")
        temporary.delete()
        try {
            val connection = openConnection(url)
            try {
                val code = connection.responseCode
                require(code in 200..299) { "Update download HTTP $code" }
                val total = connection.contentLengthLong
                    .takeIf { it > 0L }
                    ?: expectedSize?.takeIf { it > 0L }
                    ?: -1L
                connection.inputStream.use { input ->
                    temporary.outputStream().buffered().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var copied = 0L
                        var lastPercent = -1
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            coroutineContext.ensureActive()
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            copied += read
                            if (total > 0L) {
                                val progress = (copied.toDouble() / total)
                                    .coerceIn(0.0, 1.0)
                                    .toFloat()
                                val percent = (progress * 100).toInt()
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    onProgress(progress)
                                }
                            }
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
            coroutineContext.ensureActive()
            if (expectedSha256 != null && !verifyFileSha256(temporary, expectedSha256)) {
                throw UpdateDigestMismatchException()
            }
            coroutineContext.ensureActive()
            if (destination.exists()) destination.delete()
            if (!temporary.renameTo(destination)) {
                temporary.copyTo(destination, overwrite = true)
                temporary.delete()
            }
            coroutineContext.ensureActive()
            onProgress(1f)
            destination
        } catch (e: Throwable) {
            temporary.delete()
            throw e
        }
    }

    private fun openConnection(url: String): HttpURLConnection {
        var current = URL(url)
        repeat(MAX_REDIRECTS) {
            val connection = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "BookStory-Updater")
            }
            val code = connection.responseCode
            if (code in REDIRECT_CODES) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                require(!location.isNullOrBlank()) { "Download redirect without location" }
                val next = URL(current, location)
                require(next.protocol.equals("https", ignoreCase = true)) {
                    "Update download must use HTTPS"
                }
                current = next
            } else {
                return connection
            }
        }
        error("Too many download redirects")
    }

    private companion object {
        const val MAX_REDIRECTS = 5
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    }
}

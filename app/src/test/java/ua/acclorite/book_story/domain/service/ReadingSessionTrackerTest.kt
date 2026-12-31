/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.service

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ua.acclorite.book_story.core.ui.UIText
import ua.acclorite.book_story.domain.model.library.Book
import ua.acclorite.book_story.domain.model.library.PdfOpenMode
import ua.acclorite.book_story.domain.model.statistics.ReadingActivity
import ua.acclorite.book_story.domain.model.statistics.ReadingSession
import ua.acclorite.book_story.domain.repository.ReadingStatisticsRepository
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ReadingSessionTrackerTest {
    private class FakeClock(
        var elapsed: Long = 0L,
        var wall: Long = 0L,
        var zone: ZoneId = ZoneId.of("Europe/Moscow")
    ) : ReadingClock {
        override fun elapsedRealtime(): Long = elapsed
        override fun currentTimeMillis(): Long = wall
        override fun zoneId(): ZoneId = zone

        fun advance(millis: Long) {
            elapsed += millis
            wall += millis
        }
    }

    private class FakeReadingStatisticsRepository : ReadingStatisticsRepository {
        val saved = linkedMapOf<Pair<String, Long>, ReadingSession>()

        override suspend fun save(session: ReadingSession) {
            saved[session.sessionId to session.dayEpoch] = session
        }

        override suspend fun getAll(): List<ReadingSession> =
            saved.values.sortedWith(compareByDescending<ReadingSession> { it.dayEpoch }.thenByDescending { it.startedAt })

        override suspend fun getBetween(fromDay: Long, toDay: Long): List<ReadingSession> =
            saved.values.filter { it.dayEpoch in fromDay..toDay }.sortedBy { it.startedAt }

        override suspend fun clear() {
            saved.clear()
        }
    }

    private fun book() = Book(
        id = 1,
        title = "Книга",
        author = UIText.StringValue("Автор"),
        description = null,
        filePath = "/books/book.epub",
        coverImage = null,
        scrollIndex = 0,
        scrollOffset = 0,
        progress = 0f,
        lastOpened = null,
        categories = emptyList()
    )

    private fun inactiveScope() = CoroutineScope(Job().apply { cancel() })

    private fun wallAt(dateTime: LocalDateTime, zone: ZoneId): Long =
        dateTime.atZone(zone).toInstant().toEpochMilli()

    private suspend fun ReadingSessionTracker.readFor(
        clock: FakeClock,
        minutes: Int,
        stepMillis: Long = 60_000L
    ) {
        val steps = (minutes * 60_000L / stepMillis).toInt()
        repeat(steps) {
            clock.advance(stepMillis)
            activity(progress = 0.5f)
        }
    }

    @Test
    fun nativePdfSessionStartsFromPdfProgress() = runBlocking {
        val clock = FakeClock(
            wall = wallAt(LocalDateTime.of(2026, 12, 26, 12, 0), ZoneId.of("Europe/Moscow")),
            zone = ZoneId.of("Europe/Moscow")
        )
        val repository = FakeReadingStatisticsRepository()
        val tracker = ReadingSessionTracker(repository, clock, inactiveScope())
        val pdf = book().copy(
            filePath = "content://documents/42",
            pdfOpenMode = PdfOpenMode.NATIVE_PDF,
            progress = 0f,
            pdfProgress = 0.25f
        )

        tracker.startReader(pdf, "PDF", enabled = true)
        tracker.setForeground(true)
        clock.advance(60_000L)
        tracker.stopReader()

        val session = repository.saved.values.single()
        assertEquals(0.25f, session.startProgress, 0.0001f)
        assertEquals(0.25f, session.endProgress, 0.0001f)
    }

    @Test
    fun startReaderInBackgroundDoesNotCountTimeUntilForeground() = runBlocking {
        val clock = FakeClock(
            wall = wallAt(LocalDateTime.of(2026, 12, 26, 12, 0), ZoneId.of("Europe/Moscow")),
            zone = ZoneId.of("Europe/Moscow")
        )
        val repository = FakeReadingStatisticsRepository()
        val tracker = ReadingSessionTracker(repository, clock, inactiveScope())

        tracker.startReader(book(), "EPUB", enabled = true)
        clock.advance(60_000L)
        tracker.setForeground(true)
        tracker.readFor(clock, minutes = 1)
        tracker.stopReader()

        val session = repository.saved.values.single()
        assertEquals(60_000L, session.durationMillis)
    }

    @Test
    fun switchingActivityStartsASeparateSession() = runBlocking {
        val clock = FakeClock(
            wall = wallAt(LocalDateTime.of(2026, 12, 26, 12, 0), ZoneId.of("Europe/Moscow")),
            zone = ZoneId.of("Europe/Moscow")
        )
        val repository = FakeReadingStatisticsRepository()
        val tracker = ReadingSessionTracker(repository, clock, inactiveScope())

        tracker.startReader(book(), "EPUB", enabled = true)
        tracker.setForeground(true)
        tracker.readFor(clock, minutes = 2)

        tracker.startReader(book(), "EPUB", enabled = true, activity = ReadingActivity.LISTENING)
        tracker.readFor(clock, minutes = 3)
        tracker.stopReader()

        val byActivity = repository.saved.values.groupBy { it.activity }
        assertEquals(setOf(ReadingActivity.READING, ReadingActivity.LISTENING), byActivity.keys)
        assertEquals(120_000L, byActivity.getValue(ReadingActivity.READING).sumOf { it.durationMillis })
        assertEquals(180_000L, byActivity.getValue(ReadingActivity.LISTENING).sumOf { it.durationMillis })
        val ids = byActivity.mapValues { (_, rows) -> rows.map { it.sessionId }.distinct().single() }
        assertTrue(ids.getValue(ReadingActivity.READING) != ids.getValue(ReadingActivity.LISTENING))
    }

    @Test
    fun splitsSessionAcrossMidnightIntoTwoDays() = runBlocking {
        val zone = ZoneId.of("Europe/Moscow")
        val startWall = wallAt(LocalDateTime.of(2026, 12, 26, 23, 50), zone)
        val clock = FakeClock(wall = startWall, zone = zone)
        val repository = FakeReadingStatisticsRepository()
        val tracker = ReadingSessionTracker(repository, clock, inactiveScope())

        tracker.startReader(book(), "EPUB", enabled = true)
        tracker.setForeground(true)
        tracker.readFor(clock, minutes = 20)

        val rows = repository.saved.values.toList()
        val day0 = LocalDate.of(2026, 12, 26).toEpochDay()
        val day1 = LocalDate.of(2026, 12, 27).toEpochDay()
        assertEquals(2, rows.size)
        assertEquals(1, rows.map { it.sessionId }.distinct().size)
        assertEquals(setOf(day0, day1), rows.map { it.dayEpoch }.toSet())
        assertEquals(10 * 60_000L, rows.first { it.dayEpoch == day0 }.durationMillis)
        assertEquals(10 * 60_000L, rows.first { it.dayEpoch == day1 }.durationMillis)
        assertEquals(day1, rows.maxOf { it.dayEpoch })
        tracker.stopReader()
    }

    @Test
    fun timezoneChangeKeepsSessionZoneAndNextSessionUsesNewZone() = runBlocking {
        val moscow = ZoneId.of("Europe/Moscow")
        val berlin = ZoneId.of("Europe/Berlin")
        // 22:50 UTC = 01:50 Dec 27 in Moscow, 23:50 Dec 26 in Berlin.
        val startWall = wallAt(LocalDateTime.of(2026, 12, 26, 22, 50), ZoneId.of("UTC"))
        val clock = FakeClock(wall = startWall, zone = moscow)
        val repository = FakeReadingStatisticsRepository()
        val tracker = ReadingSessionTracker(repository, clock, inactiveScope())

        tracker.startReader(book(), "EPUB", enabled = true)
        tracker.setForeground(true)
        tracker.readFor(clock, minutes = 4)
        clock.zone = berlin
        tracker.readFor(clock, minutes = 1)

        // The session stays pinned to Moscow's local day (Dec 27) even after the zone changes.
        val firstSessionRows = repository.saved.values.toList()
        assertEquals(1, firstSessionRows.size)
        assertEquals(LocalDate.of(2026, 12, 27).toEpochDay(), firstSessionRows.single().dayEpoch)
        assertEquals(5 * 60_000L, firstSessionRows.single().durationMillis)

        tracker.stopReader()
        tracker.startReader(book(), "EPUB", enabled = true)
        tracker.setForeground(true)
        tracker.readFor(clock, minutes = 2)

        val secondSession = repository.saved.values.maxBy { it.startedAt }
        // 22:50 + 7 min = 22:57 UTC -> Berlin 23:57 Dec 26 (Moscow would still be Dec 27).
        val expectedDay = java.time.Instant.ofEpochMilli(clock.wall)
            .atZone(berlin)
            .toLocalDate()
            .toEpochDay()
        assertEquals(LocalDate.of(2026, 12, 26).toEpochDay(), expectedDay)
        assertEquals(expectedDay, secondSession.dayEpoch)
        assertEquals(2 * 60_000L, secondSession.durationMillis)
        assertEquals(2, repository.saved.keys.map { it.first }.distinct().size)
        tracker.stopReader()
    }

    @Test
    fun disabledCollectionSavesNothingUntilExplicitlyEnabled() = runBlocking {
        val clock = FakeClock(
            wall = wallAt(LocalDateTime.of(2026, 12, 26, 12, 0), ZoneId.of("Europe/Moscow")),
            zone = ZoneId.of("Europe/Moscow")
        )
        val repository = FakeReadingStatisticsRepository()
        val tracker = ReadingSessionTracker(repository, clock, inactiveScope())

        tracker.startReader(book(), "EPUB", enabled = false)
        tracker.setForeground(true)
        tracker.readFor(clock, minutes = 5)
        assertTrue(repository.saved.isEmpty())

        tracker.setEnabled(true)
        tracker.readFor(clock, minutes = 2)
        val savedWhileEnabled = repository.saved.values.sumOf { it.durationMillis }
        assertEquals(2 * 60_000L, savedWhileEnabled)

        tracker.setEnabled(false)
        tracker.readFor(clock, minutes = 5)
        assertEquals(savedWhileEnabled, repository.saved.values.sumOf { it.durationMillis })
        tracker.stopReader()
    }

    @Test
    fun idleGapOnlyCountsUpToOneMinuteAndStopsSession() = runBlocking {
        val clock = FakeClock(
            wall = wallAt(LocalDateTime.of(2026, 12, 26, 12, 0), ZoneId.of("Europe/Moscow")),
            zone = ZoneId.of("Europe/Moscow")
        )
        val repository = FakeReadingStatisticsRepository()
        val tracker = ReadingSessionTracker(repository, clock, inactiveScope())

        tracker.startReader(book(), "EPUB", enabled = true)
        tracker.setForeground(true)
        clock.advance(200_000L) // 3m20s with no activity
        tracker.activity(progress = 0.3f)
        tracker.stopReader()

        assertEquals(120_000L, repository.saved.values.sumOf { it.durationMillis })
    }
}

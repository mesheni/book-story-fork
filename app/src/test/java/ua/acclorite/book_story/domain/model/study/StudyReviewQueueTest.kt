package ua.acclorite.book_story.domain.model.study

import org.junit.Assert.assertEquals
import org.junit.Test

class StudyReviewQueueTest {
    private val a = StudyCard(id = 1, front = "A")
    private val b = StudyCard(id = 2, front = "B")
    private val c = StudyCard(id = 3, front = "C")

    @Test
    fun againMovesCardToTheEndInsteadOfSkippingIt() {
        val queue = listOf(a, b, c)
        assertEquals(listOf(b, c, a), reviewQueueAfter(queue, a, known = false))
    }

    @Test
    fun knownRemovesCurrentCard() {
        val queue = listOf(a, b, c)
        assertEquals(listOf(b, c), reviewQueueAfter(queue, a, known = true))
    }

    @Test
    fun againOnSingleRemainingCardKeepsItForRepeat() {
        val queue = listOf(a)
        assertEquals(listOf(a), reviewQueueAfter(queue, a, known = false))
        assertEquals(emptyList<StudyCard>(), reviewQueueAfter(queue, a, known = true))
    }
}

package ua.acclorite.book_story.domain.use_case.study

import org.junit.Assert.assertTrue
import org.junit.Test
import ua.acclorite.book_story.domain.model.study.StudyCard
import ua.acclorite.book_story.domain.model.study.StudyCardKind

class ExportAnkiCardsUseCaseTest {
    @Test
    fun rendersAnkiHeaderEscapesHtmlAndFormatsTags() {
        val cards = listOf(
            StudyCard(
                id = 1,
                kind = StudyCardKind.DICTIONARY,
                bookId = 5,
                front = "Слово <b>",
                back = "Определение & смысл\nвторая строка",
                context = "Контекст\tс цитатой",
                tags = listOf("Мой тег", "важное")
            )
        )

        val output = ExportAnkiCardsUseCase()(cards, mapOf(5 to "Книга"))

        val lines = output.lines()
        assertTrue(lines[0] == "#separator:tab")
        assertTrue(lines.contains("#html:true"))
        assertTrue(lines.contains("#columns:Front\tBack\tTags"))
        val row = lines.last { it.isNotBlank() && !it.startsWith("#") }
        val columns = row.split('\t')
        assertTrue(columns.size == 3)
        assertTrue(columns[0] == "Слово &lt;b&gt;")
        assertTrue(columns[1].contains("Определение &amp; смысл<br>вторая строка"))
        assertTrue(columns[1].contains("<i>Контекст с цитатой</i>"))
        assertTrue(columns[1].contains("<small>Книга</small>"))
        assertTrue(columns[2].contains("book-story"))
        assertTrue(columns[2].contains("dictionary"))
        assertTrue(columns[2].contains("Мой_тег"))
    }
}

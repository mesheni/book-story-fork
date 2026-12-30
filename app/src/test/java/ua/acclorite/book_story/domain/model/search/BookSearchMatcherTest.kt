/*
 * Book's Story — free and open-source Material You eBook reader.
 * Copyright (C) 2024-2026 Acclorite
 * SPDX-License-Identifier: GPL-3.0-only
 */

package ua.acclorite.book_story.domain.model.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookSearchMatcherTest {
    private val crimeTitle = "Преступление и наказание"
    private val crimeAuthor = "Фёдор Михайлович Достоевский"

    @Test
    fun normalizesCyrillicCaseYoAndWhitespace() {
        assertEquals("достоевский", normalizeSearchText("  ДОСТОЕВСКИЙ  "))
        assertEquals("федор", normalizeSearchText("Фёдор"))
        assertEquals("федор", normalizeSearchText("Фе\u0308дор"))
        assertEquals("война и мир", normalizeSearchText("Война  \t и\u00A0мир"))
        assertEquals("book", normalizeSearchText("BOOK"))
    }

    @Test
    fun findsBookByAuthorInAnyCase() {
        assertTrue(matchesBookSearch("достоевский", crimeTitle, crimeAuthor))
        assertTrue(matchesBookSearch("ДОСТОЕВСКИЙ", crimeTitle, crimeAuthor))
        assertTrue(matchesBookSearch("Достоевский", crimeTitle, crimeAuthor))
    }

    @Test
    fun matchesAllQueryTokensAcrossAuthorAndTitleInAnyOrder() {
        assertTrue(matchesBookSearch("достоевский преступление", crimeTitle, crimeAuthor))
        assertTrue(matchesBookSearch("преступление достоевский", crimeTitle, crimeAuthor))
        assertTrue(matchesBookSearch("наказание федор", crimeTitle, crimeAuthor))
        assertTrue(matchesBookSearch("федор", crimeTitle, crimeAuthor))
        assertFalse(matchesBookSearch("толстой", crimeTitle, crimeAuthor))
        assertFalse(matchesBookSearch("достоевский война", crimeTitle, crimeAuthor))
    }

    @Test
    fun missingAuthorMatchesTitleOnly() {
        assertTrue(matchesBookSearch("записки", "Записки охотника", ""))
        assertTrue(matchesBookSearch("записки", "Записки охотника", null))
        assertTrue(matchesBookSearch("записки", "Записки охотника", "  "))
        assertFalse(matchesBookSearch("неизвестный", "Записки охотника", ""))
    }

    @Test
    fun treatsLikeWildcardsLiterally() {
        assertTrue(matchesBookSearch("100%", "100% любви", "Автор"))
        assertTrue(matchesBookSearch("a_b", "a_b", "Автор"))
        assertFalse(matchesBookSearch("%", "Книга без процента", "Автор"))
        assertFalse(matchesBookSearch("_", "Книга без подчеркивания", "Автор"))
    }

    @Test
    fun preservesMeaningfulSymbolsInTitleQueries() {
        val titles = listOf("C++ Primer", "C# in Depth", "Crime", "100% Kotlin", "100 Recipes")
        for ((query, expected) in listOf("«C++»," to "C++ Primer", "C#" to "C# in Depth", "100%" to "100% Kotlin")) {
            assertEquals(query, listOf(expected), titles.filter { matchesBookSearch(query, it, null) })
        }
    }

    @Test
    fun queryWithMeaningfulSymbolsDoesNotCollapseToPrefix() {
        val cpp = "C++ Primer"
        val csharp = "C# in Depth"
        val percent = "100% Kotlin"
        val recipes = "100 Recipes"
        assertTrue(matchesBookSearch("C++", cpp, null))
        assertFalse(matchesBookSearch("C++", csharp, null))
        assertTrue(matchesBookSearch("C#", csharp, null))
        assertFalse(matchesBookSearch("C#", cpp, null))
        assertTrue(matchesBookSearch("100%", percent, null))
        assertFalse(matchesBookSearch("100%", recipes, null))
    }

    @Test
    fun ignoresSurroundingPunctuationInQueryTokens() {
        assertTrue(matchesBookSearch("достоевский,", crimeTitle, crimeAuthor))
        assertTrue(matchesBookSearch("«Преступление»", crimeTitle, crimeAuthor))
        assertTrue(matchesBookSearch("\"наказание\"", crimeTitle, crimeAuthor))
        assertTrue(matchesBookSearch("достоевский! преступление?", crimeTitle, crimeAuthor))
        // Tokens with no letters/digits stay literal.
        assertTrue(matchesBookSearch("%", "100% любви", "Автор"))
        assertFalse(matchesBookSearch("—", "Книга без тире", "Автор"))
    }

    @Test
    fun blankQueryMatchesEverything() {
        assertTrue(matchesBookSearch("", crimeTitle, crimeAuthor))
        assertTrue(matchesBookSearch("   ", crimeTitle, crimeAuthor))
        assertTrue(matchesBookSearch("\u00A0\t", crimeTitle, null))
    }

    @Test
    fun matchesYoAndEInBothDirections() {
        assertTrue(matchesBookSearch("ежик", "Ёжик в тумане", "Автор"))
        assertTrue(matchesBookSearch("ёжик", "Ежик в тумане", "Автор"))
        assertTrue(matchesBookSearch("федор достоевский", "Идиот", "Фёдор Достоевский"))
    }

    @Test
    fun doesNotMatchEmptyAuthorAgainstTokens() {
        assertFalse(matchesBookSearch("автор", "Книга", ""))
        assertTrue(matchesBookSearch("книга", "Книга", ""))
    }
}

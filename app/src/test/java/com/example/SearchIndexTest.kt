package com.example

import com.example.domain.search.SearchFold
import com.example.domain.search.SearchIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchIndexTest {
    private data class Doc(val title: String, val artist: String, val work: String? = null)

    private val docs = listOf(
        Doc("[Ado] Bad Apple cover", "Ado Fan"),
        Doc("Été indien", "Joe Dassin"),
        Doc("キミオモウ", "stb , NEA & 一光"),
        Doc("Unravel", "TK from Ling tosite sigure", "Tokyo Ghoul"),
        Doc("Tout ce que je sais", "Zaho"),
        Doc("Gurenge", "LiSA", "Demon Slayer")
    )
    private val index = SearchIndex.build(docs) {
        listOf(it.title to 100, it.artist to 95, it.work to 95)
    }

    private fun titles(q: String) = index.search(q).map { it.item.title }

    @Test fun foldKeepsCjkAndDropsLatinAccents() {
        assertEquals("ete indien", SearchFold.fold("Été  indien!"))
        assertEquals("キミオモウ", SearchFold.fold("キミオモウ"))
        assertEquals("abc 123", SearchFold.fold("ＡＢＣ　１２３"))
    }

    @Test fun accentInsensitive() = assertEquals(listOf("Été indien"), titles("ete"))

    @Test fun japaneseIsSearchable() = assertEquals(listOf("キミオモウ"), titles("キミオ"))

    @Test fun multiWordAcrossFields() = assertTrue(titles("ado bad apple").contains("[Ado] Bad Apple cover"))

    @Test fun typoToleranceOnLongerWords() {
        assertTrue(titles("unravle").contains("Unravel"))
        assertTrue(titles("gurenje").contains("Gurenge"))
    }

    @Test fun noFuzzyOnShortWordsAndNoNoise() {
        assertTrue(titles("zzzz").isEmpty())
        assertTrue(titles("ab").isEmpty())
    }

    @Test fun rankingPrefersExactThenPrefix() {
        val idx = SearchIndex.build(listOf("Apple pie", "Bad Apple", "Apple")) { listOf(it to 100) }
        assertEquals(listOf("Apple", "Apple pie", "Bad Apple"), idx.search("apple").map { it.item })
    }

    @Test fun filterKeepsOriginalOrderAndBlankReturnsAll() {
        assertEquals(docs, index.filterKeepOrder("   "))
        val kept = index.filterKeepOrder("a")
        assertEquals(kept, docs.filter { kept.contains(it) })
    }
}

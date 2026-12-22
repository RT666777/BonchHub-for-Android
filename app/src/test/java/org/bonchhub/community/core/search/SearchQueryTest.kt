package org.bonchhub.community.core.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchQueryTest {
    private fun search(query: String, vararg rows: String): List<String> =
        rows.toList().filterBySearch(SearchQuery.of(query), ranked = true) { listOf(it) }

    @Test
    fun `spaces, hyphens and case do not separate a group from its name`() {
        for (query in listOf("икпи 21", "ИКПИ21", "икпи-21", "Икпи - 21", "икпи.21")) {
            assertEquals(query, listOf("ИКПИ-21"), search(query, "ИКПИ-21", "ИСТ-21"))
        }
    }

    @Test
    fun `ё is е`() {
        assertEquals(listOf("Ковалёва Анна"), search("ковалева", "Ковалёва Анна", "Белова Анна"))
        assertEquals(listOf("Семенов Пётр"), search("семёнов", "Семенов Пётр"))
    }

    @Test
    fun `the words of a query are a set, not a phrase`() {
        assertEquals(
            listOf("Иванова Анна Сергеевна"),
            search("анна иванова", "Иванова Анна Сергеевна", "Иванова Мария Петровна"),
        )
    }

    @Test
    fun `latin letters drawn like cyrillic ones are the cyrillic ones`() {
        assertEquals(listOf("РТ-31"), search("PT-31", "РТ-31", "ИСТ-31"))
    }

    @Test
    fun `a query typed on the wrong layout is read on the other one`() {
        assertEquals(listOf("ИКПИ-21"), search("brgb-21", "ИКПИ-21", "ИСТ-21"))
        assertEquals(listOf("Математика"), search("vfntvfnbrf", "Математика", "Физика"))
    }

    @Test
    fun `the other layout is tried only when the query as typed found nothing`() {
        assertEquals(listOf("Java"), search("java", "Java", "офмф"))
    }

    @Test
    fun `one slip in a long word is forgiven, but only on an empty page`() {
        assertEquals(listOf("Иванова Анна"), search("Иваннова", "Иванова Анна", "Петрова Анна"))
        assertEquals(listOf("Математика"), search("матиматика", "Математика", "Физика"))
        assertEquals(listOf("Иванова"), search("иванова", "Иванова", "Иванове"))
    }

    @Test
    fun `a short word is not forgiven a slip — it would be another group`() {
        assertEquals(emptyList<String>(), search("иск", "ИСТ-21", "ИКТ-21"))
    }

    @Test
    fun `the closest match comes first`() {
        assertEquals(
            listOf("ИСТ-21", "ИСТ-211", "ПИ-ИСТ-21"),
            search("ист 21", "ПИ-ИСТ-21", "ИСТ-211", "ИСТ-21"),
        )
    }

    @Test
    fun `unranked keeps the list's own order`() {
        val rows = listOf("ИСТ-211", "ИСТ-21")
        assertEquals(rows, rows.filterBySearch(SearchQuery.of("ист-21")) { listOf(it) })
    }

    @Test
    fun `an empty or punctuation-only query keeps everything`() {
        val rows = listOf("a", "b")
        assertEquals(rows, rows.filterBySearch(SearchQuery.of("   ")) { listOf(it) })
        assertEquals(rows, rows.filterBySearch(SearchQuery.of(" - ")) { listOf(it) })
        assertTrue(SearchQuery.of("").matches("anything"))
    }

    @Test
    fun `a null field matches nothing and breaks nothing`() {
        assertFalse(SearchQuery.of("лаба").matches(null, "Физика"))
        assertTrue(SearchQuery.of("б1 о 05").matches("Математика", "Б1.О.05"))
    }
}

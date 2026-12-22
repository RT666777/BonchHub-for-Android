package org.bonchhub.community.feature.search

import org.bonchhub.community.feature.search.domain.FoldedText
import org.bonchhub.community.feature.search.domain.KeyboardLayout
import org.bonchhub.community.feature.search.domain.LocalSearchCatalog
import org.bonchhub.community.feature.search.domain.SearchRange
import org.bonchhub.community.feature.search.domain.SearchResponse
import org.bonchhub.community.feature.search.domain.SearchText
import org.bonchhub.community.feature.search.domain.normalizedSearchQuery
import org.bonchhub.community.feature.search.ui.searchReachability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LocalSearchCatalogTest {
    private val catalog = LocalSearchCatalog.parse(File("src/main/assets/search/catalog.json").readText())
    private val signedIn = searchReachability(isSignedIn = true)
    private val signedOut = searchReachability(isSignedIn = false)

    private fun SearchResponse.first() = topHit ?: sections.firstOrNull()?.items?.firstOrNull()

    private fun first(query: String) = catalog.search(query, signedIn).first()?.title

    @Test
    fun `the server's golden queries find the same first row offline`() {
        val golden = mapOf(
            "уведомления" to "Уведомления",
            "уведомлений" to "Настройки уведомлений",
            "как отключить уведомления" to "Уведомления",
            "лк" to "Личный кабинет",
            "иконка" to "Иконка приложения",
            "скрыть профиль" to "Публичный профиль",
            "календарь" to "Пары в Календаре",
            "выйти" to "Выйти",
            "зачетка" to "Зачётка",
            "ghjabkm" to "Профиль",
            "rfktylfhm" to "Пары в Календаре",
            "сменить группу" to "Сменить группу",
            "новая задача" to "Новая задача",
            "преподы" to "Преподаватели",
        )
        val wrong = golden.filter { (query, expected) -> first(query) != expected }
            .map { (query, expected) -> "$query → ${first(query)} (expected $expected)" }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test
    fun `where the phone ranks a neighbour first, the server's answer is still near the top`() {
        val near = mapOf(
            "пуши" to "Настройки уведомлений",
            "push" to "Настройки уведомлений",
            "дз" to "Группа",
            "домашка" to "Группа",
        )
        val far = near.filter { (query, expected) ->
            val answer = catalog.search(query, signedIn)
            val titles = (listOfNotNull(answer.topHit) + answer.sections.flatMap { it.items }).take(3).map { it.title }
            expected !in titles
        }
        assertTrue(far.toString(), far.isEmpty())
    }

    @Test
    fun `what this build has no screen for is not found at all`() {
        val titles = { query: String ->
            catalog.search(query, signedIn).let { r -> listOfNotNull(r.topHit) + r.sections.flatMap { it.items } }.map { it.title }
        }
        assertFalse("Анимации" in titles("анимации"))
        assertTrue("Друзья" in titles("друзья"))
        assertFalse("Старосты" in titles("старосты"))
    }

    @Test
    fun `the cabinet's sections are found by the words students use`() {
        val expected = mapOf(
            "wifi" to "Wi-Fi",
            "кодовое слово" to "Wi-Fi",
            "элективы" to "Дисциплины по выбору",
            "анкета" to "Преподаватель глазами студентов",
            "заказать справку" to "Справки",
        )
        val wrong = expected.filter { (query, title) -> first(query) != title }
        assertTrue(wrong.toString(), wrong.isEmpty())
    }

    @Test
    fun `signed out a personal page is shown locked and never as the top hit`() {
        val answer = catalog.search("зачетка", signedOut)
        assertNull(answer.topHit)
        val row = answer.sections.first().items.first()
        assertEquals("Зачётка", row.title)
        assertTrue(row.isLocked)
        assertFalse("signed in it opens", catalog.search("зачетка", signedIn).first()!!.isLocked)
    }

    @Test
    fun `one letter matches only the start of a title`() {
        val answer = catalog.search("з", signedIn)
        val titles = listOfNotNull(answer.topHit) + answer.sections.flatMap { it.items }
        assertTrue(titles.isNotEmpty())
        assertTrue(titles.joinToString { it.title }, titles.all { item -> SearchText.words(item.title).any { it.startsWith("з") } })
    }

    @Test
    fun `a pasted address of ours is offered as a link, a foreign one is not`() {
        val ours = catalog.search("bonchhub://menu/tasks", signedIn)
        assertNotNull(ours.sections.flatMap { it.items }.firstOrNull { it.link == "bonchhub://menu/tasks" && it.kind == "link" })
        val nowhere = catalog.search("bonchhub://menu/nowhere", signedIn)
        assertNull(nowhere.sections.flatMap { it.items }.firstOrNull { it.kind == "link" })
    }

    @Test
    fun `nonsense finds nothing`() {
        assertTrue(catalog.search("аа", signedIn).isEmpty)
    }

    @Test
    fun `the bold covers exactly the letters typed, through ё and around an emoji`() {
        assertEquals(listOf(SearchRange(0, 3)), FoldedText("Зачётка").highlights(listOf("зач")))
        assertEquals(listOf(SearchRange(0, 5)), FoldedText("Зачётка").highlights(listOf("зачет")))
        val withEmoji = "😀 Уведомления"
        assertEquals("уве", withEmoji.substring(3, 6).lowercase())
        assertEquals(listOf(SearchRange(3, 6)), FoldedText(withEmoji).highlights(listOf("уве")))
        assertEquals(listOf("мой"), FoldedText("мой").words.map { it.text })
    }

    @Test
    fun `the wrong layout is read back both ways, and the query is normalised as the server does`() {
        assertEquals("профиль", KeyboardLayout.switched("ghjabkm"))
        assertEquals("hello", KeyboardLayout.switched("руддщ"))
        assertEquals("как отключить", normalizedSearchQuery("  как   отключить "))
    }
}

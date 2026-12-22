package org.bonchhub.community.feature.search

import org.bonchhub.community.feature.search.data.searchResponseOf
import org.bonchhub.community.feature.search.domain.SearchKind
import org.bonchhub.community.feature.search.domain.SearchRange
import org.bonchhub.community.feature.search.domain.SearchSectionId
import org.bonchhub.community.testing.wireFixture
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchWireTest {
    private fun response(name: String) = searchResponseOf(Json.parseToJsonElement(wireFixture("search/$name.json")).jsonObject)

    @Test
    fun `a task is the top hit and a message keeps its snippet, its highlight and its time`() {
        val answer = response("search_data")
        val top = answer.topHit!!
        assertEquals(SearchKind.TASK, top.kind)
        assertEquals("bonchhub://tasks/17", top.link)
        assertEquals(listOf(SearchRange(0, 5)), top.titleHighlights)

        val message = answer.sections.single { it.id == SearchSectionId.MESSAGES }.items.single()
        assertEquals("Анна Матвеева", message.title)
        assertEquals("Вы", message.subtitle)
        assertEquals("давай завтра разберём матан у 401", message.snippet!!.text)
        assertEquals("матан", message.snippet!!.text.substring(22, 27))
        assertEquals(listOf(SearchRange(22, 27)), message.snippet!!.highlights)
        assertEquals("2026-11-26T18:05:00Z", message.sentAt)
    }

    @Test
    fun `people and teachers carry the fields their rows open by`() {
        val answer = response("search_people")
        val people = answer.sections.single { it.id == SearchSectionId.PEOPLE }
        val nameless = people.items.first { it.kind == SearchKind.PERSON }
        assertNull("a person with no username has no link", nameless.link)
        assertEquals("u-nouser", nameless.userId)
        val chat = people.items.first { it.kind == SearchKind.CHAT }
        assertEquals("anna_m", chat.username)
        assertEquals("bonchhub://messages/chat/42?peer=u-anna", chat.link)
        val teacher = answer.sections.single { it.id == SearchSectionId.TEACHERS }.items.single()
        assertEquals(301, teacher.teacherId)
        assertEquals("доцент", teacher.subtitle)
    }

    @Test
    fun `a correction and a locked section are read`() {
        val layout = response("search_layout")
        assertEquals("профиль", layout.correction!!.text)
        assertEquals("layout", layout.correction!!.kind)

        val locked = response("search_locked")
        assertNull(locked.topHit)
        assertEquals("university_account", locked.sections.first().items.first().locked)
    }

    @Test
    fun `a row the reader cannot use costs that row, not the section`() {
        val json = Json.parseToJsonElement(
            """
            {"query":"x","sections":[
              {"id":"settings","title":"Настройки и разделы","total":3,"hasMore":false,"items":[
                {"id":"a","kind":"section","title":"Первый","titleHighlights":[[0,2],[5,1],"x",[1]]},
                {"id":"b","kind":"section"},
                "not a row",
                {"id":7,"kind":"brand_new_kind","title":"Новое","teacherId":"12"}
              ]},
              {"id":"unknown_section","title":"?","items":[{"id":"c","kind":"section","title":"C"}]},
              {"id":"people","title":"Люди","items":[]}
            ],"partial":["messages","nonsense"]}
            """,
        ) as JsonObject
        val answer = searchResponseOf(json)
        val section = answer.sections.single()
        assertEquals(listOf("a", "7"), section.items.map { it.id })
        assertEquals("only well-formed ranges survive", listOf(SearchRange(0, 2)), section.items[0].titleHighlights)
        assertEquals("brand_new_kind", section.items[1].kind)
        assertEquals("a number written as a string is still a number", 12, section.items[1].teacherId)
        assertEquals(listOf(SearchSectionId.MESSAGES), answer.partial)
        assertTrue(answer.correction == null && answer.topHit == null)
    }
}

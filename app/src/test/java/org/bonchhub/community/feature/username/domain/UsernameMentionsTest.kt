package org.bonchhub.community.feature.username.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UsernameMentionsTest {
    @Test
    fun `a mention is found with its at, which is what gets pressed`() {
        val text = "спроси у @artem_v про лабу"
        val mention = usernameMentions(text).single()

        assertEquals("artem_v", mention.username)
        assertEquals("@artem_v", text.substring(mention.range))
    }

    @Test
    fun `what cannot be taken as a name is not a link either`() {
        assertTrue(usernameMentions("сдали в @2025 году").isEmpty())
        assertTrue(usernameMentions("привет @ab").isEmpty())
        assertTrue(usernameMentions("@_artem").isEmpty())
    }

    @Test
    fun `an over-long run is not cut down to a name that exists`() {
        assertTrue(usernameMentions("@" + "a".repeat(40)).isEmpty())
    }

    @Test
    fun `the tail of an address is not a mention`() {
        assertTrue(usernameMentions("напишите на ivan@artem_v.ru").isEmpty())
        assertTrue(usernameMentions("@@artem").isEmpty())
    }

    @Test
    fun `several mentions come back in the order they appear`() {
        val mentions = usernameMentions("@anna и @boris_k, зайдите")
        assertEquals(listOf("anna", "boris_k"), mentions.map { it.username })
    }

    @Test
    fun `a mention ends where the name does`() {
        val text = "@artem, привет"
        assertEquals("@artem", text.substring(usernameMentions(text).single().range))
    }

    @Test
    fun `a mention at the very start counts`() {
        assertEquals("artem", usernameMentions("@artem привет").single().username)
    }

    @Test
    fun `text with no at costs nothing and finds nothing`() {
        assertTrue(usernameMentions("обычное сообщение без упоминаний").isEmpty())
    }
}

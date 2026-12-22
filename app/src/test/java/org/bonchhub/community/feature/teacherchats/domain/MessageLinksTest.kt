package org.bonchhub.community.feature.teacherchats.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MessageLinksTest {
    @Test
    fun `an address at the end of a sentence leaves the full stop behind`() {
        assertEquals(
            listOf("https://forms.yandex.ru/u/123"),
            webLinksIn("Заполните анкету по ссылке https://forms.yandex.ru/u/123."),
        )
    }

    @Test
    fun `a bracket belongs to the address only when the address opened one`() {
        assertEquals(
            listOf("https://ru.wikipedia.org/wiki/Граф_(математика)"),
            webLinksIn("см. https://ru.wikipedia.org/wiki/Граф_(математика)"),
        )
        assertEquals(
            listOf("https://sut.ru/doc"),
            webLinksIn("(методичка: https://sut.ru/doc)"),
        )
    }

    @Test
    fun `quotes and line breaks end an address`() {
        assertEquals(
            listOf("http://lk.sut.ru/a", "https://disk.yandex.ru/d/x"),
            webLinksIn("«http://lk.sut.ru/a»\nhttps://disk.yandex.ru/d/x"),
        )
    }

    @Test
    fun `each address once, in the order written`() {
        assertEquals(
            listOf("https://a.ru", "https://b.ru"),
            webLinksIn("https://a.ru и https://b.ru, ещё раз https://a.ru"),
        )
    }

    @Test
    fun `mail and bare schemes are not web links`() {
        assertEquals(emptyList<String>(), webLinksIn("пишите на mailto:ivanov@sut.ru или https://"))
    }

    @Test
    fun `a letter that is only the address needs no second copy item`() {
        assertNull(linkCopyFor("  https://sut.ru/schedule  "))
        assertNull(linkCopyFor("Без ссылок"))
    }

    @Test
    fun `one address in a sentence is offered alone, several are offered together`() {
        assertEquals(LinkCopy.One("https://sut.ru"), linkCopyFor("Расписание: https://sut.ru"))
        val several = linkCopyFor("https://a.ru и https://b.ru") as LinkCopy.Several
        assertEquals("https://a.ru\nhttps://b.ru", several.joined)
    }
}

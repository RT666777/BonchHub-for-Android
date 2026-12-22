package org.bonchhub.community.feature.teacherchats.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LkMessageTextTest {
    @Test
    fun `a captioned link keeps its address, which the plain text had lost`() {
        val text = lkMessageTextOf(
            markdown = "Прикладываю табличку, кто что сдал.\n[Актуальный список сданных работ](<https://docs.google.com/x?a=1&b=2>)",
            plain = "Прикладываю табличку, кто что сдал.\nАктуальный список сданных работ",
        )
        assertEquals(
            listOf(LkMessageText.Link("https://docs.google.com/x?a=1&b=2", "Актуальный список сданных работ")),
            text.links,
        )
        assertEquals("Прикладываю табличку, кто что сдал.\nАктуальный список сданных работ", text.plainText)
    }

    @Test
    fun `bold and italic are read, and an adjacent change of style is a close then an open`() {
        val text = lkMessageTextOf("Задача: **Сделать блок-схему***choice /c*", plain = "")
        assertEquals(
            listOf(
                LkMessageText.Run("Задача: "),
                LkMessageText.Run("Сделать блок-схему", isBold = true),
                LkMessageText.Run("choice /c", isItalic = true),
            ),
            text.runs,
        )
    }

    @Test
    fun `escaped punctuation is literal and a star in the text stays a star`() {
        val text = lkMessageTextOf("""5 \* 3 \[не ссылка\] a\_b""", plain = "")
        assertEquals("5 * 3 [не ссылка] a_b", text.plainText)
        assertTrue(text.links.isEmpty())
    }

    @Test
    fun `a bold caption inside a link is one link with a bold run`() {
        val text = lkMessageTextOf("[**Диск** с лабами](<https://disk.yandex.ru/d/1>)", plain = "")
        assertEquals(1, text.links.size)
        assertEquals("Диск с лабами", text.links.single().label)
        assertEquals(LkMessageText.Run("Диск", isBold = true, link = "https://disk.yandex.ru/d/1"), text.runs.first())
    }

    @Test
    fun `bare addresses become links, and a caption that is the address names the site`() {
        val text = lkMessageTextOf(
            markdown = "Тест https://forms.gle/GEPp. И [https://cloud.example.org/s/1](<https://cloud.example.org/s/1>)",
            plain = "",
        )
        assertEquals(listOf("https://forms.gle/GEPp", "https://cloud.example.org/s/1"), text.links.map { it.url })
        assertEquals(listOf("forms.gle", "cloud.example.org"), text.links.map { it.title })
    }

    @Test
    fun `a script link stays its caption, as words`() {
        val text = lkMessageTextOf("[нажми](<javascript:alert(1)>) тут", plain = "")
        assertTrue(text.links.isEmpty())
        assertEquals("нажми тут", text.plainText)
    }

    @Test
    fun `without markdown the plain text stands, its addresses still found`() {
        val text = lkMessageTextOf(markdown = null, plain = "  Ссылка: https://example.org/a  ")
        assertEquals("Ссылка: https://example.org/a", text.plainText)
        assertEquals("example.org", text.links.single().title)
    }

    @Test
    fun `markdown the serializer would not write falls back to the plain text`() {
        assertNull(parseInlineMarkdown("[подпись](без скобок)"))
        assertEquals("подпись", lkMessageTextOf("[подпись](без скобок)", plain = "подпись").plainText)
    }

    @Test
    fun `a dash is nothing said, in either form`() {
        assertTrue(lkMessageTextOf("\\-", plain = "-").isEmpty)
    }

    @Test
    fun `one address repeated is one link`() {
        val text = lkMessageTextOf("https://a.org/x и снова https://a.org/x", plain = "")
        assertEquals(1, text.links.size)
    }
}

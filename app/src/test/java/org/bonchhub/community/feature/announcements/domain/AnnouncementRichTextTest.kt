package org.bonchhub.community.feature.announcements.domain

import org.bonchhub.community.feature.announcements.domain.AnnouncementBlock.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnouncementRichTextTest {
    @Test
    fun `text without markup is one paragraph, read as it always was`() {
        val parsed = AnnouncementRichText.parse("Завтра столовая не работает.")

        assertEquals(listOf(Kind.PARAGRAPH), parsed.blocks.map { it.kind })
        assertEquals("Завтра столовая не работает.", parsed.blocks.single().text.text)
        assertTrue(parsed.blocks.single().text.spans.isEmpty())
    }

    @Test
    fun `nothing, blanks and null are no body at all`() {
        assertTrue(AnnouncementRichText.parse(null).isEmpty)
        assertTrue(AnnouncementRichText.parse("").isEmpty)
        assertTrue(AnnouncementRichText.parse(" \n\n \r\n").isEmpty)
    }

    @Test
    fun `headings need their space, so a hashtag stays text`() {
        val parsed = AnnouncementRichText.parse("# Заголовок\n## Подзаголовок\n#хэштег")

        assertEquals(listOf(Kind.HEADING, Kind.SUBHEADING, Kind.PARAGRAPH), parsed.blocks.map { it.kind })
        assertEquals(listOf("Заголовок", "Подзаголовок", "#хэштег"), parsed.blocks.map { it.text.text })
    }

    @Test
    fun `a blank line separates paragraphs and a single break is kept inside one`() {
        val parsed = AnnouncementRichText.parse("первая\r\nвторая\n\n\nтретья")

        assertEquals(listOf("первая\nвторая", "третья"), parsed.blocks.map { it.text.text })
    }

    @Test
    fun `emphasis and links are styled ranges of the plain text`() {
        val line = parseInline("Это **важно**, *очень* и ~~нет~~ — [сайт](https://sut.ru) и `код`")

        assertEquals("Это важно, очень и нет — сайт и код", line.text)
        assertEquals(
            listOf(
                "важно" to InlineStyle.Bold,
                "очень" to InlineStyle.Italic,
                "нет" to InlineStyle.Strikethrough,
                "сайт" to InlineStyle.Link("https://sut.ru"),
                "код" to InlineStyle.Code,
            ),
            line.spans.map { line.text.substring(it.start, it.end) to it.style },
        )
    }

    @Test
    fun `bold inside italics is bold, not two broken italics`() {
        val line = parseInline("*a **b** c*")

        assertEquals("a b c", line.text)
        assertEquals(
            setOf("b" to InlineStyle.Bold, "a b c" to InlineStyle.Italic),
            line.spans.map { line.text.substring(it.start, it.end) to it.style }.toSet(),
        )
    }

    @Test
    fun `a link's label may carry emphasis`() {
        val line = parseInline("[**жирная** ссылка](bonchhub://schedule)")

        assertEquals("жирная ссылка", line.text)
        assertEquals(
            setOf("жирная" to InlineStyle.Bold, "жирная ссылка" to InlineStyle.Link("bonchhub://schedule")),
            line.spans.map { line.text.substring(it.start, it.end) to it.style }.toSet(),
        )
    }

    @Test
    fun `what does not close is left as the characters it was`() {
        assertEquals("[битая ссылка](", parseInline("[битая ссылка](").text)
        assertEquals("**не закрыто", parseInline("**не закрыто").text)
        assertEquals("2 * 3 = 6", parseInline("2 * 3 = 6").text)
        assertEquals("[текст]", parseInline("[текст]").text)
        assertTrue(parseInline("[битая ссылка](").spans.isEmpty())
    }

    @Test
    fun `an underscore inside a word is a name, not italics`() {
        val line = parseInline("поле snake_case_name и _курсив_")

        assertEquals("поле snake_case_name и курсив", line.text)
        assertEquals(listOf("курсив"), line.spans.map { line.text.substring(it.start, it.end) })
    }

    @Test
    fun `a backslash takes the markup out of a character`() {
        assertEquals("*не курсив*", parseInline("\\*не курсив\\*").text)
    }

    @Test
    fun `emphasis never runs from one line into the next`() {
        val parsed = AnnouncementRichText.parse("**начало\nконец**")

        assertEquals("**начало\nконец**", parsed.blocks.single().text.text)
    }

    @Test
    fun `spans keep their place after the line break of a paragraph`() {
        val text = AnnouncementRichText.parse("первая\nвторая **жирная**").blocks.single().text

        val bold = text.spans.single()
        assertEquals("жирная", text.text.substring(bold.start, bold.end))
    }

    @Test
    fun `a mention is a link to the person, except inside a link that already leads somewhere`() {
        val line = parseInline("Пишите @bonchhub или [@team](https://t.me/bonch)")

        assertEquals(
            listOf(
                "@bonchhub" to InlineStyle.Mention("bonchhub"),
                "@team" to InlineStyle.Link("https://t.me/bonch"),
            ),
            line.spans
                .sortedBy { it.start }
                .map { line.text.substring(it.start, it.end) to it.style },
        )
    }

    @Test
    fun `the tail of an address is not a mention`() {
        assertTrue(parseInline("почта ivan@sut.ru").spans.isEmpty())
    }
}

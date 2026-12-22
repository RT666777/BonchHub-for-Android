package org.bonchhub.community.feature.announcements.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.feature.username.domain.usernameMentions

@Immutable
data class AnnouncementRichText(val blocks: List<AnnouncementBlock>) {
    val isEmpty: Boolean get() = blocks.isEmpty()

    companion object {
        val Empty = AnnouncementRichText(emptyList())

        fun parse(markup: String?): AnnouncementRichText {
            val source = markup.orEmpty().replace("\r\n", "\n").replace('\r', '\n')
            val blocks = mutableListOf<AnnouncementBlock>()
            val paragraph = mutableListOf<String>()

            fun flushParagraph() {
                if (paragraph.isEmpty()) return
                val text = joinLines(paragraph)
                paragraph.clear()
                if (text.text.isNotEmpty()) blocks += AnnouncementBlock(AnnouncementBlock.Kind.PARAGRAPH, text)
            }

            for (line in source.split('\n')) {
                val heading = headingOf(line)
                when {
                    heading != null -> {
                        flushParagraph()
                        val text = parseInline(heading.second)
                        if (text.text.isNotEmpty()) blocks += AnnouncementBlock(heading.first, text)
                    }
                    line.isBlank() -> flushParagraph()
                    else -> paragraph += line
                }
            }
            flushParagraph()
            return AnnouncementRichText(blocks)
        }

        private fun headingOf(line: String): Pair<AnnouncementBlock.Kind, String>? = when {
            line.startsWith("## ") -> AnnouncementBlock.Kind.SUBHEADING to line.drop(3)
            line.startsWith("# ") -> AnnouncementBlock.Kind.HEADING to line.drop(2)
            else -> null
        }

        private fun joinLines(lines: List<String>): InlineText {
            val text = StringBuilder()
            val spans = mutableListOf<InlineSpan>()
            lines.forEachIndexed { index, line ->
                if (index > 0) text.append('\n')
                val parsed = parseInline(line)
                val offset = text.length
                text.append(parsed.text)
                parsed.spans.mapTo(spans) { it.copy(start = it.start + offset, end = it.end + offset) }
            }
            return InlineText(text.toString(), spans)
        }
    }
}

@Immutable
data class AnnouncementBlock(val kind: Kind, val text: InlineText) {
    enum class Kind { HEADING, SUBHEADING, PARAGRAPH }
}

@Immutable
data class InlineText(val text: String, val spans: List<InlineSpan> = emptyList())

@Immutable
data class InlineSpan(val start: Int, val end: Int, val style: InlineStyle)

sealed interface InlineStyle {
    data object Bold : InlineStyle
    data object Italic : InlineStyle
    data object Strikethrough : InlineStyle
    data object Code : InlineStyle

    data class Link(val url: String) : InlineStyle

    data class Mention(val username: String) : InlineStyle
}

internal fun parseInline(line: String): InlineText {
    val out = StringBuilder()
    val spans = mutableListOf<InlineSpan>()
    InlineParser(line, out, spans).parse(0, line.length)

    val links = spans.filter { it.style is InlineStyle.Link }
    usernameMentions(out.toString()).forEach { mention ->
        val start = mention.range.first
        val end = mention.range.last + 1
        if (links.none { start < it.end && end > it.start }) {
            spans += InlineSpan(start, end, InlineStyle.Mention(mention.username))
        }
    }
    return InlineText(out.toString(), spans)
}

private class InlineParser(
    private val source: String,
    private val out: StringBuilder,
    private val spans: MutableList<InlineSpan>,
) {
    fun parse(from: Int, to: Int) {
        var index = from
        while (index < to) {
            index = step(index, to)
        }
    }

    private fun step(index: Int, to: Int): Int {
        val char = source[index]
        when {
            char == '\\' && index + 1 < to && source[index + 1] in ESCAPABLE -> {
                out.append(source[index + 1])
                return index + 2
            }
            char == '`' -> {
                val close = source.indexOf('`', index + 1).takeIf { it in (index + 2) until to }
                if (close != null) {
                    styled(InlineStyle.Code) { out.append(source, index + 1, close) }
                    return close + 1
                }
            }
            char == '[' -> link(index, to)?.let { return it }
            source.startsWith("**", index) || source.startsWith("__", index) ->
                delimited(index, to, source.substring(index, index + 2), InlineStyle.Bold)?.let { return it }
            source.startsWith("~~", index) ->
                delimited(index, to, "~~", InlineStyle.Strikethrough)?.let { return it }
            char == '*' || char == '_' ->
                delimited(index, to, char.toString(), InlineStyle.Italic)?.let { return it }
        }
        out.append(char)
        return index + 1
    }

    private fun link(index: Int, to: Int): Int? {
        var depth = 0
        var labelEnd = -1
        var cursor = index
        while (cursor < to) {
            when (source[cursor]) {
                '\\' -> cursor++
                '[' -> depth++
                ']' -> if (--depth == 0) {
                    labelEnd = cursor
                    break
                }
            }
            cursor++
        }
        if (labelEnd < 0 || labelEnd + 1 >= to || source[labelEnd + 1] != '(') return null
        val urlEnd = source.indexOf(')', labelEnd + 2).takeIf { it in 0 until to } ?: return null
        val url = source.substring(labelEnd + 2, urlEnd).trim()
        if (url.isEmpty() || url.any(Char::isWhitespace) || labelEnd == index + 1) return null

        styled(InlineStyle.Link(url)) { parse(index + 1, labelEnd) }
        return urlEnd + 1
    }

    private fun delimited(index: Int, to: Int, delimiter: String, style: InlineStyle): Int? {
        val contentStart = index + delimiter.length
        if (contentStart >= to || source[contentStart].isWhitespace()) return null
        val underscore = delimiter[0] == '_'
        if (underscore && index > 0 && source[index - 1].isLetterOrDigit()) return null

        var cursor = contentStart + 1
        while (cursor + delimiter.length <= to) {
            if (source[cursor] == '\\') {
                cursor += 2
                continue
            }
            if (source[cursor] == '`') {
                val close = source.indexOf('`', cursor + 1)
                if (close in (cursor + 2) until to) {
                    cursor = close + 1
                    continue
                }
            }
            if (source.startsWith(delimiter, cursor) && closes(cursor, to, delimiter)) {
                styled(style) { parse(contentStart, cursor) }
                return cursor + delimiter.length
            }
            if (delimiter.length == 1 && source.startsWith(delimiter + delimiter, cursor)) {
                val inner = source.indexOf(delimiter + delimiter, cursor + 2)
                cursor = if (inner in 0 until to) inner + 2 else cursor + 2
                continue
            }
            cursor++
        }
        return null
    }

    private fun closes(cursor: Int, to: Int, delimiter: String): Boolean {
        if (source[cursor - 1].isWhitespace()) return false
        val after = cursor + delimiter.length
        if (delimiter.length == 1 && after < to && source[after] == delimiter[0]) return false
        if (delimiter[0] == '_' && after < source.length && source[after].isLetterOrDigit()) return false
        return true
    }

    private inline fun styled(style: InlineStyle, body: () -> Unit) {
        val start = out.length
        body()
        if (out.length > start) spans += InlineSpan(start, out.length, style)
    }

    private companion object {
        const val ESCAPABLE = "\\`*_[]()#~!"
    }
}

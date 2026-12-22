package org.bonchhub.community.core.lkdirect

object LkMessageRenderer {
    data class Rendered(val plain: String, val markdown: String) {
        companion object {
            val Empty = Rendered("", "")
        }
    }

    private const val BASE = "https://lk.sut.ru/cabinet/"

    private val blockTags = setOf(
        "p", "div", "li", "tr", "h1", "h2", "h3", "h4", "h5", "h6", "blockquote", "ul", "ol", "table",
    )
    private val boldTags = setOf("b", "strong")
    private val italicTags = setOf("i", "em")
    private val skippedTags = setOf("script", "style", "head", "title")

    fun render(html: String?): Rendered {
        if (html.isNullOrBlank()) return Rendered.Empty
        val document = LkHtmlParser.parse("<div>$html</div>")
        return render(document.first("div"))
    }

    fun render(node: LkHtmlNode?): Rendered {
        node ?: return Rendered.Empty
        val collector = Collector()
        collector.walk(node, bold = false, italic = false, href = null)
        val runs = normalize(collector.runs)
        return Rendered(plain = runs.joinToString("") { it.text }, markdown = toMarkdown(runs))
    }

    private data class Run(
        var text: String,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val href: String? = null,
    ) {
        fun sameStyle(other: Run) = bold == other.bold && italic == other.italic && href == other.href
    }

    private class Collector {
        val runs = ArrayList<Run>()
        private var afterBreak = false

        fun walk(node: LkHtmlNode, bold: Boolean, italic: Boolean, href: String?) {
            for (child in node.children) {
                when (child.kind) {
                    LkHtmlNode.Kind.TEXT -> {
                        appendText(child.text, bold, italic, href)
                        continue
                    }
                    LkHtmlNode.Kind.DOCUMENT -> continue
                    LkHtmlNode.Kind.ELEMENT -> Unit
                }

                val name = child.name
                if (name in skippedTags) continue
                if (name == "br") {
                    runs += Run("\n")
                    afterBreak = true
                    continue
                }

                val isBlock = name in blockTags
                if (isBlock) blockEdge()
                if (name == "li") appendText("• ", bold, italic, null)

                var childHref = href
                if (name == "a") childHref = linkTarget(child.attribute("href")) ?: href

                val before = runs.size
                walk(
                    child,
                    bold = bold || name in boldTags,
                    italic = italic || name in italicTags,
                    href = childHref,
                )
                if (name == "a" && childHref != null && childHref != href) {
                    val visible = runs.subList(before, runs.size).joinToString("") { it.text }.trim()
                    if (visible.isEmpty()) {
                        while (runs.size > before) runs.removeAt(runs.size - 1)
                        appendText(displayAddress(childHref), bold, italic, childHref)
                    }
                }

                if (isBlock) blockEdge()
            }
        }

        private fun appendText(raw: String, bold: Boolean, italic: Boolean, href: String?) {
            var value = raw.replace("\r\n", "\n").replace("\r", "\n")
            if (afterBreak) {
                val stripped = value.dropWhile { it == ' ' || it == '\t' || it == ' ' }
                if (stripped.startsWith("\n")) value = stripped.substring(1)
            }
            if (value.isEmpty()) return
            if (value.trim(' ', '\t', ' ', '\n').isNotEmpty()) afterBreak = false
            runs += Run(value, bold, italic, href)
        }

        private fun blockEdge() {
            val tail = runs.takeLast(2).joinToString("") { it.text }
            if (runs.isNotEmpty() && !tail.endsWith("\n")) runs += Run("\n")
            afterBreak = true
        }
    }

    fun linkTarget(raw: String?): String? {
        raw ?: return null
        var value = raw.trim().replace("&amp;", "&")
        if (value.isEmpty() || value.startsWith("#") || value.startsWith("javascript:")) return null
        val lowered = value.lowercase()
        if (lowered.startsWith("www.")) {
            value = "https://$value"
        } else if (!(lowered.startsWith("http://") || lowered.startsWith("https://") || lowered.startsWith("mailto:"))) {
            val head = value.split("/", limit = 2).first()
            if (':' in head) return null
            value = LkUrls.join(BASE, value)
        }
        return value
    }

    private fun displayAddress(href: String): String =
        if (href.lowercase().startsWith("mailto:")) href.substring("mailto:".length) else href

    private val horizontalSpace = setOf(' ', '\t', '\u000C', '\u000B', ' ', ' ', ' ')

    private fun normalize(input: List<Run>): List<Run> {
        val runs = input.map { run ->
            val collapsed = StringBuilder()
            var previousWasSpace = false
            for (character in run.text) {
                if (character in horizontalSpace) {
                    if (!previousWasSpace) collapsed.append(' ')
                    previousWasSpace = true
                } else {
                    collapsed.append(character)
                    previousWasSpace = false
                }
            }
            run.copy(text = collapsed.toString())
        }

        val result = ArrayList<Pair<Char, Int>>()
        runs.forEachIndexed { index, run ->
            for (character in run.text) {
                if (character == ' ') {
                    if (result.isEmpty() || result.last().first == ' ' || result.last().first == '\n') continue
                } else if (character == '\n') {
                    while (result.isNotEmpty() && result.last().first == ' ') result.removeAt(result.size - 1)
                    if (result.isEmpty()) continue
                    if (result.size >= 2 && result[result.size - 1].first == '\n' && result[result.size - 2].first == '\n') {
                        continue
                    }
                }
                result += character to index
            }
        }
        while (result.isNotEmpty() && (result.last().first == ' ' || result.last().first == '\n')) {
            result.removeAt(result.size - 1)
        }

        val merged = ArrayList<Run>()
        for ((character, index) in result) {
            val source = runs[index]
            val last = merged.lastOrNull()
            if (last != null && last.sameStyle(source)) {
                last.text += character
            } else {
                merged += Run(character.toString(), source.bold, source.italic, source.href)
            }
        }
        return merged
    }

    private fun toMarkdown(runs: List<Run>): String {
        val parts = ArrayList<String>()
        var index = 0
        while (index < runs.size) {
            val href = runs[index].href
            if (href != null) {
                val label = StringBuilder()
                while (index < runs.size && runs[index].href == href) {
                    val part = runs[index]
                    label.append(styled(Run(part.text.replace("\n", " "), part.bold, part.italic)))
                    index++
                }
                parts += "[$label](<${escapeDestination(href)}>)"
                continue
            }
            parts += styled(runs[index])
            index++
        }
        return parts.joinToString("")
    }

    private val markdownSpecial = setOf('\\', '`', '*', '_', '[', ']', '<', '>', '&', '~')

    private fun escape(line: String): String = buildString {
        for (character in line) {
            if (character in markdownSpecial) append('\\')
            append(character)
        }
    }

    private fun styled(run: Run): String {
        val marker = (if (run.bold) "**" else "") + (if (run.italic) "*" else "")
        return run.text.split("\n").joinToString("\n") { line ->
            val escaped = escape(line)
            val core = escaped.trim(' ')
            if (marker.isEmpty() || core.isEmpty()) return@joinToString escaped
            val leading = escaped.takeWhile { it == ' ' }
            val trailing = escaped.takeLastWhile { it == ' ' }
            "$leading$marker$core${marker.reversed()}$trailing"
        }
    }

    private fun escapeDestination(href: String): String =
        href.replace("\n", "").replace("\r", "").replace("<", "%3C").replace(">", "%3E").replace(" ", "%20")
}

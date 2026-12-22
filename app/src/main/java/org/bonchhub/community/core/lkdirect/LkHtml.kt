package org.bonchhub.community.core.lkdirect

class LkHtmlNode internal constructor(
    val kind: Kind,
    val name: String = "",
    val attributes: Map<String, String> = emptyMap(),
    val text: String = "",
) {
    enum class Kind { DOCUMENT, ELEMENT, TEXT }

    internal val mutableChildren = ArrayList<LkHtmlNode>()
    val children: List<LkHtmlNode> get() = mutableChildren

    fun attribute(name: String): String? = attributes[name.lowercase()]

    val classes: List<String>
        get() = attribute("class").orEmpty().split(Whitespace).filter { it.isNotEmpty() }

    fun hasClass(name: String): Boolean = name in classes

    val descendants: List<LkHtmlNode>
        get() = ArrayList<LkHtmlNode>().also { collect(this, it) }

    fun elements(name: String): List<LkHtmlNode> {
        val wanted = name.lowercase()
        return descendants.filter { it.kind == Kind.ELEMENT && it.name == wanted }
    }

    fun elements(predicate: (LkHtmlNode) -> Boolean): List<LkHtmlNode> =
        descendants.filter { it.kind == Kind.ELEMENT && predicate(it) }

    fun first(name: String): LkHtmlNode? {
        val wanted = name.lowercase()
        return descendants.firstOrNull { it.kind == Kind.ELEMENT && it.name == wanted }
    }

    fun first(predicate: (LkHtmlNode) -> Boolean): LkHtmlNode? =
        descendants.firstOrNull { it.kind == Kind.ELEMENT && predicate(it) }

    val strings: List<String>
        get() = if (kind == Kind.TEXT) {
            listOf(text)
        } else {
            descendants.mapNotNull { if (it.kind == Kind.TEXT) it.text else null }
        }

    val strippedStrings: List<String>
        get() = strings.map { it.trim() }.filter { it.isNotEmpty() }

    fun text(separator: String = "", strip: Boolean = true): String =
        if (strip) strippedStrings.joinToString(separator) else strings.joinToString(separator)

    private companion object {
        val Whitespace = Regex("\\s+")

        fun collect(node: LkHtmlNode, into: MutableList<LkHtmlNode>) {
            for (child in node.mutableChildren) {
                into += child
                collect(child, into)
            }
        }
    }
}

object LkHtmlParser {
    val voidElements = setOf(
        "area", "base", "br", "col", "embed", "hr", "img", "input", "link",
        "meta", "param", "source", "track", "wbr",
    )
    private val rawTextElements = setOf("script", "style", "textarea", "title")
    private val tableStructure = setOf("table", "thead", "tbody", "tfoot")

    fun parse(html: String): LkHtmlNode {
        val document = LkHtmlNode(LkHtmlNode.Kind.DOCUMENT)
        val s = html.codePoints().toArray()
        val stack = ArrayList<LkHtmlNode>().apply { add(document) }
        var index = 0
        var textStart = 0

        fun current() = stack[stack.size - 1]
        fun append(node: LkHtmlNode) {
            current().mutableChildren += node
        }

        fun flushText(end: Int) {
            if (end <= textStart) return
            val text = string(s, textStart, end)
            if (current().name in tableStructure && text.all { isSpace(it.code) }) return
            append(LkHtmlNode(LkHtmlNode.Kind.TEXT, text = LkHtmlEntities.decode(text)))
        }

        fun popUntil(names: Set<String>, boundary: Set<String>): Boolean {
            val position = stack.indexOfLast { it.name in names }
            if (position < 0) return false
            if ((position + 1 until stack.size).any { stack[it].name in boundary }) return false
            while (stack.size > position) stack.removeAt(stack.size - 1)
            return true
        }

        fun implicitlyClose(before: String) {
            when (before) {
                "tr" -> {
                    popUntil(setOf("td", "th"), setOf("table"))
                    popUntil(setOf("tr"), setOf("table"))
                }
                "td", "th" -> popUntil(setOf("td", "th"), setOf("tr", "table"))
                "thead", "tbody", "tfoot" -> {
                    popUntil(setOf("td", "th"), setOf("table"))
                    popUntil(setOf("tr"), setOf("table"))
                    popUntil(setOf("thead", "tbody", "tfoot"), setOf("table"))
                }
                "p", "div", "table", "ul", "ol", "h1", "h2", "h3", "h4", "h5", "h6", "form", "center" ->
                    popUntil(setOf("p"), setOf("td", "th", "div", "table", "li", "body"))
                "li" -> popUntil(setOf("li"), setOf("ul", "ol"))
                "option" -> popUntil(setOf("option"), setOf("select"))
            }
        }

        while (index < s.size) {
            if (s[index] != '<'.code) {
                index++
                continue
            }

            if (matches(s, index, "<!--")) {
                flushText(index)
                val end = find(s, "-->", index + 4) ?: s.size
                index = minOf(end + 3, s.size)
                textStart = index
                continue
            }

            if (index + 1 < s.size && (s[index + 1] == '!'.code || s[index + 1] == '?'.code)) {
                flushText(index)
                val end = find(s, ">", index) ?: s.size
                index = minOf(end + 1, s.size)
                textStart = index
                continue
            }

            if (index + 1 < s.size && s[index + 1] == '/'.code) {
                var cursor = index + 2
                val nameStart = cursor
                while (cursor < s.size && isNameChar(s[cursor])) cursor++
                if (cursor <= nameStart) {
                    index++
                    continue
                }
                flushText(index)
                val name = string(s, nameStart, cursor).lowercase()
                val end = find(s, ">", cursor) ?: s.size
                index = minOf(end + 1, s.size)
                textStart = index

                val boundary = when (name) {
                    "td", "th", "tr", "thead", "tbody", "tfoot" -> setOf("table")
                    "table" -> emptySet()
                    else -> setOf("td", "th", "table")
                }
                popUntil(setOf(name), boundary)
                continue
            }

            var cursor = index + 1
            val nameStart = cursor
            while (cursor < s.size && isNameChar(s[cursor])) cursor++
            if (cursor <= nameStart || !isLetter(s[nameStart])) {
                index++
                continue
            }
            flushText(index)
            val name = string(s, nameStart, cursor).lowercase()
            val tag = parseAttributes(s, cursor)
            index = tag.end
            textStart = index

            implicitlyClose(name)
            val element = LkHtmlNode(LkHtmlNode.Kind.ELEMENT, name = name, attributes = tag.attributes)
            append(element)

            if (name in voidElements || tag.selfClosing) continue

            if (name in rawTextElements) {
                val end = findIgnoringCase(s, "</$name", index) ?: s.size
                if (end > index) {
                    val raw = string(s, index, end)
                    val value = if (name == "textarea" || name == "title") LkHtmlEntities.decode(raw) else raw
                    element.mutableChildren += LkHtmlNode(LkHtmlNode.Kind.TEXT, text = value)
                }
                val close = if (end < s.size) find(s, ">", end) ?: s.size else s.size
                index = minOf(close + 1, s.size)
                textStart = index
                continue
            }

            stack += element
        }

        flushText(s.size)
        return document
    }

    private class Tag(val attributes: Map<String, String>, val selfClosing: Boolean, val end: Int)

    private fun parseAttributes(s: IntArray, start: Int): Tag {
        val attributes = LinkedHashMap<String, String>()
        var i = start
        var selfClosing = false

        while (i < s.size) {
            while (i < s.size && isSpace(s[i])) i++
            if (i >= s.size) break
            if (s[i] == '>'.code) return Tag(attributes, selfClosing, i + 1)
            if (s[i] == '/'.code) {
                selfClosing = true
                i++
                continue
            }
            selfClosing = false

            val nameStart = i
            while (i < s.size && !isSpace(s[i]) && s[i] != '='.code && s[i] != '>'.code &&
                !(s[i] == '/'.code && i + 1 < s.size && s[i + 1] == '>'.code)
            ) {
                i++
            }
            val name = string(s, nameStart, i).lowercase()
            while (i < s.size && isSpace(s[i])) i++

            var value = ""
            if (i < s.size && s[i] == '='.code) {
                i++
                while (i < s.size && isSpace(s[i])) i++
                if (i < s.size && (s[i] == '"'.code || s[i] == '\''.code)) {
                    val quote = s[i]
                    i++
                    val valueStart = i
                    while (i < s.size && s[i] != quote) i++
                    value = string(s, valueStart, minOf(i, s.size))
                    if (i < s.size) i++
                } else {
                    val valueStart = i
                    while (i < s.size && !isSpace(s[i]) && s[i] != '>'.code) i++
                    value = string(s, valueStart, i)
                }
            }
            if (name.isNotEmpty() && name !in attributes) {
                attributes[name] = LkHtmlEntities.decode(value)
            }
        }
        return Tag(attributes, selfClosing, s.size)
    }

    private fun isLetter(c: Int) = c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code

    private fun isNameChar(c: Int) =
        isLetter(c) || c in '0'.code..'9'.code || c == '-'.code || c == ':'.code || c == '_'.code

    private fun isSpace(c: Int) =
        c == ' '.code || c == '\n'.code || c == '\r'.code || c == '\t'.code || c == 0x0C

    private fun string(s: IntArray, from: Int, to: Int): String = String(s, from, to - from)

    private fun matches(s: IntArray, at: Int, literal: String): Boolean {
        if (at + literal.length > s.size) return false
        return literal.indices.all { s[at + it] == literal[it].code }
    }

    private fun find(s: IntArray, literal: String, from: Int): Int? {
        var i = from
        while (i < s.size) {
            if (s[i] == literal[0].code && matches(s, i, literal)) return i
            i++
        }
        return null
    }

    private fun findIgnoringCase(s: IntArray, needle: String, from: Int): Int? {
        if (needle.isEmpty() || s.size < needle.length) return null
        var i = from
        while (i <= s.size - needle.length) {
            if (needle.indices.all { Character.toLowerCase(s[i + it]) == Character.toLowerCase(needle[it].code) }) {
                return i
            }
            i++
        }
        return null
    }
}

object LkHtmlEntities {
    private val named = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
        "laquo" to "«", "raquo" to "»", "mdash" to "—", "ndash" to "–", "hellip" to "…",
        "copy" to "©", "reg" to "®", "trade" to "™", "deg" to "°", "plusmn" to "±", "times" to "×",
        "divide" to "÷", "middot" to "·", "bull" to "•", "lsquo" to "‘", "rsquo" to "’",
        "ldquo" to "“", "rdquo" to "”", "bdquo" to "„", "sbquo" to "‚", "prime" to "′", "Prime" to "″",
        "sect" to "§", "para" to "¶", "euro" to "€", "rarr" to "→", "larr" to "←",
        "uarr" to "↑", "darr" to "↓", "harr" to "↔", "le" to "≤", "ge" to "≥", "ne" to "≠",
        "shy" to "­", "ensp" to " ", "emsp" to " ", "thinsp" to " ",
        "zwnj" to "‌", "zwj" to "‍", "numero" to "№", "frac12" to "½", "frac14" to "¼",
        "frac34" to "¾", "sup2" to "²", "sup3" to "³", "micro" to "µ", "cent" to "¢", "pound" to "£",
        "yen" to "¥", "iexcl" to "¡", "iquest" to "¿",
    )

    private val windows1252 = mapOf(
        128 to "€", 130 to "‚", 132 to "„", 133 to "…", 134 to "†", 135 to "‡", 137 to "‰", 139 to "‹",
        145 to "‘", 146 to "’", 147 to "“", 148 to "”", 149 to "•", 150 to "–", 151 to "—", 153 to "™", 155 to "›",
    )

    private val legacyPrefixes = listOf("nbsp", "amp", "lt", "gt", "quot")

    fun decode(input: String): String {
        if ('&' !in input) return input
        val result = StringBuilder(input.length)
        var index = 0
        while (index < input.length) {
            val character = input[index]
            if (character != '&') {
                result.append(character)
                index++
                continue
            }

            var cursor = index + 1
            var length = 0
            while (cursor < input.length && input[cursor] != ';' && input[cursor] != '&' && length < 12) {
                cursor++
                length++
            }
            val body = input.substring(index + 1, cursor)
            val hasSemicolon = cursor < input.length && input[cursor] == ';'

            val decoded = decodeEntity(body)
            val legacy = if (decoded == null && !hasSemicolon) legacyPrefixes.firstOrNull { body.startsWith(it) } else null
            when {
                decoded != null -> {
                    result.append(decoded)
                    index = if (hasSemicolon) cursor + 1 else cursor
                }
                legacy != null -> {
                    result.append(named.getValue(legacy))
                    index += 1 + legacy.length
                }
                else -> {
                    result.append('&')
                    index++
                }
            }
        }
        return result.toString()
    }

    private fun decodeEntity(body: String): String? {
        if (!body.startsWith("#")) return named[body]
        val digits = body.substring(1)
        val value = if (digits.startsWith("x") || digits.startsWith("X")) {
            digits.substring(1).toLongOrNull(16)
        } else {
            digits.toLongOrNull(10)
        } ?: return null
        if (value in 0..0xFFFFFFFFL) windows1252[value.toInt()]?.let { return it }
        if (value == 0L || value > Character.MAX_CODE_POINT || value in 0xD800L..0xDFFFL) return "�"
        return String(Character.toChars(value.toInt()))
    }
}

package org.bonchhub.community.feature.teacherchats.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.ui.webLinkRanges

@Immutable
data class LkMessageText(
    val runs: List<Run>,
    val plainText: String,
    val links: List<Link>,
) {
    val isEmpty: Boolean get() = plainText.isEmpty()

    @Immutable
    data class Run(val text: String, val isBold: Boolean = false, val isItalic: Boolean = false, val link: String? = null)

    @Immutable
    data class Link(
        val url: String,
        val label: String?,
    ) {
        val title: String
            get() {
                label?.let { return it }
                if (url.startsWith("mailto:", ignoreCase = true)) return url.substring("mailto:".length)
                val host = url.substringAfter("://", "").substringBefore('/').substringBefore('?')
                    .substringBefore('#').substringAfterLast('@').substringBefore(':')
                if (host.isEmpty()) return url
                return host.removePrefix("www.")
            }
    }

    companion object {
        val Empty = LkMessageText(emptyList(), "", emptyList())
    }
}

fun lkMessageTextOf(markdown: String?, plain: String): LkMessageText {
    val base = markdown?.takeIf { it.isNotEmpty() }?.let(::parseInlineMarkdown)
        ?: listOf(LkMessageText.Run(plain.replace("\r\n", "\n").replace('\r', '\n')))
    val trimmed = trimEdges(base)
    if (trimmed.none { run -> run.text.any { it.isLetterOrDigit() } }) return LkMessageText.Empty
    val runs = detectingLinks(trimmed)
    return LkMessageText(runs = runs, plainText = runs.joinToString("") { it.text }, links = linksIn(runs))
}

internal fun parseInlineMarkdown(source: String): List<LkMessageText.Run>? {
    val runs = mutableListOf<LkMessageText.Run>()
    if (!parseSpan(source, 0, source.length, link = null, into = runs)) return null
    return runs.mergeAdjacent()
}

private fun parseSpan(source: String, start: Int, end: Int, link: String?, into: MutableList<LkMessageText.Run>): Boolean {
    var bold = false
    var italic = false
    val text = StringBuilder()
    fun flush() {
        if (text.isNotEmpty()) into += LkMessageText.Run(text.toString(), bold, italic, link)
        text.clear()
    }

    var index = start
    while (index < end) {
        val char = source[index]
        when {
            char == '\\' && index + 1 < end && source[index + 1].isAsciiPunctuation() -> {
                text.append(source[index + 1])
                index += 2
            }
            char == '*' -> {
                var stars = 0
                while (index < end && source[index] == '*') {
                    stars++
                    index++
                }
                val open = (if (bold) 2 else 0) + (if (italic) 1 else 0)
                if (stars < open) return false
                flush()
                when (stars - open) {
                    0 -> { bold = false; italic = false }
                    1 -> { bold = false; italic = true }
                    2 -> { bold = true; italic = false }
                    3 -> { bold = true; italic = true }
                    else -> return false
                }
            }
            char == '[' && link == null -> {
                val labelEnd = closingBracket(source, index + 1, end) ?: return false
                if (!source.startsWith("](<", labelEnd)) return false
                val addressEnd = source.indexOf('>', labelEnd + 3).takeIf { it in 0 until end } ?: return false
                if (addressEnd + 1 >= end || source[addressEnd + 1] != ')') return false
                flush()
                val address = allowedLink(source.substring(labelEnd + 3, addressEnd))
                if (!parseSpan(source, index + 1, labelEnd, link = address ?: NO_LINK, into = into)) return false
                if (address == null) {
                    into.replaceAll { if (it.link == NO_LINK) it.copy(link = null) else it }
                }
                index = addressEnd + 2
            }
            else -> {
                text.append(char)
                index++
            }
        }
    }
    flush()
    return true
}

private fun closingBracket(source: String, from: Int, end: Int): Int? {
    var index = from
    while (index < end) {
        when (source[index]) {
            '\\' -> index += 2
            ']' -> return index
            else -> index++
        }
    }
    return null
}

private const val NO_LINK = "\u0000"

private fun Char.isAsciiPunctuation(): Boolean = code in 0x21..0x7E && !isLetterOrDigit()

private fun allowedLink(raw: String): String? {
    val url = raw.trim()
    val lowered = url.lowercase()
    return url.takeIf { lowered.startsWith("http://") || lowered.startsWith("https://") || lowered.startsWith("mailto:") }
}

private fun List<LkMessageText.Run>.mergeAdjacent(): List<LkMessageText.Run> {
    val merged = mutableListOf<LkMessageText.Run>()
    for (run in this) {
        if (run.text.isEmpty()) continue
        val last = merged.lastOrNull()
        if (last != null && last.isBold == run.isBold && last.isItalic == run.isItalic && last.link == run.link) {
            merged[merged.lastIndex] = last.copy(text = last.text + run.text)
        } else {
            merged += run
        }
    }
    return merged
}

private fun trimEdges(source: List<LkMessageText.Run>): List<LkMessageText.Run> {
    val runs = source.filter { it.text.isNotEmpty() }.toMutableList()
    while (runs.isNotEmpty()) {
        val text = runs.first().text.trimStart()
        if (text.isEmpty()) runs.removeAt(0) else { runs[0] = runs[0].copy(text = text); break }
    }
    while (runs.isNotEmpty()) {
        val text = runs.last().text.trimEnd()
        if (text.isEmpty()) runs.removeAt(runs.lastIndex) else { runs[runs.lastIndex] = runs.last().copy(text = text); break }
    }
    return runs
}

private fun detectingLinks(runs: List<LkMessageText.Run>): List<LkMessageText.Run> = runs.flatMap { run ->
    if (run.link != null) return@flatMap listOf(run)
    val ranges = webLinkRanges(run.text)
    if (ranges.isEmpty()) return@flatMap listOf(run)
    buildList {
        var cursor = 0
        for (range in ranges) {
            if (range.first > cursor) add(run.copy(text = run.text.substring(cursor, range.first)))
            val address = run.text.substring(range)
            add(run.copy(text = address, link = address))
            cursor = range.last + 1
        }
        if (cursor < run.text.length) add(run.copy(text = run.text.substring(cursor)))
    }
}

private fun linksIn(runs: List<LkMessageText.Run>): List<LkMessageText.Link> {
    val result = mutableListOf<LkMessageText.Link>()
    val seen = HashSet<String>()
    var index = 0
    while (index < runs.size) {
        val url = runs[index].link
        if (url == null) {
            index++
            continue
        }
        val label = StringBuilder()
        while (index < runs.size && runs[index].link == url) {
            label.append(runs[index].text)
            index++
        }
        if (seen.add(url)) result += LkMessageText.Link(url, meaningfulLabel(label.toString(), url))
    }
    return result
}

private fun meaningfulLabel(label: String, url: String): String? {
    val candidate = label.trim().lowercase()
    if (candidate.isEmpty()) return null
    val address = url.lowercase()
    val spellings = listOf(
        address,
        address.removePrefix("mailto:"),
        address.removePrefix("https://"),
        address.removePrefix("http://"),
    )
    val isAddress = spellings.any { it == candidate || it == "$candidate/" } ||
        candidate.startsWith("http://") || candidate.startsWith("https://") || candidate.startsWith("www.")
    return if (isAddress) null else label.trim()
}

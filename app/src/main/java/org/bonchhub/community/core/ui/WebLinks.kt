package org.bonchhub.community.core.ui

fun webLinkRanges(text: String): List<IntRange> =
    LinkPattern.findAll(text).mapNotNull { match ->
        val trimmed = trimTrailingPunctuation(match.value)
        if (trimmed.length <= trimmed.indexOf("://") + 3) {
            null
        } else {
            match.range.first until match.range.first + trimmed.length
        }
    }.toList()

private val LinkPattern = Regex("""https?://[^\s<>"«»“”]+""", RegexOption.IGNORE_CASE)

private const val TrailingPunctuation = ".,;:!?'…"

private fun trimTrailingPunctuation(raw: String): String {
    var end = raw.length
    while (end > 0) {
        val last = raw[end - 1]
        when {
            last in TrailingPunctuation -> end--
            last == ')' && raw.substring(0, end).count { it == '(' } < raw.substring(0, end).count { it == ')' } -> end--
            else -> break
        }
    }
    return raw.substring(0, end)
}

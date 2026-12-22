package org.bonchhub.community.core.lkdirect

import java.util.regex.Matcher
import java.util.regex.Pattern

internal class LkRegex(pattern: String, ignoreCase: Boolean = true, dotAll: Boolean = true) {
    private val compiled: Pattern = Pattern.compile(
        pattern,
        UnicodeClasses or
            (if (ignoreCase) Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE else 0) or
            (if (dotAll) Pattern.DOTALL else 0),
    )

    class Match(val groups: List<String?>, val start: Int, val end: Int) {
        operator fun get(index: Int): String? = groups.getOrNull(index)
    }

    fun firstMatch(input: String): Match? {
        val matcher = compiled.matcher(input)
        return if (matcher.find()) matcher.toMatch() else null
    }

    fun allMatches(input: String): List<Match> {
        val matcher = compiled.matcher(input)
        val result = ArrayList<Match>()
        while (matcher.find()) result += matcher.toMatch()
        return result
    }

    fun replace(input: String, replacement: String): String =
        compiled.matcher(input).replaceAll(Matcher.quoteReplacement(replacement))

    fun split(input: String, maxSplits: Int = Int.MAX_VALUE): List<String> {
        val pieces = ArrayList<String>()
        var cursor = 0
        for (match in allMatches(input).take(maxSplits)) {
            pieces += input.substring(cursor, match.start)
            cursor = match.end
        }
        pieces += input.substring(cursor)
        return pieces
    }

    private fun Matcher.toMatch() = Match(
        groups = (0..groupCount()).map { group(it) },
        start = start(),
        end = end(),
    )

    companion object {
        private val UnicodeClasses: Int =
            if (runCatching { Pattern.compile("a", Pattern.UNICODE_CHARACTER_CLASS) }.isSuccess) {
                Pattern.UNICODE_CHARACTER_CLASS
            } else {
                0
            }

        val tags = LkRegex("<[^>]+>")
        val whitespace = LkRegex("\\s+")

        fun escape(literal: String): String = Pattern.quote(literal)
    }
}

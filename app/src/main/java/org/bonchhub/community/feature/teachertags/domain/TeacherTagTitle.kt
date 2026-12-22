package org.bonchhub.community.feature.teachertags.domain

import java.text.Normalizer
import java.util.Locale

object TeacherTagTitle {
    const val MIN_LENGTH = 2
    const val MAX_LENGTH = 24

    const val COUNTER_THRESHOLD = 16

    private const val ALLOWED_PUNCTUATION = "-–—,.:;!?()«»\"'/+%№"

    enum class Problem(val wire: String) {
        TOO_SHORT("too_short"),
        TOO_LONG("too_long"),
        NO_LETTERS("no_letters"),
        UNSUPPORTED_CHARACTERS("unsupported_characters"),
        ;

        companion object {
            fun fromWire(value: String?): Problem? = entries.firstOrNull { it.wire == value }
        }
    }

    sealed interface Check {
        data class Valid(val title: String) : Check
        data class Invalid(val problem: Problem) : Check
    }

    fun cleaned(raw: String): String =
        Normalizer.normalize(raw, Normalizer.Form.NFC)
            .split(WHITESPACE)
            .filter { it.isNotEmpty() }
            .joinToString(" ")

    fun length(title: String): Int = title.codePointCount(0, title.length)

    fun validate(raw: String): Check {
        val title = cleaned(raw)
        val length = length(title)
        val codePoints = title.codePoints().toArray()

        return when {
            length < MIN_LENGTH -> Check.Invalid(Problem.TOO_SHORT)
            length > MAX_LENGTH -> Check.Invalid(Problem.TOO_LONG)
            !codePoints.all(::isAllowed) -> Check.Invalid(Problem.UNSUPPORTED_CHARACTERS)
            !codePoints.any(::isLetter) -> Check.Invalid(Problem.NO_LETTERS)
            else -> {
                val first = title.offsetByCodePoints(0, 1)
                Check.Valid(title.substring(0, first).uppercase(Locale.ROOT) + title.substring(first))
            }
        }
    }

    fun key(title: String): String = words(title).joinToString("")

    fun words(title: String): List<String> {
        val normalized = Normalizer.normalize(title, Normalizer.Form.NFC)
            .lowercase(Locale.ROOT)
            .replace('ё', 'е')

        val words = mutableListOf<String>()
        val current = StringBuilder()
        var index = 0
        while (index < normalized.length) {
            val codePoint = normalized.codePointAt(index)
            if (isAlphanumeric(codePoint)) {
                current.appendCodePoint(codePoint)
            } else if (current.isNotEmpty()) {
                words += current.toString()
                current.clear()
            }
            index += Character.charCount(codePoint)
        }
        if (current.isNotEmpty()) words += current.toString()
        return words
    }

    private fun isLetter(codePoint: Int): Boolean = when (Character.getType(codePoint).toByte()) {
        Character.UPPERCASE_LETTER,
        Character.LOWERCASE_LETTER,
        Character.TITLECASE_LETTER,
        Character.MODIFIER_LETTER,
        Character.OTHER_LETTER,
        Character.NON_SPACING_MARK,
        Character.ENCLOSING_MARK,
        Character.COMBINING_SPACING_MARK,
        -> true

        else -> false
    }

    private fun isAlphanumeric(codePoint: Int): Boolean = isLetter(codePoint) ||
        when (Character.getType(codePoint).toByte()) {
            Character.DECIMAL_DIGIT_NUMBER, Character.LETTER_NUMBER, Character.OTHER_NUMBER -> true
            else -> false
        }

    private fun isAllowed(codePoint: Int): Boolean =
        isLetter(codePoint) ||
            Character.getType(codePoint).toByte() == Character.DECIMAL_DIGIT_NUMBER ||
            codePoint == ' '.code ||
            (Character.isBmpCodePoint(codePoint) && ALLOWED_PUNCTUATION.contains(codePoint.toChar()))

    private val WHITESPACE = Regex("[\\s\\p{Z}]+")
}

fun draftTagId(title: String): String = "custom." + TeacherTagTitle.key(title)

object TeacherTagMatcher {
    data class Result(
        val matches: List<TeacherTag>,
        val exactMatch: TeacherTag?,
    )

    const val RESULT_LIMIT = 8

    fun search(query: String, tags: List<TeacherTag>): Result {
        val queryWords = TeacherTagTitle.words(query)
        val queryKey = queryWords.joinToString("")
        if (queryKey.isEmpty()) return Result(emptyList(), null)

        var exactMatch: TeacherTag? = null
        val ranked = mutableListOf<Triple<Int, Int, TeacherTag>>()

        tags.forEachIndexed { index, tag ->
            val titleWords = TeacherTagTitle.words(tag.title)
            val titleKey = titleWords.joinToString("")

            if (titleKey == queryKey) {
                if (exactMatch == null) exactMatch = tag
                ranked += Triple(0, index, tag)
                return@forEachIndexed
            }

            val everyWordPrefixes = queryWords.all { word -> titleWords.any { it.startsWith(word) } }
            if (everyWordPrefixes) {
                val startsWithQuery = titleWords.firstOrNull()?.startsWith(queryWords[0]) == true
                ranked += Triple(if (startsWithQuery) 1 else 2, index, tag)
            } else if (queryKey.length >= INFIX_MIN_LENGTH && titleKey.contains(queryKey)) {
                ranked += Triple(3, index, tag)
            }
        }

        val matches = ranked
            .sortedWith(compareBy({ it.first }, { it.second }))
            .take(RESULT_LIMIT)
            .map { it.third }

        return Result(matches, exactMatch)
    }

    private const val INFIX_MIN_LENGTH = 4
}

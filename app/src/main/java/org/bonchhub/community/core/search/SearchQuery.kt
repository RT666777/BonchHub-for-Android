package org.bonchhub.community.core.search

import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

class SearchQuery private constructor(
    private val normalized: String,
    private val compact: String,
    private val tokens: List<String>,
) {
    val isEmpty: Boolean get() = compact.isEmpty()

    fun matches(vararg fields: String?): Boolean = isEmpty || rank(fields.asIterable()) != null

    fun rank(fields: Iterable<String?>): Int? {
        if (isEmpty) return RANK_WHOLE
        val prepared = fields.mapNotNull { it?.let(::PreparedField) }
        if (prepared.isEmpty()) return null
        return when {
            prepared.any { it.compact == compact } -> RANK_WHOLE
            prepared.any { it.compact.startsWith(compact) } -> RANK_FIELD_PREFIX
            prepared.any { field -> field.words.any { it.startsWith(compact) } } -> RANK_WORD_PREFIX
            tokens.size > 1 && tokens.all { token -> prepared.any { f -> f.words.any { it.startsWith(token) } } } ->
                RANK_WORD_PREFIX
            prepared.any { it.compact.contains(compact) } -> RANK_INSIDE
            tokens.size > 1 && tokens.all { token -> prepared.any { it.compact.contains(token) } } -> RANK_SCATTERED
            else -> null
        }
    }

    internal fun rankForgiving(fields: Iterable<String?>): Int? {
        if (isEmpty) return RANK_WHOLE
        val words = fields.flatMap { field -> field?.let { PreparedField(it).words }.orEmpty() }
        if (words.isEmpty()) return null
        val forgiven = tokens.all { token ->
            words.any { word -> word.contains(token) || (token.isForgivable() && word.isWithinOneSlipOf(token)) }
        }
        return if (forgiven) RANK_FORGIVEN else null
    }

    internal fun onOtherLayout(): SearchQuery? {
        val swapped = buildString(normalized.length) {
            for (char in normalized) append(LatinToCyrillicKeys[char] ?: CyrillicToLatinKeys[char] ?: char)
        }
        return of(swapped).takeIf { it.compact != compact && !it.isEmpty }
    }

    override fun equals(other: Any?): Boolean = other is SearchQuery && other.normalized == normalized

    override fun hashCode(): Int = normalized.hashCode()

    override fun toString(): String = "SearchQuery($normalized)"

    companion object {
        val Empty: SearchQuery = SearchQuery("", "", emptyList())

        fun of(raw: String): SearchQuery {
            val lowered = raw.lowercase(RussianLocale).trim()
            val words = searchWords(lowered)
            if (words.isEmpty()) return Empty
            return SearchQuery(normalized = lowered, compact = words.joinToString(""), tokens = words)
        }
    }
}

fun <T> List<T>.filterBySearch(
    query: SearchQuery,
    ranked: Boolean = false,
    fields: (T) -> Iterable<String?>,
): List<T> {
    if (query.isEmpty) return this
    val attempts = sequence<(Iterable<String?>) -> Int?> {
        yield(query::rank)
        query.onOtherLayout()?.let { yield(it::rank) }
        yield(query::rankForgiving)
        query.onOtherLayout()?.let { yield(it::rankForgiving) }
    }
    for (attempt in attempts) {
        val found = mapNotNull { item -> attempt(fields(item))?.let { item to it } }
        if (found.isEmpty()) continue
        return if (ranked) found.sortedBy { it.second }.map { it.first } else found.map { it.first }
    }
    return emptyList()
}

private const val RANK_WHOLE = 0
private const val RANK_FIELD_PREFIX = 1
private const val RANK_WORD_PREFIX = 2
private const val RANK_INSIDE = 3
private const val RANK_SCATTERED = 4
private const val RANK_FORGIVEN = 5

private const val FORGIVABLE_LENGTH = 4

private val RussianLocale = Locale.forLanguageTag("ru-RU")

private class PreparedField(raw: String) {
    val words: List<String> = searchWords(raw.lowercase(RussianLocale))
    val compact: String = words.joinToString("")
}

private fun searchWords(lowered: String): List<String> {
    val words = mutableListOf<String>()
    val current = StringBuilder()
    for (char in lowered) {
        val folded = foldLetter(char)
        if (folded.isLetterOrDigit()) {
            current.append(folded)
        } else if (current.isNotEmpty()) {
            words += current.toString()
            current.clear()
        }
    }
    if (current.isNotEmpty()) words += current.toString()
    return words
}

private fun foldLetter(char: Char): Char = when (char) {
    'ё' -> 'е'
    else -> LatinLookalikes[char] ?: char
}

private fun String.isForgivable(): Boolean = length >= FORGIVABLE_LENGTH && all(Char::isLetter)

private fun String.isWithinOneSlipOf(token: String): Boolean {
    for (length in (token.length - 1)..(token.length + 1)) {
        if (length < 1 || length > this.length) continue
        if (osaDistanceAtMostOne(take(length), token)) return true
    }
    return false
}

private fun osaDistanceAtMostOne(a: String, b: String): Boolean {
    if (abs(a.length - b.length) > 1) return false
    var i = 0
    while (i < min(a.length, b.length) && a[i] == b[i]) i++
    if (i == a.length && i == b.length) return true
    return when {
        a.length == b.length ->
            a.substring(i + 1) == b.substring(i + 1) ||
                (i + 1 < a.length && a[i] == b[i + 1] && a[i + 1] == b[i] && a.substring(i + 2) == b.substring(i + 2))
        a.length > b.length -> a.substring(i + 1) == b.substring(i)
        else -> a.substring(i) == b.substring(i + 1)
    }
}

private val LatinLookalikes: Map<Char, Char> = mapOf(
    'a' to 'а', 'b' to 'в', 'c' to 'с', 'e' to 'е', 'h' to 'н', 'k' to 'к', 'm' to 'м',
    'o' to 'о', 'p' to 'р', 't' to 'т', 'x' to 'х', 'y' to 'у',
)

private const val LATIN_KEYS = "qwertyuiop[]asdfghjkl;'zxcvbnm,.`"
private const val CYRILLIC_KEYS = "йцукенгшщзхъфывапролджэячсмитьбюё"

private val LatinToCyrillicKeys: Map<Char, Char> = LATIN_KEYS.zip(CYRILLIC_KEYS).toMap()
private val CyrillicToLatinKeys: Map<Char, Char> = CYRILLIC_KEYS.zip(LATIN_KEYS).toMap()

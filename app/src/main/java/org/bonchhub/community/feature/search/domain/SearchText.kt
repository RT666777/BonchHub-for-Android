package org.bonchhub.community.feature.search.domain

import java.text.Normalizer
import java.util.Locale

object SearchText {
    fun fold(text: String): String = words(text).joinToString(" ")

    fun words(text: String): List<String> = FoldedText(text).words.map { it.text }

    fun stem(word: String): String {
        if (word.length < 5) return word
        return word.dropLast(if (word.length >= 8) 3 else 2)
    }

    fun foldChar(char: Char): Char? {
        val lower = char.toString().lowercase(Russian).singleOrNull() ?: char
        when (lower) {
            'ё' -> return 'е'
            'й' -> return 'й'
        }
        if (!lower.isLetterOrDigit() && lower != '/') return null
        if (lower.code < 0x80) return lower
        val decomposed = Normalizer.normalize(lower.toString(), Normalizer.Form.NFD)
        return decomposed.firstOrNull()?.takeIf(Char::isLetterOrDigit) ?: lower
    }

    private val Russian: Locale = Locale.forLanguageTag("ru-RU")
}

class FoldedText(text: String) {
    class Word(
        val text: String,
        val start: Int,
        val lengths: List<Int>,
    )

    val words: List<Word>

    init {
        val words = mutableListOf<Word>()
        val current = StringBuilder()
        val lengths = mutableListOf<Int>()
        var start = 0

        fun flush() {
            if (current.isNotEmpty()) words += Word(current.toString(), start, lengths.toList())
            current.clear()
            lengths.clear()
        }

        for ((index, char) in text.withIndex()) {
            if (Character.getType(char) == Character.NON_SPACING_MARK.toInt() && current.isNotEmpty()) {
                if (char == COMBINING_BREVE && current.last() == 'и') current.setCharAt(current.lastIndex, 'й')
                lengths[lengths.lastIndex] = lengths.last() + 1
                continue
            }
            val folded = SearchText.foldChar(char)
            if (folded == null) {
                flush()
                continue
            }
            if (current.isEmpty()) start = index
            current.append(folded)
            lengths += 1
        }
        flush()
        this.words = words
    }

    fun highlights(queryWords: List<String>): List<SearchRange> = words.mapNotNull { word ->
        val matched = queryWords.filter { word.text.startsWith(it) }.maxOfOrNull { it.length }
        if (matched == null || matched == 0) return@mapNotNull null
        SearchRange(word.start, word.start + word.lengths.take(matched).sum())
    }

    private companion object {
        const val COMBINING_BREVE = '̆'
    }
}

object KeyboardLayout {
    private const val LATIN = "qwertyuiop[]asdfghjkl;'zxcvbnm,.`"
    private const val CYRILLIC = "йцукенгшщзхъфывапролджэячсмитьбюё"

    private val toCyrillic: Map<Char, Char> = LATIN.zip(CYRILLIC).toMap()
    private val toLatin: Map<Char, Char> = CYRILLIC.zip(LATIN).toMap()

    fun switched(text: String): String {
        val lower = text.lowercase(Locale.ROOT)
        val latin = lower.count { it.isLetter() && it in toCyrillic }
        val cyrillic = lower.count { it in toLatin }
        val map = if (latin >= cyrillic) toCyrillic else toLatin
        return buildString(lower.length) { for (char in lower) append(map[char] ?: char) }
    }
}

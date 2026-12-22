package org.bonchhub.community.feature.teacherchats.domain

import androidx.compose.runtime.Immutable
import java.text.Normalizer
import java.util.Locale

@Immutable
class PersonName private constructor(
    val surname: String,
    val initials: List<Char>,
    val givenNames: List<String>,
) {
    fun isSamePerson(other: PersonName): Boolean {
        if (normalize(surname) != normalize(other.surname)) return false
        if (initials.isEmpty() || other.initials.isEmpty()) return false
        return initials.zip(other.initials).all { (a, b) -> normalize(a.toString()) == normalize(b.toString()) }
    }

    val shortDisplay: String
        get() = if (initials.isEmpty()) {
            surname
        } else {
            "$surname " + initials.joinToString("") { "${it.uppercaseChar()}." }
        }

    val fullDisplay: String
        get() = if (givenNames.isEmpty()) shortDisplay else (listOf(surname) + givenNames).joinToString(" ")

    val completeness: Int get() = givenNames.size * 2 + initials.size

    override fun equals(other: Any?): Boolean =
        other is PersonName && surname == other.surname && initials == other.initials &&
            givenNames == other.givenNames

    override fun hashCode(): Int = (surname.hashCode() * 31 + initials.hashCode()) * 31 + givenNames.hashCode()

    override fun toString(): String = fullDisplay

    companion object {
        fun parse(raw: String): PersonName? {
            val tokens = tokens(raw)
            val first = tokens.firstOrNull() ?: return null
            val surnameIndex = when {
                first.length >= 2 -> 0
                tokens.last().length >= 2 -> tokens.lastIndex
                else -> return null
            }
            val rest = tokens.filterIndexed { index, _ -> index != surnameIndex }
            return PersonName(
                surname = tokens[surnameIndex],
                initials = rest.take(2).map { it.first() },
                givenNames = if (rest.isNotEmpty() && rest.all { it.length >= 2 }) rest.take(2) else emptyList(),
            )
        }

        fun normalize(value: String): String =
            Normalizer.normalize(value.lowercase(RussianLocale), Normalizer.Form.NFD)
                .replace(CombiningMarks, "")
                .replace('ё', 'е')

        private fun tokens(raw: String): List<String> {
            val words = raw.split(Separators).filter { it.isNotEmpty() }
            if (words.isEmpty()) return emptyList()
            if (!words.all { word -> word.all { it.isLetter() || it == '-' } }) return emptyList()
            return words
        }

        private val RussianLocale = Locale.forLanguageTag("ru-RU")
        private val Separators = Regex("[\\s.,]+")
        private val CombiningMarks = Regex("\\p{Mn}+")
    }
}

@Immutable
data class GroupFileSenderFilter(val person: PersonName) {
    val title: String get() = person.shortDisplay

    fun matches(sender: String): Boolean = PersonName.parse(sender)?.let(person::isSamePerson) ?: false

    companion object {
        fun of(name: String): GroupFileSenderFilter? =
            PersonName.parse(name)?.takeIf { it.initials.isNotEmpty() }?.let(::GroupFileSenderFilter)

        const val MIN_SUGGESTION_QUERY_LENGTH = 2
    }
}

@Immutable
data class GroupFileSenderSuggestion(
    val filter: GroupFileSenderFilter,
    val title: String,
    val fileCount: Int,
    val avatarUrl: String?,
) {
    val key: String get() = "teacher:" + PersonName.normalize(filter.title)
}

fun groupFileSenderSuggestions(
    query: String,
    files: List<GroupFileItem>,
    directory: List<TeacherReference> = emptyList(),
    limit: Int = 3,
): List<GroupFileSenderSuggestion> {
    val needle = PersonName.normalize(query.trim().split(Whitespace).filter { it.isNotEmpty() }.joinToString(" "))
    if (needle.length < GroupFileSenderFilter.MIN_SUGGESTION_QUERY_LENGTH) return emptyList()

    class Person(var best: PersonName, var count: Int)

    val people = mutableListOf<Person>()
    for (file in files) {
        val person = PersonName.parse(file.sender)?.takeIf { it.initials.isNotEmpty() } ?: continue
        val known = people.firstOrNull { it.best.isSamePerson(person) }
        if (known == null) {
            people += Person(person, 1)
        } else {
            known.count += 1
            if (person.completeness > known.best.completeness) known.best = person
        }
    }

    val photos = directory.mapNotNull { teacher ->
        PersonName.parse(teacher.fullName)?.takeIf { it.initials.isNotEmpty() }?.let { it to teacher.avatarUrl }
    }

    return people
        .filter { matchesSuggestion(it.best, needle) }
        .sortedWith(compareByDescending<Person> { it.count }.thenBy { it.best.surname })
        .take(limit)
        .map { person ->
            val faces = photos.filter { (name, _) -> name.isSamePerson(person.best) }
            GroupFileSenderSuggestion(
                filter = GroupFileSenderFilter(person.best),
                title = person.best.fullDisplay,
                fileCount = person.count,
                avatarUrl = faces.singleOrNull()?.second,
            )
        }
}

private fun matchesSuggestion(person: PersonName, needle: String): Boolean {
    val surname = PersonName.normalize(person.surname)
    if (surname.startsWith(needle)) return true
    val firstName = person.givenNames.firstOrNull()?.let(PersonName::normalize) ?: return false
    return firstName.startsWith(needle) || "$surname $firstName".startsWith(needle)
}

private val Whitespace = Regex("\\s+")

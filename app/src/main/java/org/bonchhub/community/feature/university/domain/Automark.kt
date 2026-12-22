package org.bonchhub.community.feature.university.domain

import androidx.compose.runtime.Immutable

@Immutable
data class AutomarkRule(val subject: String, val type: String? = null)

@Immutable
data class AutomarkConfig(
    val isEnabled: Boolean = false,
    val rules: List<AutomarkRule> = emptyList(),
)

@Immutable
data class CabinetSubject(
    val name: String,
    val types: List<String> = emptyList(),
)

@Immutable
data class SubjectSelection(
    val everyLesson: Boolean = false,
    val types: Set<String> = emptySet(),
) {
    val isEmpty: Boolean get() = !everyLesson && types.isEmpty()

    companion object {
        val None = SubjectSelection()
        val EveryLesson = SubjectSelection(everyLesson = true)
    }
}

@Immutable
data class AutomarkSubject(
    val name: String,
    val types: List<String>,
    val selection: SubjectSelection,
)

fun List<AutomarkRule>.selectionFor(subject: String): SubjectSelection {
    val key = automarkKey(subject)
    val own = filter { automarkKey(it.subject) == key }
    return when {
        own.isEmpty() -> SubjectSelection.None
        own.any { it.type == null } -> SubjectSelection.EveryLesson
        else -> SubjectSelection(types = own.mapNotNull { it.type }.toSet())
    }
}

fun List<AutomarkRule>.withSelection(
    subject: String,
    selection: SubjectSelection,
): List<AutomarkRule> {
    val key = automarkKey(subject)
    val others = filterNot { automarkKey(it.subject) == key }
    val own = when {
        selection.everyLesson -> listOf(AutomarkRule(subject))
        else -> selection.types.sorted().map { AutomarkRule(subject, it) }
    }
    return (others + own).sortedWith(compareBy({ it.subject }, { it.type.orEmpty() }))
}

fun buildAutomarkSubjects(
    catalog: List<CabinetSubject>,
    rules: List<AutomarkRule>,
    keeping: Collection<String> = emptyList(),
): List<AutomarkSubject> {
    val types = linkedMapOf<String, MutableList<String>>()
    val names = linkedMapOf<String, String>()

    fun remember(subject: String, type: String?) {
        val key = automarkKey(subject)
        if (key.isEmpty()) return
        names.putIfAbsent(key, subject.trim())
        val known = types.getOrPut(key) { mutableListOf() }
        if (type != null && type.isNotBlank() && known.none { automarkKey(it) == automarkKey(type) }) {
            known += type.trim()
        }
    }

    catalog.forEach { subject ->
        remember(subject.name, null)
        subject.types.forEach { remember(subject.name, it) }
    }
    keeping.forEach { remember(it, null) }
    rules.forEach { remember(it.subject, it.type) }

    return names.map { (key, name) ->
        val offered = types[key].orEmpty().sortedBy(::automarkTypeRank)
        AutomarkSubject(
            name = name,
            types = offered,
            selection = rules.selectionFor(name).asOfferedBy(offered),
        )
    }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
}

private fun automarkTypeRank(type: String): Int {
    val key = automarkKey(type)
    return when {
        "лекц" in key -> 0
        "практ" in key -> 1
        "лаб" in key -> 2
        "семинар" in key -> 3
        else -> 4
    }
}

private fun SubjectSelection.asOfferedBy(offered: List<String>): SubjectSelection =
    if (everyLesson) {
        this
    } else {
        SubjectSelection(
            types = types.mapNotNullTo(mutableSetOf()) { chosen ->
                offered.firstOrNull { automarkKey(it) == automarkKey(chosen) }
            },
        )
    }

internal fun automarkKey(value: String): String =
    value.lowercase().replace('ё', 'е').trim().replace(WHITESPACE, " ")

private val WHITESPACE = Regex("\\s+")

package org.bonchhub.community.feature.teachers.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.search.SearchQuery
import org.bonchhub.community.core.search.filterBySearch

@Immutable
data class TeacherDepartment(
    val id: String,
    val title: String,
    val abbreviation: String?,
) {
    val shortTitle: String get() = abbreviation ?: title

    enum class Kind {
        DEPARTMENT,

        BASE_DEPARTMENT,

        OTHER,
    }

    val kind: Kind
        get() = when {
            title.startsWith("Кафедра") -> Kind.DEPARTMENT
            title.startsWith("Базовая кафедра") -> Kind.BASE_DEPARTMENT
            else -> Kind.OTHER
        }

    fun matches(query: String): Boolean = SearchQuery.of(query).matches(title, abbreviation)

    companion object {
        fun of(raw: String?): TeacherDepartment? {
            val normalized = raw?.trim()?.split(Whitespace)?.filter { it.isNotEmpty() }
                ?.joinToString(" ")
                ?.takeIf { it.isNotEmpty() }
                ?: return null
            val (title, abbreviation) = splitAbbreviation(normalized)
            return TeacherDepartment(
                id = normalized,
                title = normalizedCase(title),
                abbreviation = abbreviation,
            )
        }

        private fun splitAbbreviation(name: String): Pair<String, String?> {
            val open = name.lastIndexOf('(')
            if (!name.endsWith(")") || open < 0) return name to null
            val inner = name.substring(open + 1, name.length - 1).trim()
            val title = name.substring(0, open).trim()
            if (title.isEmpty() || inner.isEmpty() || inner.length > MAX_ABBREVIATION_LENGTH ||
                inner.none { it.isUpperCase() }
            ) {
                return name to null
            }
            return title to inner
        }

        private fun normalizedCase(title: String): String {
            if (!title.startsWith(DEPARTMENT_PREFIX)) return title
            val rest = title.substring(DEPARTMENT_PREFIX.length)
            val first = rest.firstOrNull() ?: return title
            if (!first.isUpperCase() || rest.getOrNull(1)?.isLowerCase() != true) return title
            return DEPARTMENT_PREFIX + first.lowercaseChar() + rest.substring(1)
        }
    }
}

@Immutable
data class TeacherDepartmentCatalog(
    val entries: List<Entry>,
    val knownCount: Int,
    val totalCount: Int,
) {
    @Immutable
    data class Entry(val department: TeacherDepartment, val teacherCount: Int)

    @Immutable
    data class Section(val kind: TeacherDepartment.Kind, val entries: List<Entry>)

    val isEmpty: Boolean get() = entries.isEmpty()

    fun sections(query: String): List<Section> {
        val matching = entries.filterBySearch(SearchQuery.of(query)) {
            listOf(it.department.title, it.department.abbreviation)
        }
        return TeacherDepartment.Kind.entries.mapNotNull { kind ->
            matching.filter { it.department.kind == kind }
                .takeIf { it.isNotEmpty() }
                ?.let { Section(kind, it) }
        }
    }

    fun entry(id: String): Entry? = entries.firstOrNull { it.department.id == id }

    companion object {
        val Empty = TeacherDepartmentCatalog(emptyList(), knownCount = 0, totalCount = 0)

        fun of(teachers: List<TeacherProfile>): TeacherDepartmentCatalog {
            val counts = LinkedHashMap<String, Entry>()
            var known = 0
            for (teacher in teachers) {
                val department = TeacherDepartment.of(teacher.department) ?: continue
                known++
                val entry = counts[department.id]
                counts[department.id] = Entry(department, (entry?.teacherCount ?: 0) + 1)
            }
            return TeacherDepartmentCatalog(
                entries = counts.values.sortedBy { it.department.title.searchFolded() },
                knownCount = known,
                totalCount = teachers.size,
            )
        }
    }
}

fun List<TeacherProfile>.inDepartment(departmentId: String?): List<TeacherProfile> =
    if (departmentId == null) this else filter { TeacherDepartment.of(it.department)?.id == departmentId }

private fun String.searchFolded(): String = lowercase().replace('ё', 'е')

private val Whitespace = Regex("\\s+")

private const val DEPARTMENT_PREFIX = "Кафедра "

private const val MAX_ABBREVIATION_LENGTH = 16

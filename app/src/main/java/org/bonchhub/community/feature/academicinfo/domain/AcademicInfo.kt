package org.bonchhub.community.feature.academicinfo.domain

import androidx.compose.runtime.Immutable
import java.time.Instant

enum class AcademicField(val wire: String) {
    GROUP("group"),
    COURSE("course"),
    FACULTY("faculty");

    companion object {
        fun fromWire(key: String): AcademicField? = entries.firstOrNull { it.wire == key }
    }
}

@Immutable
data class AcademicEntry(val field: AcademicField, val value: String)

fun academicValuesOf(wire: Map<String, String?>?): Map<AcademicField, String> = buildMap {
    wire.orEmpty().forEach { (key, raw) ->
        val field = AcademicField.fromWire(key) ?: return@forEach
        val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return@forEach
        put(field, value)
    }
}

fun academicEntriesOf(values: Map<AcademicField, String>): List<AcademicEntry> =
    AcademicField.entries.mapNotNull { field -> values[field]?.let { AcademicEntry(field, it) } }

@Immutable
data class AcademicInfo(
    val values: Map<AcademicField, String>,
    val visibleFields: Set<AcademicField>,
    val syncedAt: Instant?,
) {
    val publicEntries: List<AcademicEntry>
        get() = academicEntriesOf(values).filter { it.field in visibleFields }

    fun isVisible(field: AcademicField): Boolean = field in visibleFields && values[field] != null
}

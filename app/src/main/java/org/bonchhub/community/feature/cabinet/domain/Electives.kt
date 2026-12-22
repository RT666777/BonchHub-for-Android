package org.bonchhub.community.feature.cabinet.domain

import androidx.compose.runtime.Immutable
import java.time.LocalDateTime

enum class ElectivesStatus { OPEN, UPCOMING, CLOSED, UNKNOWN }

@Immutable
data class Electives(
    val group: String,
    val terms: List<ElectiveTerm>,
    val notice: String,
    val status: ElectivesStatus,
    val startsAt: LocalDateTime?,
    val endsAt: LocalDateTime?,
    val blocks: List<ElectiveBlock>,
) {
    val hasPage: Boolean get() = blocks.isNotEmpty() || terms.isNotEmpty()
    val isEmpty: Boolean get() = !hasPage && notice.isEmpty()

    fun statusAt(now: LocalDateTime): ElectivesStatus = when {
        endsAt != null && endsAt.isBefore(now) -> ElectivesStatus.CLOSED
        status == ElectivesStatus.UPCOMING && startsAt != null && !startsAt.isAfter(now) ->
            if (endsAt != null) ElectivesStatus.OPEN else ElectivesStatus.UNKNOWN
        else -> status
    }
}

@Immutable
data class ElectiveTerm(val value: String, val label: String, val isSelected: Boolean)

@Immutable
data class ElectiveBlock(val title: String, val electives: List<Elective>)

@Immutable
data class Elective(
    val index: String,
    val name: String,
    val shortName: String,
    val department: String,
    val priority: String,
    val note: String,
)

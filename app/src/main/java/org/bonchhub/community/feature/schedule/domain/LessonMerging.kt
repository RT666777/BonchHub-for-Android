package org.bonchhub.community.feature.schedule.domain

import org.bonchhub.community.feature.schedule.domain.model.Lesson

fun List<Lesson>.mergeSubgroupDuplicates(): List<Lesson> =
    groupBy { it.slotKey() }.map { (_, duplicates) ->
        val first = duplicates.first()
        if (duplicates.size == 1) {
            first
        } else {
            first.copy(
                teachers = duplicates.flatMap { it.teachers }.distinct(),
                rooms = duplicates.flatMap { it.rooms }.distinct(),
            )
        }
    }

internal fun Lesson.slotKey(): SlotKey = SlotKey(
    date = date.toString(),
    pairNumber = pairNumber,
    subject = cleanSubject.lowercase(),
    type = type.name,
)

internal data class SlotKey(
    val date: String,
    val pairNumber: String,
    val subject: String,
    val type: String,
)

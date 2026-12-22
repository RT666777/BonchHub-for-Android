package org.bonchhub.community.feature.teacherchats.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.designsystem.component.BubblePosition
import org.bonchhub.community.core.time.UniversityZone
import java.time.LocalDate

sealed interface TeacherTimelineItem {
    val key: String

    @Immutable
    data class DayHeader(val date: LocalDate?) : TeacherTimelineItem {
        override val key: String get() = "day-${date ?: "unknown"}"
    }

    @Immutable
    data class Letter(
        val letter: TeacherLetter,
        val position: BubblePosition,
        val showsMeta: Boolean,
    ) : TeacherTimelineItem {
        override val key: String get() = "${letter.box.wireName}-${letter.id}"
    }
}

fun buildTeacherThreadTimeline(letters: List<TeacherLetter>): List<TeacherTimelineItem> {
    if (letters.isEmpty()) return emptyList()

    val items = ArrayList<TeacherTimelineItem>(letters.size + 4)
    var previousDate: LocalDate? = null
    var headerWritten = false

    letters.forEachIndexed { index, letter ->
        val date = letter.sentAt?.atZone(UniversityZone)?.toLocalDate()
        if (!headerWritten || date != previousDate) {
            items += TeacherTimelineItem.DayHeader(date)
            previousDate = date
            headerWritten = true
        }

        val continuesPrevious = letters.getOrNull(index - 1)?.let { groupsWith(it, letter) } == true
        val continuedByNext = letters.getOrNull(index + 1)?.let { groupsWith(letter, it) } == true

        items += TeacherTimelineItem.Letter(
            letter = letter,
            position = when {
                !continuesPrevious && !continuedByNext -> BubblePosition.SINGLE
                !continuesPrevious -> BubblePosition.FIRST
                !continuedByNext -> BubblePosition.LAST
                else -> BubblePosition.MIDDLE
            },
            showsMeta = !continuedByNext,
        )
    }

    return items
}

private fun groupsWith(previous: TeacherLetter, next: TeacherLetter): Boolean {
    if (previous.box != next.box) return false
    val previousDate = previous.sentAt?.atZone(UniversityZone)?.toLocalDate()
    val nextDate = next.sentAt?.atZone(UniversityZone)?.toLocalDate()
    return previousDate == nextDate
}

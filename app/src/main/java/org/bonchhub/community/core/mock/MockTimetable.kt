package org.bonchhub.community.core.mock

import org.bonchhub.community.core.time.STUDY_DAYS_PER_WEEK
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

data class MockPair(
    val slot: MockBellSlot,
    val subject: String,
    val type: String,
    val teacher: String,
    val room: String,
    val isTimeless: Boolean,
)

data class MockBellSlot(val number: Int, val start: LocalTime, val end: LocalTime) {
    val printedStart: String get() = start.format(HOURS)
    val printedEnd: String get() = end.format(HOURS)

    val cabinetTime: String get() = "$number (${start.format(CABINET_HOURS)}-${end.format(CABINET_HOURS)})"
}

@Singleton
class MockTimetable @Inject constructor(
    private val university: MockUniversitySource,
) {
    suspend fun day(groupId: String, date: LocalDate): List<MockPair> {
        if (date.dayOfWeek == DayOfWeek.SUNDAY) return emptyList()
        val catalog = university.catalog()
        require(catalog.groupName(groupId) != null) { "Unknown group id: $groupId" }

        val random = seededRandom(groupId, date.toEpochDay())
        val isSaturday = date.dayOfWeek == DayOfWeek.SATURDAY

        val pairCount = when {
            isSaturday -> random.nextInt(0, 3)
            random.nextInt(100) < FREE_WEEKDAY_PERCENT -> 0
            else -> random.nextInt(2, 5)
        }
        if (pairCount == 0) return emptyList()

        val isExamDay = !isSaturday && random.nextInt(100) < EXAM_DAY_PERCENT
        val firstSlot = random.nextInt(0, BELL_SCHEDULE.size - pairCount)
        val subjects = catalog.subjects.shuffled(random)

        return List(pairCount) { index ->
            val subject = subjects[index % subjects.size]
            MockPair(
                slot = BELL_SCHEDULE[firstSlot + index],
                subject = subject.subject,
                type = if (isExamDay) EXAM_TYPE else subject.types.random(random),
                teacher = subject.teachers.random(random),
                room = catalog.rooms.random(random),
                isTimeless = isExamDay && random.nextInt(100) < TIMELESS_SESSION_PERCENT,
            )
        }
    }

    suspend fun week(groupId: String, weekStart: LocalDate): List<Pair<LocalDate, List<MockPair>>> =
        List(STUDY_DAYS_PER_WEEK) { offset ->
            val date = weekStart.plusDays(offset.toLong())
            date to day(groupId, date)
        }

    private companion object {
        const val FREE_WEEKDAY_PERCENT = 8
        const val EXAM_DAY_PERCENT = 10
        const val TIMELESS_SESSION_PERCENT = 20
        const val EXAM_TYPE = "Зачет/Экзамен"

        val BELL_SCHEDULE = listOf(
            MockBellSlot(1, LocalTime.of(9, 0), LocalTime.of(10, 35)),
            MockBellSlot(2, LocalTime.of(10, 45), LocalTime.of(12, 20)),
            MockBellSlot(3, LocalTime.of(13, 0), LocalTime.of(14, 35)),
            MockBellSlot(4, LocalTime.of(14, 45), LocalTime.of(16, 20)),
            MockBellSlot(5, LocalTime.of(16, 30), LocalTime.of(18, 5)),
            MockBellSlot(6, LocalTime.of(18, 15), LocalTime.of(19, 50)),
        )
    }
}

private val HOURS: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private val CABINET_HOURS: DateTimeFormatter = DateTimeFormatter.ofPattern("H:mm")

package org.bonchhub.community.feature.schedule.data.remote

import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.mock.seededRandom
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.STUDY_DAYS_PER_WEEK
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.core.time.startOfStudyWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MockScheduleChangesRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val clock: AppClock,
) : ScheduleChangesRemoteDataSource {
    override suspend fun fetchChanges(groupId: String): ScheduleChangesDto {
        university.simulateNetworkLatency()
        val catalog = university.catalog()
        require(catalog.groupName(groupId) != null) { "Unknown group id: $groupId" }

        val thisWeek = clock.today().startOfStudyWeek()
        val random = seededRandom("schedule-changes", groupId, thisWeek.toEpochDay())
        val subjects = catalog.subjects.shuffled(random)
        val rooms = catalog.rooms.shuffled(random)

        val ahead = thisWeek.plusWeeks(1)
        val behind = thisWeek.minusWeeks(1)

        val replaced = subjects[0]
        val arriving = subjects[1]
        val cancelled = subjects[2]
        val split = subjects[3]
        val relocated = subjects[4]
        val swappedOut = subjects[5]
        val swappedIn = subjects[6]

        return ScheduleChangesDto(
            changes = listOf(
                removal(
                    weekDate = ahead,
                    dayIndex = 1,
                    pair = 2,
                    subject = replaced.subject,
                    teacher = replaced.teachers.first(),
                    room = rooms[0],
                    type = replaced.types.first(),
                    detectedAt = clock.now().minusHours(3),
                ),
                addition(
                    weekDate = ahead,
                    dayIndex = 1,
                    pair = 2,
                    subject = replaced.subject,
                    teacher = replaced.teachers.last(),
                    room = rooms[1],
                    type = replaced.types.first(),
                    detectedAt = clock.now().minusHours(3),
                ),
                addition(
                    weekDate = ahead,
                    dayIndex = 3,
                    pair = 4,
                    subject = arriving.subject,
                    teacher = arriving.teachers.first(),
                    room = rooms[2],
                    type = arriving.types.last(),
                    detectedAt = clock.now().minusHours(3),
                ),
                removal(
                    weekDate = ahead,
                    dayIndex = 3,
                    pair = 1,
                    subject = cancelled.subject,
                    teacher = cancelled.teachers.first(),
                    room = rooms[3],
                    type = cancelled.types.first(),
                    detectedAt = clock.now().minusHours(3),
                ),
                substitution(
                    weekDate = ahead,
                    dayIndex = 4,
                    pair = 2,
                    before = swappedOut.subject to swappedOut.teachers.first(),
                    after = swappedIn.subject to swappedIn.teachers.first(),
                    rooms = rooms[8 % rooms.size] to rooms[9 % rooms.size],
                    type = swappedIn.types.first(),
                    detectedAt = clock.now().minusHours(3),
                ),
                removal(
                    weekDate = ahead,
                    dayIndex = 0,
                    pair = 1,
                    subject = relocated.subject,
                    teacher = relocated.teachers.first(),
                    room = rooms[6 % rooms.size],
                    type = relocated.types.first(),
                    detectedAt = clock.now().minusHours(3),
                ),
                addition(
                    weekDate = ahead,
                    dayIndex = 2,
                    pair = 3,
                    subject = relocated.subject,
                    teacher = relocated.teachers.first(),
                    room = rooms[7 % rooms.size],
                    type = relocated.types.first(),
                    detectedAt = clock.now().minusHours(3),
                ),
                removal(
                    weekDate = behind,
                    dayIndex = 2,
                    pair = 3,
                    subject = split.subject,
                    teacher = split.teachers.first(),
                    room = rooms[4 % rooms.size],
                    type = "Лабораторная работа",
                    detectedAt = clock.now().minusDays(5),
                ),
                removal(
                    weekDate = behind,
                    dayIndex = 2,
                    pair = 3,
                    subject = split.subject,
                    teacher = split.teachers.last(),
                    room = rooms[5 % rooms.size],
                    type = "Лабораторная работа",
                    detectedAt = clock.now().minusDays(5),
                ),
            ),
        )
    }

    private fun removal(
        weekDate: LocalDate,
        dayIndex: Int,
        pair: Int,
        subject: String,
        teacher: String,
        room: String,
        type: String,
        detectedAt: LocalDateTime,
    ) = slot(weekDate, dayIndex, pair, detectedAt).copy(
        changeType = "removed",
        oldSubject = subject,
        oldTeacher = teacher,
        oldRoom = room,
        oldType = type,
    )

    private fun substitution(
        weekDate: LocalDate,
        dayIndex: Int,
        pair: Int,
        before: Pair<String, String>,
        after: Pair<String, String>,
        rooms: Pair<String, String>,
        type: String,
        detectedAt: LocalDateTime,
    ) = slot(weekDate, dayIndex, pair, detectedAt).copy(
        changeType = "modified",
        oldSubject = before.first,
        oldTeacher = before.second,
        oldRoom = rooms.first,
        oldType = type,
        newSubject = after.first,
        newTeacher = after.second,
        newRoom = rooms.second,
        newType = type,
    )

    private fun addition(
        weekDate: LocalDate,
        dayIndex: Int,
        pair: Int,
        subject: String,
        teacher: String,
        room: String,
        type: String,
        detectedAt: LocalDateTime,
    ) = slot(weekDate, dayIndex, pair, detectedAt).copy(
        changeType = "added",
        newSubject = subject,
        newTeacher = teacher,
        newRoom = room,
        newType = type,
    )

    private fun slot(
        weekDate: LocalDate,
        dayIndex: Int,
        pair: Int,
        detectedAt: LocalDateTime,
    ): ScheduleChangeResponse {
        require(dayIndex in 0 until STUDY_DAYS_PER_WEEK) { "Day index outside the study week" }
        val bell = BELL_SCHEDULE.getValue(pair)
        return ScheduleChangeResponse(
            weekDate = weekDate.toString(),
            dayIndex = dayIndex,
            pairNumber = pair.toString(),
            timeStart = bell.first,
            timeEnd = bell.second,
            detectedAt = DETECTED_AT.format(detectedAt.atZone(UniversityZone)),
        )
    }

    private companion object {
        val BELL_SCHEDULE = mapOf(
            1 to ("09:00" to "10:35"),
            2 to ("10:45" to "12:20"),
            3 to ("13:00" to "14:35"),
            4 to ("14:45" to "16:20"),
        )
        val DETECTED_AT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    }
}

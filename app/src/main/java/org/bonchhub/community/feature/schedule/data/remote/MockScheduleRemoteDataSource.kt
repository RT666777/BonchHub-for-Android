package org.bonchhub.community.feature.schedule.data.remote

import org.bonchhub.community.core.mock.MockPair
import org.bonchhub.community.core.mock.MockTimetable
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.mock.seededRandom
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MockScheduleRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val timetable: MockTimetable,
) : ScheduleRemoteDataSource {
    override suspend fun fetchFaculties(): List<FacultyDto> {
        university.simulateNetworkLatency()
        return university.catalog().faculties.map { faculty ->
            FacultyDto(
                name = faculty.facultyName,
                groups = faculty.groups.map { GroupDto(id = it.groupId, name = it.groupName) },
            )
        }
    }

    override suspend fun fetchWeek(groupId: String, weekStart: LocalDate): List<ScheduleDayDto> {
        university.simulateNetworkLatency()
        return publishedWeek(groupId, weekStart)
    }

    suspend fun publishedWeek(groupId: String, weekStart: LocalDate): List<ScheduleDayDto> =
        timetable.week(groupId, weekStart).map { (date, pairs) ->
            ScheduleDayDto(
                date = date.toString(),
                pairs = publish(groupId, date, pairs),
            )
        }

    private suspend fun publish(
        groupId: String,
        date: LocalDate,
        pairs: List<MockPair>,
    ): List<PairDto> {
        if (pairs.isEmpty()) return emptyList()
        val catalog = university.catalog()
        val random = seededRandom("subgroups", groupId, date.toEpochDay())

        return buildList {
            pairs.forEach { pair ->
                add(
                    PairDto(
                        pairNumber = pair.slot.number.toString(),
                        timeStart = if (pair.isTimeless) "" else pair.slot.printedStart,
                        timeEnd = if (pair.isTimeless) "" else pair.slot.printedEnd,
                        subject = pair.subject,
                        teacher = pair.teacher,
                        room = "${pair.room}; ${catalog.campusAddress}",
                        type = pair.type,
                    ),
                )

                val teachers = catalog.subjects
                    .firstOrNull { it.subject == pair.subject }
                    ?.teachers
                    .orEmpty()
                if (pair.type.contains("Лаборатор") && random.nextInt(100) < SUBGROUP_PERCENT) {
                    add(
                        last().copy(
                            teacher = teachers.randomOrNull(random) ?: pair.teacher,
                            room = "${catalog.rooms.random(random)}; ${catalog.campusAddress}",
                        ),
                    )
                }
            }
        }
    }

    private companion object {
        const val SUBGROUP_PERCENT = 35
    }
}

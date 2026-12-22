package org.bonchhub.community.feature.schedule.data.remote

import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.STUDY_DAYS_PER_WEEK
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RetrofitScheduleRemoteDataSource @Inject constructor(
    private val api: ScheduleApi,
    private val clock: AppClock,
) : ScheduleRemoteDataSource {
    private val assessments = ConcurrentHashMap<Int, Remembered>()
    private val assessmentLocks = ConcurrentHashMap<Int, Mutex>()

    override suspend fun fetchWeek(groupId: String, weekStart: LocalDate): List<ScheduleDayDto> =
        coroutineScope {
            val extras = groupId.toIntOrNull()?.let { group -> async { assessmentsOf(group) } }
            val week = timetableWeek(groupId, weekStart)
            val (exams, session) = extras?.await() ?: Assessments.None
            mergeAssessments(week, exams, session)
        }

    private suspend fun timetableWeek(groupId: String, weekStart: LocalDate): List<ScheduleDayDto> {
        val numericGroupId = requireNotNull(groupId.toIntOrNull()) {
            "Group id must be numeric to be asked for over the network, was \"$groupId\""
        }

        return api.schedule(ScheduleWeekRequest(group = numericGroupId, date = weekStart.toString()))
            .mapIndexedNotNull { index, day ->
                val dayNumber = day.day.takeIf { it in 1..DAYS_IN_WEEK } ?: (index + 1)
                if (dayNumber > STUDY_DAYS_PER_WEEK) return@mapIndexedNotNull null

                ScheduleDayDto(
                    date = weekStart.plusDays((dayNumber - 1).toLong()).toString(),
                    pairs = day.pairs.map { it.toDto() },
                )
            }
    }

    override suspend fun fetchFaculties(): List<FacultyDto> = api.facultyGroups().map { faculty ->
        FacultyDto(
            name = faculty.facultyName,
            groups = faculty.groups.map { group ->
                GroupDto(id = group.groupId.toString(), name = group.groupName)
            },
        )
    }

    private fun PairResponse.toDto() = PairDto(
        pairNumber = pairNumber.orEmpty(),
        timeStart = timeStart.orEmpty(),
        timeEnd = timeEnd.orEmpty(),
        subject = subject.orEmpty(),
        teacher = teacher.orEmpty(),
        room = room.orEmpty(),
        type = type.orEmpty(),
    )

    private suspend fun assessmentsOf(group: Int): Assessments =
        assessmentLocks.getOrPut(group) { Mutex() }.withLock {
            val now = clock.instant()
            assessments[group]
                ?.takeIf { Duration.between(it.at, now) < ASSESSMENT_FRESHNESS }
                ?.let { return@withLock it.value }

            val answer = coroutineScope {
                val exams = async { optional { api.exams(AssessmentRequest(group)) } }
                val session = async { optional { api.session(AssessmentRequest(group)) } }
                exams.await() to session.await()
            }
            val value = Assessments(
                exams = answer.first.orEmpty().dated(),
                session = answer.second.orEmpty().dated(),
            )
            if (answer.first != null && answer.second != null) {
                assessments[group] = Remembered(now, value)
            }
            value
        }

    private suspend fun <T> optional(request: suspend () -> T): T? = try {
        withTimeoutOrNull(ASSESSMENT_WAIT.toMillis()) { request() }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    private fun List<AssessmentResponse>.dated(): List<DatedPair> = mapNotNull { row ->
        val date = assessmentDateOf(row.date.orEmpty()) ?: return@mapNotNull null
        DatedPair(
            date = date,
            pair = PairDto(
                pairNumber = row.pairNumber.orEmpty(),
                timeStart = row.timeStart.orEmpty(),
                timeEnd = row.timeEnd.orEmpty(),
                subject = row.subject.orEmpty(),
                teacher = row.teacher.orEmpty(),
                room = row.room.orEmpty(),
                type = row.type.orEmpty(),
            ),
        )
    }

    private data class Assessments(val exams: List<DatedPair>, val session: List<DatedPair>) {
        companion object {
            val None = Assessments(emptyList(), emptyList())
        }
    }

    private class Remembered(val at: Instant, val value: Assessments)

    private companion object {
        const val DAYS_IN_WEEK = 7
        val ASSESSMENT_FRESHNESS: Duration = Duration.ofMinutes(5)

        val ASSESSMENT_WAIT: Duration = Duration.ofSeconds(8)
    }
}

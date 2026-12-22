package org.bonchhub.community.feature.recordbook.data

import org.bonchhub.community.core.lkdirect.LkAccess
import org.bonchhub.community.core.lkdirect.LkDirectCabinet
import org.bonchhub.community.core.lkdirect.LkPageParsers
import org.bonchhub.community.core.lkdirect.LkZachetkaRow
import org.bonchhub.community.core.network.CabinetRequest
import org.bonchhub.community.core.time.AppClock
import retrofit2.http.Body
import retrofit2.http.POST
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToLong

interface RecordBookApi {
    @POST("get_zachetka")
    suspend fun recordBook(@Body request: CabinetRequest): RecordBookDto
}

@Singleton
class RetrofitRecordBookRemoteDataSource @Inject constructor(
    private val api: RecordBookApi,
    private val access: LkAccess,
    private val cabinet: LkDirectCabinet,
    private val clock: AppClock,
) : RecordBookRemoteDataSource {
    override suspend fun fetchRecordBook(userId: String): RecordBookDto = access.perform(
        resource = "zachetka",
        server = { api.recordBook(CabinetRequest(userId)) },
        phone = { credentials -> recordBookOf(cabinet.zachetka(credentials), clock.instant()) },
        isStale = { access.isStale(it.isCached, it.updatedAt) },
    )
}

internal fun recordBookOf(rows: List<LkZachetkaRow>, now: Instant): RecordBookDto {
    val buckets = LinkedHashMap<Pair<Int, Int>, MutableList<LkZachetkaRow>>()
    rows.forEach { buckets.getOrPut(it.course to it.semester) { ArrayList() } += it }

    val semesters = buckets.keys
        .sortedWith(compareByDescending<Pair<Int, Int>> { it.first }.thenByDescending { it.second })
        .map { key ->
            val entries = buckets.getValue(key)
            RecordBookSemesterDto(
                course = key.first,
                semester = key.second,
                entries = entries.map { row ->
                    RecordBookEntryDto(
                        name = row.name,
                        hours = row.hours,
                        control = row.control,
                        grade = row.grade,
                        gradeValue = row.gradeValue,
                        teachers = row.teachers.map { RecordBookTeacherDto(name = it, teacherId = null) },
                        date = row.date,
                    )
                },
                averageGrade = roundedMean(entries.mapNotNull { it.gradeValue }),
            )
        }
    val all = semesters.flatMap { semester -> semester.entries.mapNotNull { it.gradeValue } }
    return RecordBookDto(
        semesters = semesters,
        averageGrade = roundedMean(all),
        gradedCount = all.size,
        isCached = false,
        updatedAt = LkPageParsers.timestamp(now),
    )
}

private fun roundedMean(values: List<Int>): Double? {
    if (values.isEmpty()) return null
    return (values.sum().toDouble() / values.size * 100).roundToLong() / 100.0
}

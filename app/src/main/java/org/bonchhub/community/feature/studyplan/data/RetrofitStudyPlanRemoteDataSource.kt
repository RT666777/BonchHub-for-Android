package org.bonchhub.community.feature.studyplan.data

import org.bonchhub.community.core.lkdirect.LkAccess
import org.bonchhub.community.core.lkdirect.LkDirectCabinet
import org.bonchhub.community.core.lkdirect.LkPageParsers
import org.bonchhub.community.core.lkdirect.LkStudyPlanRow
import org.bonchhub.community.core.network.CabinetRequest
import org.bonchhub.community.core.time.AppClock
import retrofit2.http.Body
import retrofit2.http.POST
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

interface StudyPlanApi {
    @POST("get_study_plan")
    suspend fun studyPlan(@Body request: CabinetRequest): StudyPlanDto
}

@Singleton
class RetrofitStudyPlanRemoteDataSource @Inject constructor(
    private val api: StudyPlanApi,
    private val access: LkAccess,
    private val cabinet: LkDirectCabinet,
    private val clock: AppClock,
) : StudyPlanRemoteDataSource {
    override suspend fun fetchStudyPlan(userId: String): StudyPlanDto = access.perform(
        resource = "study_plan",
        server = { api.studyPlan(CabinetRequest(userId)) },
        phone = { credentials -> studyPlanOf(cabinet.studyPlan(credentials), clock.instant()) },
        isStale = { access.isStale(it.isCached, it.updatedAt) },
    )
}

internal fun studyPlanOf(rows: List<LkStudyPlanRow>, now: Instant): StudyPlanDto {
    val buckets = LinkedHashMap<Pair<Int, Int>, MutableList<StudyPlanSubjectDto>>()
    for (row in rows) {
        buckets.getOrPut(row.course to row.semester) { ArrayList() } += StudyPlanSubjectDto(
            code = row.code,
            name = row.name,
            hoursTotal = row.hoursTotal,
            hoursAudit = row.hoursAudit,
            exam = row.exam,
            zachet = row.zachet,
            zachetWithGrade = row.zachetWithGrade,
            courseProject = row.courseProject,
            courseWork = row.courseWork,
        )
    }
    return StudyPlanDto(
        groupId = null,
        updatedAt = LkPageParsers.timestamp(now),
        semesters = buckets.keys
            .sortedWith(compareBy<Pair<Int, Int>> { it.first }.thenBy { it.second })
            .map { key -> StudyPlanSemesterDto(course = key.first, semester = key.second, subjects = buckets.getValue(key)) },
        isCached = false,
    )
}

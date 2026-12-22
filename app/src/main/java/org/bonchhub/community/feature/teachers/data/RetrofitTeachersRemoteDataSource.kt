package org.bonchhub.community.feature.teachers.data

import org.bonchhub.community.core.time.AppClock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import javax.inject.Inject
import javax.inject.Singleton

interface TeachersApi {
    @GET("get_teachers_summary")
    suspend fun directory(): List<TeacherSummaryResponse>

    @POST("get_teacher_full_name")
    suspend fun teachersByName(@Body request: TeacherSearchRequest): List<TeacherResponse>

    @POST("get_teacher_details")
    suspend fun details(@Body request: TeacherDetailsRequest): TeacherResponse

    @POST("get_teacher_schedule")
    suspend fun schedule(@Body request: TeacherScheduleRequest): List<TeacherScheduleDayResponse>

    @POST("get_group_teachers")
    suspend fun groupTeachers(@Body request: GroupTeachersRequest): GroupTeachersResponse
}

@Serializable
data class TeacherResponse(
    val id: Int,
    @SerialName("full_name") val fullName: String = "",
    val photo: String? = null,
    val photos: List<String> = emptyList(),
    val description: String? = null,
    val rating: Double? = null,
    @SerialName("reviews_count") val reviewsCount: Int = 0,
    val reviews: List<TeacherReviewResponse> = emptyList(),
    val phone: String? = null,
    val email: String? = null,
    val department: String? = null,
    val disciplines: String? = null,
    @SerialName("ai_summary") val aiSummary: TeacherAiSummaryResponse? = null,
)

@Serializable
data class TeacherAiSummaryResponse(
    val text: String = "",
    @SerialName("reviews_count") val reviewsCount: Int = 0,
    @SerialName("tags_count") val tagsCount: Int = 0,
    @SerialName("generated_at") val generatedAt: String? = null,
)

@Serializable
data class TeacherSummaryResponse(
    val id: Int,
    @SerialName("full_name") val fullName: String = "",
    val department: String? = null,
    val photo: String? = null,
    val rating: Double? = null,
    @SerialName("reviews_count") val reviewsCount: Int = 0,
)

@Serializable
data class TeacherReviewResponse(
    val id: Int = 0,
    @SerialName("review_date") val reviewDate: String? = null,
    @SerialName("review_text") val reviewText: String? = null,
    val author: String? = null,
    val stars: Int? = null,
    @SerialName("edited_at") val editedAt: String? = null,
)

@Serializable
data class TeacherDetailsRequest(@SerialName("teacher_id") val teacherId: Int)

@Serializable
data class TeacherSearchRequest(@SerialName("short_name") val shortName: String)

@Serializable
data class TeacherScheduleRequest(
    @SerialName("teacher_id") val teacherId: Int,
    val date: String? = null,
)

@Serializable
data class TeacherScheduleDayResponse(
    val date: String = "",
    val pairs: List<TeacherSchedulePairResponse> = emptyList(),
)

@Serializable
data class TeacherSchedulePairResponse(
    @SerialName("pair_number") val pairNumber: String = "",
    @SerialName("time_start") val timeStart: String = "",
    @SerialName("time_end") val timeEnd: String = "",
    val subject: String = "",
    val room: String = "",
    val type: String = "",
    @SerialName("group_id") val groupId: Int? = null,
    @SerialName("group_name") val groupName: String? = null,
)

@Serializable
data class GroupTeachersRequest(val group: Int)

@Serializable
data class GroupTeachersResponse(
    @SerialName("group_id") val groupId: Int = 0,
    val teachers: List<GroupTeacherResponse> = emptyList(),
)

@Serializable
data class GroupTeacherResponse(
    @SerialName("teacher_id") val teacherId: Int,
    val subjects: List<String> = emptyList(),
    @SerialName("lessons_count") val lessonsCount: Int = 0,
)

@Singleton
class RetrofitTeachersRemoteDataSource @Inject constructor(
    private val api: TeachersApi,
    private val clock: AppClock,
) : TeachersRemoteDataSource {
    override suspend fun fetchDirectory(): TeacherDirectoryDto =
        TeacherDirectoryDto(
            teachers = api.directory().map { teacher ->
                TeacherSummaryDto(
                    id = teacher.id,
                    fullName = teacher.fullName,
                    department = teacher.department.orEmpty(),
                    photo = teacher.photo,
                    subjects = emptyList(),
                    rating = teacher.rating ?: 0.0,
                    reviewsCount = teacher.reviewsCount,
                )
            },
        )

    override suspend fun fetchTeachersByName(shortName: String): TeacherDirectoryDto =
        TeacherDirectoryDto(
            teachers = api.teachersByName(TeacherSearchRequest(shortName)).map { it.toSummary() },
        )

    override suspend fun fetchDetails(teacherId: Int): TeacherDetailsDto {
        val teacher = api.details(TeacherDetailsRequest(teacherId))
        return TeacherDetailsDto(
            teacher = teacher.toSummary(),
            about = teacher.description,
            phone = teacher.phone,
            email = teacher.email,
            reviews = teacher.reviews.map { review ->
                TeacherReviewDto(
                    id = review.id,
                    author = review.author.orEmpty(),
                    stars = review.stars ?: 0,
                    date = review.reviewDate.toIsoDate(),
                    text = review.reviewText.orEmpty(),
                    isEdited = review.editedAt != null,
                )
            },
            aiSummary = teacher.aiSummary?.let { summary ->
                TeacherAiSummaryDto(
                    text = summary.text,
                    reviewsCount = summary.reviewsCount,
                    tagsCount = summary.tagsCount,
                    generatedAt = summary.generatedAt,
                )
            },
        )
    }

    override suspend fun fetchTeacherLessons(teacherId: Int): TeacherLessonsDto {
        val days = api.schedule(
            TeacherScheduleRequest(teacherId = teacherId, date = clock.today().toString()),
        )
        return TeacherLessonsDto(
            lessons = days.flatMap { day ->
                day.pairs.map { pair ->
                    TeacherLessonDto(
                        date = day.date,
                        subject = pair.subject,
                        type = pair.type,
                        pairNumber = pair.pairNumber,
                        groupId = pair.groupId,
                        groupName = pair.groupName.orEmpty(),
                        room = pair.room,
                        timeStart = pair.timeStart,
                        timeEnd = pair.timeEnd,
                    )
                }
            },
        )
    }

    override suspend fun fetchGroupTeachers(groupId: String): GroupTeachersDto {
        val numericGroupId = requireNotNull(groupId.toIntOrNull()) {
            "Group id must be numeric to be asked for over the network, was \"$groupId\""
        }

        val response = api.groupTeachers(GroupTeachersRequest(numericGroupId))
        return GroupTeachersDto(
            groupId = response.groupId.toString(),
            teachers = response.teachers.map {
                GroupTeacherLinkDto(
                    teacherId = it.teacherId,
                    subjects = it.subjects,
                    lessonsCount = it.lessonsCount,
                )
            },
        )
    }

    private fun TeacherResponse.toSummary() = TeacherSummaryDto(
        id = id,
        fullName = fullName,
        department = department.orEmpty(),
        photo = photo ?: photos.firstOrNull(),
        subjects = disciplines.orEmpty()
            .split(DISCIPLINE_SEPARATOR)
            .map { it.trim() }
            .filter { it.isNotEmpty() },
        rating = rating ?: 0.0,
        reviewsCount = reviewsCount,
    )

    private companion object {
        const val DISCIPLINE_SEPARATOR = ";"
    }
}

private fun String?.toIsoDate(): String =
    this?.trim()?.substringBefore(' ')?.substringBefore('T').orEmpty()

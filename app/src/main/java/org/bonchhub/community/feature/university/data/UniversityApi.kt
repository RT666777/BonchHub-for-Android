package org.bonchhub.community.feature.university.data

import org.bonchhub.community.core.lkdirect.LkAccess
import org.bonchhub.community.core.lkdirect.LkDirectCabinet
import org.bonchhub.community.core.network.CabinetRequest
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.http.Body
import retrofit2.http.POST
import javax.inject.Inject
import javax.inject.Singleton

interface UniversityApi {
    @POST("automark_status")
    suspend fun automarkStatus(@Body request: AutomarkStatusRequest): AutomarkStatusDto

    @POST("update_automark")
    suspend fun updateAutomark(@Body request: UpdateAutomarkRequest)

    @POST("update_automark_subjects")
    suspend fun updateAutomarkSubjects(@Body request: UpdateAutomarkSubjectsRequest)

    @POST("get_semester_info")
    suspend fun semesterInfo(@Body request: CabinetRequest): StudyProgressDto

    @POST("get_attendance_subjects")
    suspend fun attendanceSubjects(@Body request: CabinetRequest): CabinetSubjectsDto
}

@Serializable
data class AutomarkStatusRequest(@SerialName("userId") val userId: String)

@Serializable
data class UpdateAutomarkRequest(
    @SerialName("user_id") val userId: String,
    val automark: Boolean,
)

@Serializable
data class UpdateAutomarkSubjectsRequest(
    @SerialName("user_id") val userId: String,
    val subjects: List<AutomarkRuleDto>,
)

@Serializable
data class AutomarkStatusDto(
    val automark: Int = 0,
    val subjects: List<AutomarkRuleDto> = emptyList(),
)

@Serializable
data class StudyProgressDto(
    val course: Int? = null,
    val semester: Int? = null,
)

@Serializable
data class CabinetSubjectsDto(
    val subjects: List<CabinetSubjectDto> = emptyList(),
)

@Serializable
data class CabinetSubjectDto(
    val name: String = "",
    val types: List<String> = emptyList(),
)

@Serializable(with = AutomarkRuleSerializer::class)
data class AutomarkRuleDto(
    val subject: String,
    val type: String? = null,
)

@Serializable
private data class AutomarkRuleObject(
    val subject: String,
    val type: String? = null,
)

internal object AutomarkRuleSerializer : KSerializer<AutomarkRuleDto> {
    override val descriptor: SerialDescriptor = AutomarkRuleObject.serializer().descriptor

    override fun deserialize(decoder: Decoder): AutomarkRuleDto {
        val input = decoder as? JsonDecoder
            ?: return AutomarkRuleDto(subject = decoder.decodeString())
        return when (val element = input.decodeJsonElement()) {
            is JsonPrimitive -> AutomarkRuleDto(subject = element.jsonPrimitive.content)
            else -> input.json
                .decodeFromJsonElement(AutomarkRuleObject.serializer(), element)
                .let { AutomarkRuleDto(subject = it.subject, type = it.type) }
        }
    }

    override fun serialize(encoder: Encoder, value: AutomarkRuleDto) {
        encoder.encodeSerializableValue(
            AutomarkRuleObject.serializer(),
            AutomarkRuleObject(subject = value.subject, type = value.type),
        )
    }
}

interface UniversityRemoteDataSource {
    suspend fun fetchAutomark(userId: String): AutomarkStatusDto

    suspend fun fetchStudyProgress(userId: String): StudyProgressDto

    suspend fun fetchCabinetSubjects(userId: String): CabinetSubjectsDto

    suspend fun updateAutomark(userId: String, isEnabled: Boolean)

    suspend fun updateAutomarkRules(userId: String, rules: List<AutomarkRuleDto>)
}

@Singleton
class RetrofitUniversityRemoteDataSource @Inject constructor(
    private val api: UniversityApi,
    private val access: LkAccess,
    private val cabinet: LkDirectCabinet,
) : UniversityRemoteDataSource {
    override suspend fun fetchAutomark(userId: String): AutomarkStatusDto =
        api.automarkStatus(AutomarkStatusRequest(userId))

    override suspend fun fetchStudyProgress(userId: String): StudyProgressDto = access.perform(
        resource = "semester_info",
        server = { api.semesterInfo(CabinetRequest(userId)) },
        phone = { credentials ->
            cabinet.academic(credentials).let { StudyProgressDto(course = it.course, semester = it.semester) }
        },
    )

    override suspend fun fetchCabinetSubjects(userId: String): CabinetSubjectsDto =
        api.attendanceSubjects(CabinetRequest(userId))

    override suspend fun updateAutomark(userId: String, isEnabled: Boolean) =
        api.updateAutomark(UpdateAutomarkRequest(userId = userId, automark = isEnabled))

    override suspend fun updateAutomarkRules(userId: String, rules: List<AutomarkRuleDto>) =
        api.updateAutomarkSubjects(
            UpdateAutomarkSubjectsRequest(userId = userId, subjects = rules),
        )
}

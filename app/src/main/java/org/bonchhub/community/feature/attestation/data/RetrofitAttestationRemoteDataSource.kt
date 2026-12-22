package org.bonchhub.community.feature.attestation.data

import org.bonchhub.community.core.lkdirect.LkAccess
import org.bonchhub.community.core.lkdirect.LkAttestations
import org.bonchhub.community.core.lkdirect.LkDirectCabinet
import org.bonchhub.community.core.lkdirect.LkPageParsers
import org.bonchhub.community.core.time.AppClock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.POST
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

interface AttestationApi {
    @POST("get_attestations")
    suspend fun attestations(@Body request: AttestationRequest): AttestationDto
}

@Serializable
data class AttestationRequest(
    @SerialName("user_id") val userId: String,
    val semestr: String? = null,
)

@Singleton
class RetrofitAttestationRemoteDataSource @Inject constructor(
    private val api: AttestationApi,
    private val access: LkAccess,
    private val cabinet: LkDirectCabinet,
    private val clock: AppClock,
) : AttestationRemoteDataSource {
    override suspend fun fetchAttestation(userId: String, term: String): AttestationDto {
        val asked = term.takeIf { it.isNotBlank() }
        return access.perform(
            resource = "attestations",
            server = { api.attestations(AttestationRequest(userId = userId, semestr = asked)) },
            phone = { credentials -> attestationOf(cabinet.attestations(credentials, asked), clock.instant()) },
            isStale = { access.isStale(it.isCached, it.updatedAt) },
        )
    }
}

internal fun attestationOf(sheet: LkAttestations, now: Instant): AttestationDto = AttestationDto(
    terms = sheet.terms.map { AttestationTermDto(value = it.value, label = it.label, isSelected = it.isSelected) },
    attestations = sheet.sections.map { section ->
        AttestationSectionDto(
            title = section.title,
            entries = section.entries.map {
                AttestationEntryDto(
                    index = it.index,
                    discipline = it.discipline,
                    grade = it.grade,
                    reason = it.reason,
                    teacher = it.teacher,
                )
            },
        )
    },
    isCached = false,
    updatedAt = LkPageParsers.timestamp(now),
)

package org.bonchhub.community.feature.cabinet.data

import org.bonchhub.community.core.lkdirect.LkAccess
import org.bonchhub.community.core.lkdirect.LkCertificates
import org.bonchhub.community.core.lkdirect.LkCredentials
import org.bonchhub.community.core.lkdirect.LkDirectCabinet
import org.bonchhub.community.core.lkdirect.LkElectives
import org.bonchhub.community.core.lkdirect.LkPageParsers
import org.bonchhub.community.core.lkdirect.LkRouting
import org.bonchhub.community.core.lkdirect.LkServiceAccess
import org.bonchhub.community.core.lkdirect.LkSurvey
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.feature.cabinet.domain.ElectivesNotice
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.POST
import java.time.Instant
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

interface CabinetServicesApi {
    @POST("get_electives")
    suspend fun electives(@Body request: ElectivesRequest): ElectivesDto

    @POST("get_teacher_survey")
    suspend fun teacherSurvey(@Body request: CabinetServiceRequest): TeacherSurveyDto

    @POST("get_certificates")
    suspend fun certificates(@Body request: CabinetServiceRequest): CertificatesDto

    @POST("get_service_access")
    suspend fun serviceAccess(@Body request: CabinetServiceRequest): ServiceAccessDto
}

@Serializable
data class CabinetServiceRequest(@SerialName("user_id") val userId: String)

@Serializable
data class ElectivesRequest(
    @SerialName("user_id") val userId: String,
    val term: String? = null,
)

@Singleton
class RetrofitCabinetServicesRemoteDataSource @Inject constructor(
    private val api: CabinetServicesApi,
    private val access: LkAccess,
    private val cabinet: LkDirectCabinet,
    private val clock: AppClock,
) : CabinetServicesRemoteDataSource {
    override suspend fun electives(userId: String, term: String): ElectivesDto {
        val asked = term.takeIf { it.isNotBlank() }
        return read(
            resource = "electives",
            server = { api.electives(ElectivesRequest(userId = userId, term = asked)) },
            phone = { credentials -> electivesOf(cabinet.electives(credentials, asked), clock.instant()) },
        )
    }

    override suspend fun teacherSurvey(userId: String): TeacherSurveyDto = read(
        resource = "teacher_survey",
        server = { api.teacherSurvey(CabinetServiceRequest(userId)) },
        phone = { credentials -> teacherSurveyOf(cabinet.teacherSurvey(credentials), clock.instant()) },
    )

    override suspend fun certificates(userId: String): CertificatesDto = read(
        resource = "certificates",
        server = { api.certificates(CabinetServiceRequest(userId)) },
        phone = { credentials -> certificatesOf(cabinet.certificates(credentials), clock.instant()) },
    )

    override suspend fun serviceAccess(userId: String): ServiceAccessDto = read(
        resource = "service_access",
        server = { api.serviceAccess(CabinetServiceRequest(userId)) },
        phone = { credentials -> serviceAccessOf(cabinet.serviceAccess(credentials), clock.instant()) },
    )

    private suspend fun <T : CabinetSectionDto> read(
        resource: String,
        server: suspend () -> T,
        phone: suspend (LkCredentials) -> T,
    ): T {
        val answer = access.perform(
            resource = resource,
            server = server,
            phone = phone,
            isStale = { wasNeverRead(it) || access.isStale(it.isCached, it.updatedAt) },
        )
        if (wasNeverRead(answer)) throw CabinetSectionNotReadException(resource)
        return answer
    }

    private fun wasNeverRead(answer: CabinetSectionDto): Boolean {
        if (answer.hasContent) return false
        val readAt = LkRouting.parseServerTimestamp(answer.updatedAt) ?: return true
        return readAt.isBefore(OLDEST_READING)
    }

    private companion object {
        val OLDEST_READING: Instant = Instant.parse("2000-01-01T00:00:00Z")
    }
}

class CabinetSectionNotReadException(resource: String) :
    IllegalStateException("the server has not read $resource from the cabinet yet")

internal fun electivesOf(page: LkElectives, now: Instant): ElectivesDto {
    val notice = ElectivesNotice.parse(page.notice)
    val status = notice.statusAt(LocalDateTime.ofInstant(now, UniversityZone), hasActiveFields = page.acceptsChoice)
    return ElectivesDto(
        group = page.group,
        terms = page.terms.map { ElectiveTermDto(value = it.value, label = it.label, isSelected = it.isSelected) },
        notice = page.notice,
        status = status.wireName,
        startsAt = notice.startsAt?.let(::wireTimeOf),
        endsAt = notice.endsAt?.let(::wireTimeOf),
        blocks = page.blocks.map { block ->
            ElectiveBlockDto(
                title = block.title,
                electives = block.electives.map {
                    ElectiveDto(
                        index = it.index,
                        name = it.name,
                        shortName = it.shortName,
                        department = it.department,
                        priority = it.priority,
                        note = it.note,
                    )
                },
            )
        },
        isCached = false,
        updatedAt = LkPageParsers.timestamp(now),
    )
}

internal fun teacherSurveyOf(survey: LkSurvey, now: Instant) = TeacherSurveyDto(
    entries = survey.entries.map {
        TeacherSurveyEntryDto(term = it.term, subject = it.subject, teacher = it.teacher, isDone = it.isDone)
    },
    isCached = false,
    updatedAt = LkPageParsers.timestamp(now),
)

internal fun certificatesOf(page: LkCertificates, now: Instant) = CertificatesDto(
    documents = page.documents.map { CertificateDocumentDto(id = it.id, title = it.title) },
    destinations = page.destinations,
    offices = page.offices.map {
        CertificateOfficeDto(group = it.group, title = it.title, address = it.address, note = it.note)
    },
    notes = page.notes,
    isCached = false,
    updatedAt = LkPageParsers.timestamp(now),
)

internal fun serviceAccessOf(access: LkServiceAccess, now: Instant) = ServiceAccessDto(
    networks = access.networks.map {
        WifiNetworkDto(
            ssid = it.ssid,
            label = it.label,
            password = it.password,
            security = it.security,
            eapMethods = it.eapMethods,
            webAuth = it.webAuth,
            validateServerCertificate = it.validateServerCertificate,
        )
    },
    login = access.login,
    lmsUrl = access.lmsUrl,
    lmsCodeWord = access.lmsCodeWord,
    lmsSupport = access.lmsSupport,
    isCached = false,
    updatedAt = LkPageParsers.timestamp(now),
)

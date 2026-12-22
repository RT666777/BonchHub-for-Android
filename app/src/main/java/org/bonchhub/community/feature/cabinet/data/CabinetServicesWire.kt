package org.bonchhub.community.feature.cabinet.data

import org.bonchhub.community.feature.cabinet.domain.CertificateDocument
import org.bonchhub.community.feature.cabinet.domain.CertificateOffice
import org.bonchhub.community.feature.cabinet.domain.Certificates
import org.bonchhub.community.feature.cabinet.domain.Elective
import org.bonchhub.community.feature.cabinet.domain.ElectiveBlock
import org.bonchhub.community.feature.cabinet.domain.ElectiveTerm
import org.bonchhub.community.feature.cabinet.domain.Electives
import org.bonchhub.community.feature.cabinet.domain.ElectivesStatus
import org.bonchhub.community.feature.cabinet.domain.ServiceAccess
import org.bonchhub.community.feature.cabinet.domain.TeacherSurvey
import org.bonchhub.community.feature.cabinet.domain.TeacherSurveyEntry
import org.bonchhub.community.feature.cabinet.domain.WifiNetwork
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

interface CabinetSectionDto {
    val isCached: Boolean?
    val updatedAt: String?
    val hasContent: Boolean
}

@Serializable
data class ElectivesDto(
    val group: String = "",
    val terms: List<ElectiveTermDto> = emptyList(),
    val notice: String = "",
    val status: String = "",
    @SerialName("starts_at") val startsAt: String? = null,
    @SerialName("ends_at") val endsAt: String? = null,
    val blocks: List<ElectiveBlockDto> = emptyList(),
    @SerialName("is_cached") override val isCached: Boolean? = null,
    @SerialName("updated_at") override val updatedAt: String? = null,
) : CabinetSectionDto {
    override val hasContent: Boolean get() = !toDomain().isEmpty
}

@Serializable
data class ElectiveTermDto(
    val value: String,
    val label: String,
    @SerialName("is_selected") val isSelected: Boolean = false,
)

@Serializable
data class ElectiveBlockDto(
    val title: String = "",
    val electives: List<ElectiveDto> = emptyList(),
)

@Serializable
data class ElectiveDto(
    val index: String = "",
    val name: String,
    @SerialName("short_name") val shortName: String = "",
    val department: String = "",
    val priority: String = "",
    val note: String = "",
)

@Serializable
data class TeacherSurveyDto(
    val entries: List<TeacherSurveyEntryDto> = emptyList(),
    @SerialName("is_cached") override val isCached: Boolean? = null,
    @SerialName("updated_at") override val updatedAt: String? = null,
) : CabinetSectionDto {
    override val hasContent: Boolean get() = entries.isNotEmpty()
}

@Serializable
data class TeacherSurveyEntryDto(
    val term: String = "",
    val subject: String = "",
    val teacher: String = "",
    @SerialName("is_done") val isDone: Boolean,
)

@Serializable
data class CertificatesDto(
    val documents: List<CertificateDocumentDto> = emptyList(),
    val destinations: List<String> = emptyList(),
    val offices: List<CertificateOfficeDto> = emptyList(),
    val notes: List<String> = emptyList(),
    @SerialName("is_cached") override val isCached: Boolean? = null,
    @SerialName("updated_at") override val updatedAt: String? = null,
) : CabinetSectionDto {
    override val hasContent: Boolean get() = !toDomain().isEmpty
}

@Serializable
data class CertificateDocumentDto(val id: String, val title: String)

@Serializable
data class CertificateOfficeDto(
    val group: String = "",
    val title: String,
    val address: String = "",
    val note: String = "",
)

@Serializable
data class ServiceAccessDto(
    @SerialName("wifi_networks") val networks: List<WifiNetworkDto> = emptyList(),
    @SerialName("service_login") val login: String? = null,
    @SerialName("lms_url") val lmsUrl: String? = null,
    @SerialName("lms_code_word") val lmsCodeWord: String? = null,
    @SerialName("lms_support") val lmsSupport: String? = null,
    @SerialName("is_cached") override val isCached: Boolean? = null,
    @SerialName("updated_at") override val updatedAt: String? = null,
) : CabinetSectionDto {
    override val hasContent: Boolean get() = !toDomain().isEmpty
}

@Serializable
data class WifiNetworkDto(
    val ssid: String,
    val label: String = "",
    val password: String? = null,
    val security: String? = null,
    @SerialName("eap_methods") val eapMethods: List<String> = emptyList(),
    @SerialName("web_auth") val webAuth: Boolean = false,
    @SerialName("validate_server_certificate") val validateServerCertificate: Boolean? = null,
)

internal fun ElectivesDto.toDomain() = Electives(
    group = group,
    terms = terms.map { ElectiveTerm(value = it.value, label = it.label, isSelected = it.isSelected) },
    notice = notice,
    status = electivesStatusOf(status),
    startsAt = moscowTimeOf(startsAt),
    endsAt = moscowTimeOf(endsAt),
    blocks = blocks
        .map { block ->
            ElectiveBlock(
                title = block.title,
                electives = block.electives.map {
                    Elective(
                        index = it.index,
                        name = it.name,
                        shortName = it.shortName,
                        department = it.department,
                        priority = it.priority,
                        note = it.note,
                    )
                },
            )
        }
        .filter { it.electives.isNotEmpty() },
)

internal fun TeacherSurveyDto.toDomain() = TeacherSurvey(
    entries = entries.map {
        TeacherSurveyEntry(term = it.term, subject = it.subject, teacher = it.teacher, isDone = it.isDone)
    },
)

internal fun CertificatesDto.toDomain() = Certificates(
    documents = documents.map { CertificateDocument(id = it.id, title = it.title) },
    destinations = destinations,
    offices = offices.map {
        CertificateOffice(group = it.group, title = it.title, address = it.address, note = it.note)
    },
    notes = notes,
)

internal fun ServiceAccessDto.toDomain() = ServiceAccess(
    networks = networks.map {
        WifiNetwork(
            ssid = it.ssid,
            label = it.label,
            password = it.password.orNullIfBlank(),
            security = it.security.orNullIfBlank(),
            eapMethods = it.eapMethods.filter(String::isNotBlank),
            hasWebSignIn = it.webAuth,
            validatesServerCertificate = it.validateServerCertificate,
        )
    },
    login = login.orNullIfBlank(),
    lmsUrl = lmsUrl.orNullIfBlank(),
    lmsCodeWord = lmsCodeWord.orNullIfBlank(),
    lmsSupport = lmsSupport.orNullIfBlank(),
)

internal val ElectivesStatus.wireName: String get() = name.lowercase()

internal fun wireTimeOf(time: LocalDateTime): String = time.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)

private fun electivesStatusOf(wireName: String): ElectivesStatus =
    ElectivesStatus.entries.firstOrNull { it.wireName == wireName } ?: ElectivesStatus.UNKNOWN

private fun moscowTimeOf(raw: String?): LocalDateTime? {
    if (raw.isNullOrBlank()) return null
    return try {
        LocalDateTime.parse(raw.trim())
    } catch (_: DateTimeParseException) {
        null
    }
}

private fun String?.orNullIfBlank(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

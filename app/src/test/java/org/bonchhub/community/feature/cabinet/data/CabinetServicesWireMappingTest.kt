package org.bonchhub.community.feature.cabinet.data

import org.bonchhub.community.core.lkdirect.LkElective
import org.bonchhub.community.core.lkdirect.LkElectiveBlock
import org.bonchhub.community.core.lkdirect.LkElectives
import org.bonchhub.community.core.lkdirect.LkServiceAccess
import org.bonchhub.community.core.lkdirect.LkWifiNetwork
import org.bonchhub.community.feature.cabinet.domain.CertificateOffice
import org.bonchhub.community.feature.cabinet.domain.ElectiveTerm
import org.bonchhub.community.feature.cabinet.domain.ElectivesStatus
import org.bonchhub.community.testing.wireJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime

class CabinetServicesWireMappingTest {
    private val now = Instant.parse("2026-12-15T17:00:00Z")

    @Test
    fun `the server's status and Moscow dates are taken as they are`() {
        val electives = wireJson.decodeFromString(
            ElectivesDto.serializer(),
            """{"group": "ТС-0001", "terms": [{"value": "205", "label": "1 семестр", "is_selected": true}],
                "notice": "Выбор закрыт", "status": "open", "starts_at": null, "ends_at": "2026-12-25T23:59:00",
                "blocks": [{"title": "Блок ДВ01", "electives": [{"index": "1", "name": "Основы ПЛИС", "short_name": "ОПЭС",
                "department": "БТС", "priority": "2", "note": ""}]}, {"title": "Пустой", "electives": []}],
                "updated_at": "2026-12-15T20:00:00", "is_cached": false}""",
        ).toDomain()

        assertEquals(ElectivesStatus.OPEN, electives.status)
        assertNull(electives.startsAt)
        assertEquals(LocalDateTime.of(2026, 12, 25, 23, 59), electives.endsAt)
        assertEquals(listOf(ElectiveTerm("205", "1 семестр", isSelected = true)), electives.terms)
        assertEquals("ОПЭС", electives.blocks.single().electives.single().shortName)
    }

    @Test
    fun `a status or a date this build does not know is unknown`() {
        val electives = ElectivesDto(status = "paused", endsAt = "скоро").toDomain()
        assertEquals(ElectivesStatus.UNKNOWN, electives.status)
        assertNull(electives.endsAt)
    }

    @Test
    fun `surveys and certificates keep every field`() {
        val survey = wireJson.decodeFromString(
            TeacherSurveyDto.serializer(),
            """{"entries": [{"term": "2 семестр", "subject": "Физика", "teacher": "Иванов И.И.", "is_done": true},
                {"term": "2 семестр", "subject": "Химия", "teacher": "Петров П.П.", "is_done": false}],
                "updated_at": null, "is_cached": true}""",
        ).toDomain()
        assertEquals(1, survey.waiting)
        assertEquals(1, survey.done)

        val certificates = wireJson.decodeFromString(
            CertificatesDto.serializer(),
            """{"documents": [{"id": "1", "title": "Справка об обучении"}], "destinations": ["в МФЦ"],
                "offices": [{"group": "Готовые справки", "title": "Отдел кадров", "address": "каб. 1", "note": "по будням"}],
                "notes": ["Три рабочих дня"], "updated_at": null, "is_cached": false}""",
        ).toDomain()
        assertEquals("Справка об обучении", certificates.documents.single().title)
        assertEquals(CertificateOffice("Готовые справки", "Отдел кадров", "каб. 1", "по будням"), certificates.offices.single())
        assertFalse(certificates.isEmpty)
    }

    @Test
    fun `an answer without the LMS fields still shows the networks`() {
        val access = wireJson.decodeFromString(
            ServiceAccessDto.serializer(),
            """{"wifi_networks": [
                {"ssid": "Demo Lite", "label": "Сеть", "password": "test-key", "security": null, "eap_methods": [],
                 "web_auth": true, "validate_server_certificate": null},
                {"ssid": "Demo", "label": "Основная сеть", "password": null, "security": "WPA2-Enterprise",
                 "eap_methods": ["EAP-PEAP", "MS-CHAPv2"], "web_auth": false, "validate_server_certificate": false}],
                "service_login": null, "updated_at": null, "is_cached": false}""",
        ).toDomain()

        assertEquals(listOf("Demo Lite", "Demo"), access.networks.map { it.ssid })
        assertEquals(listOf(false, true), access.networks.map { it.needsLogin })
        assertTrue(access.networks.first().hasWebSignIn)
        assertEquals(false, access.networks.last().validatesServerCertificate)
        assertNull(access.login)
        assertTrue(access.usesLogin)
        assertFalse(access.hasLms)
        assertFalse(access.isEmpty)
        assertTrue(ServiceAccessDto(login = " ").toDomain().isEmpty)
    }

    @Test
    fun `the phone answers in the shape of the server`() {
        val page = LkElectives(
            group = "ТС-0001",
            notice = "Выбор будет закрыт 25.12.2026",
            acceptsChoice = true,
            blocks = listOf(LkElectiveBlock("Блок ДВ01", listOf(LkElective("1", "Основы ПЛИС", priority = "2")))),
        )
        val electives = electivesOf(page, now)
        assertEquals("open", electives.status)
        assertEquals("2026-12-25T23:59:00", electives.endsAt)
        assertEquals("2026-12-15T20:00:00", electives.updatedAt)
        assertEquals(false, electives.isCached)
        assertEquals("closed", electivesOf(page, Instant.parse("2026-12-25T21:00:00Z")).status)

        val network = LkWifiNetwork("Demo", "Основная сеть", null, "WPA2-Enterprise", listOf("EAP-PEAP"), false, false)
        val access = serviceAccessOf(LkServiceAccess(listOf(network), "demo.student", lmsCodeWord = "ТС-0001"), now)
        assertEquals(
            WifiNetworkDto("Demo", "Основная сеть", null, "WPA2-Enterprise", listOf("EAP-PEAP"), false, false),
            access.networks.single(),
        )
        assertEquals("demo.student", access.login)
        assertEquals("ТС-0001", access.lmsCodeWord)
    }
}

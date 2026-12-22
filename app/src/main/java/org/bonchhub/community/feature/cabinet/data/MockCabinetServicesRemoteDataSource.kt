package org.bonchhub.community.feature.cabinet.data

import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.cabinet.domain.ElectivesStatus
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MockCabinetServicesRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val clock: AppClock,
) : CabinetServicesRemoteDataSource {
    override suspend fun electives(userId: String, term: String): ElectivesDto {
        university.simulateNetworkLatency()
        val subjects = university.catalog().subjects.map { it.subject }.distinct()
        val year = academicYear()
        val terms = listOf(
            ElectiveTermDto("demo-1", "1 семестр ${year + 1}/${year + 2} уч.г."),
            ElectiveTermDto("demo-2", "2 семестр $year/${year + 1} уч.г."),
        )
        val chosen = terms.firstOrNull { it.value == term } ?: terms.first()
        val isOpen = chosen == terms.first()
        val offered = if (isOpen) subjects else subjects.reversed()
        val endsAt = clock.today().plusDays(if (isOpen) 6 else -20).atTime(LocalTime.of(23, 59))
        val printedEnd = endsAt.format(CABINET_TIME)
        return ElectivesDto(
            group = demoGroup(),
            terms = terms.map { it.copy(isSelected = it == chosen) },
            notice = if (isOpen) {
                "Период выбора дисциплин до $printedEnd."
            } else {
                "Период выбора дисциплин закончился $printedEnd."
            },
            status = (if (isOpen) ElectivesStatus.OPEN else ElectivesStatus.CLOSED).wireName,
            endsAt = wireTimeOf(endsAt),
            blocks = offered.take(5).chunked(3).mapIndexed { block, names ->
                ElectiveBlockDto(
                    title = "Блок ДВ0${block + 1}",
                    electives = names.mapIndexed { index, name ->
                        ElectiveDto(
                            index = (index + 1).toString(),
                            name = name,
                            shortName = name.take(10),
                            department = DEPARTMENTS[(block + index) % DEPARTMENTS.size],
                            priority = if (block == 0) (index + 1).toString() else "",
                        )
                    },
                )
            },
        )
    }

    override suspend fun teacherSurvey(userId: String): TeacherSurveyDto {
        university.simulateNetworkLatency()
        val year = academicYear()
        return TeacherSurveyDto(
            entries = university.catalog().subjects.take(5).mapIndexed { index, subject ->
                TeacherSurveyEntryDto(
                    term = "2 семестр ${year - 1}/$year уч.г.",
                    subject = subject.subject,
                    teacher = subject.teachers.first(),
                    isDone = index % 2 == 0,
                )
            },
        )
    }

    override suspend fun certificates(userId: String): CertificatesDto {
        university.simulateNetworkLatency()
        val address = university.catalog().campusAddress
        return CertificatesDto(
            documents = listOf("Справка об обучении", "Выписка из приказа", "Характеристика", "Справка-вызов на сессию")
                .mapIndexed { index, title -> CertificateDocumentDto((index + 1).toString(), title) },
            destinations = listOf("По месту работы", "По месту работы родителей", "В налоговую инспекцию", "По месту требования"),
            offices = listOf(
                CertificateOfficeDto("Готовые справки выдаются", "В студенческом отделе кадров", address, "В приёмное время"),
                CertificateOfficeDto("Заказываются при личном обращении", "О стипендии", address, "В бухгалтерии"),
            ),
            notes = listOf("Справки изготавливаются в течение трех рабочих дней с момента подачи заявления."),
        )
    }

    override suspend fun serviceAccess(userId: String): ServiceAccessDto {
        university.simulateNetworkLatency()
        return ServiceAccessDto(
            networks = listOf(
                WifiNetworkDto(
                    ssid = "Bonch Lite",
                    label = "Сеть WiFi с web-аутентификацией",
                    password = "demo-key",
                    webAuth = true,
                ),
                WifiNetworkDto(
                    ssid = "Bonch",
                    label = "Основная сеть WiFi",
                    security = "WPA2-Enterprise",
                    eapMethods = listOf("EAP-PEAP", "MS-CHAPv2"),
                    validateServerCertificate = false,
                ),
            ),
            login = "demo.student",
            lmsUrl = "https://lms.sut.ru/",
            lmsCodeWord = demoGroup(),
            lmsSupport = "helpdesk@example.com",
        )
    }

    private suspend fun demoGroup(): String {
        val catalog = university.catalog()
        return catalog.studentAcademicValues(catalog.demoStudent)["group"].orEmpty()
    }

    private fun academicYear(): Int = clock.today().let { if (it.monthValue >= 9) it.year else it.year - 1 }

    private companion object {
        val CABINET_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
        val DEPARTMENTS = listOf("РТ", "БТС", "ИКС")
    }
}

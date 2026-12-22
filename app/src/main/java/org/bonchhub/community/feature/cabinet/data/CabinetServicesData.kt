package org.bonchhub.community.feature.cabinet.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.lkdirect.LkAccess
import org.bonchhub.community.core.lkdirect.LkCertificateDocument
import org.bonchhub.community.core.lkdirect.LkCertificateOffice
import org.bonchhub.community.core.lkdirect.LkCertificates
import org.bonchhub.community.core.lkdirect.LkDirectCabinet
import org.bonchhub.community.core.lkdirect.LkElective
import org.bonchhub.community.core.lkdirect.LkElectiveBlock
import org.bonchhub.community.core.lkdirect.LkElectiveTerm
import org.bonchhub.community.core.lkdirect.LkElectives
import org.bonchhub.community.core.lkdirect.LkServiceAccess
import org.bonchhub.community.core.lkdirect.LkSurvey
import org.bonchhub.community.core.lkdirect.LkSurveyEntry
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.time.AppClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

interface CabinetServicesRemoteDataSource {
    suspend fun electives(userId: String, term: String): LkElectives

    suspend fun survey(userId: String): LkSurvey

    suspend fun certificates(userId: String): LkCertificates

    suspend fun serviceAccess(userId: String): LkServiceAccess
}

@Singleton
class PhoneCabinetServicesRemoteDataSource @Inject constructor(
    private val access: LkAccess,
    private val cabinet: LkDirectCabinet,
) : CabinetServicesRemoteDataSource {
    override suspend fun electives(userId: String, term: String): LkElectives =
        access.onPhone(userId, "electives") { cabinet.electives(it, term) }

    override suspend fun survey(userId: String): LkSurvey = access.onPhone(userId, "teacher-survey") { cabinet.teacherSurvey(it) }

    override suspend fun certificates(userId: String): LkCertificates = access.onPhone(userId, "certificates") { cabinet.certificates(it) }

    override suspend fun serviceAccess(userId: String): LkServiceAccess =
        access.onPhone(userId, "service-access") { cabinet.serviceAccess(it) }
}

@Singleton
class MockCabinetServicesRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val clock: AppClock,
) : CabinetServicesRemoteDataSource {
    override suspend fun electives(userId: String, term: String): LkElectives {
        university.simulateNetworkLatency()
        val subjects = university.catalog().subjects.map { it.subject }.distinct()
        val year = clock.today().year
        val terms = listOf(
            LkElectiveTerm("demo-1", "1 семестр ${year + 1}/${year + 2} уч.г."),
            LkElectiveTerm("demo-2", "2 семестр $year/${year + 1} уч.г."),
        )
        val chosen = terms.firstOrNull { it.value == term } ?: terms.first()
        val offered = if (chosen == terms.first()) subjects else subjects.reversed()
        return LkElectives(
            group = "ИКТ-000",
            groupKey = "demo",
            terms = terms.map { it.copy(isSelected = it == chosen) },
            notice = "Период выбора дисциплин до ${clock.today().plusDays(6).format(CABINET_DATE)} 23:59.",
            acceptsChoice = true,
            blocks = offered.take(5).chunked(3).mapIndexed { block, names ->
                LkElectiveBlock(
                    title = "Блок ДВ0${block + 1}",
                    electives = names.mapIndexed { index, name ->
                        LkElective(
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

    override suspend fun survey(userId: String): LkSurvey {
        university.simulateNetworkLatency()
        val year = clock.today().year
        return LkSurvey(
            university.catalog().subjects.take(5).mapIndexed { index, subject ->
                LkSurveyEntry(
                    term = "2 семестр ${year - 1}/$year уч.г.",
                    subject = subject.subject,
                    teacher = subject.teachers.first(),
                    isDone = index % 2 == 0,
                )
            },
        )
    }

    override suspend fun certificates(userId: String): LkCertificates {
        university.simulateNetworkLatency()
        val address = university.catalog().campusAddress
        return LkCertificates(
            documents = listOf("Справка об обучении", "Выписка из приказа", "Характеристика", "Справка-вызов на сессию")
                .mapIndexed { index, title -> LkCertificateDocument((index + 1).toString(), title) },
            destinations = listOf("По месту работы", "По месту работы родителей", "В налоговую инспекцию", "По месту требования"),
            offices = listOf(
                LkCertificateOffice("Готовые справки выдаются", "В студенческом отделе кадров", address, "В приёмное время"),
                LkCertificateOffice("Заказываются при личном обращении", "О стипендии", address, "В бухгалтерии"),
            ),
            notes = listOf("Справки изготавливаются в течение трех рабочих дней с момента подачи заявления."),
        )
    }

    override suspend fun serviceAccess(userId: String): LkServiceAccess {
        university.simulateNetworkLatency()
        return LkServiceAccess(
            login = "demo.student",
            mainNetwork = "Bonch",
            mainSecurity = "WPA2-Enterprise · EAP-PEAP · MS-CHAPv2",
            openNetwork = "Bonch Lite",
            openNetworkKey = "demo-key",
            lmsUrl = "https://lms.sut.ru/",
            lmsCodeWord = "ИКТ-000",
            lmsSupport = "helpdesk@example.com",
        )
    }

    private companion object {
        val CABINET_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
        val DEPARTMENTS = listOf("РТ", "БТС", "ИКС")
    }
}

@Singleton
class CabinetServicesRepository @Inject constructor(
    private val remote: CabinetServicesRemoteDataSource,
    private val cache: DocumentCache,
    access: LkAccess,
) {
    val needsPassword: Flow<Boolean> = access.state
        .map { !BuildConfig.USE_MOCK_DATA && (!it.hasCredentials || it.credentialsRejected) }
        .distinctUntilChanged()

    fun electives(term: String) = DocumentSection(
        cache = cache,
        serializer = LkElectives.serializer(),
        keyPrefix = "electives:$term",
        freshness = 30.minutes,
        fetch = { userId -> remote.electives(userId, term) },
        toDomain = { it },
    )

    val survey = DocumentSection(
        cache = cache,
        serializer = LkSurvey.serializer(),
        keyPrefix = "teacher_survey",
        freshness = 30.minutes,
        fetch = remote::survey,
        toDomain = { it },
    )

    val certificates = DocumentSection(
        cache = cache,
        serializer = LkCertificates.serializer(),
        keyPrefix = "certificates",
        freshness = 24.hours,
        fetch = remote::certificates,
        toDomain = { it },
    )

    val serviceAccess = DocumentSection(
        cache = cache,
        serializer = LkServiceAccess.serializer(),
        keyPrefix = "service_access",
        freshness = 24.hours,
        fetch = remote::serviceAccess,
        toDomain = { it },
    )
}

@Module
@InstallIn(SingletonComponent::class)
object CabinetServicesModule {
    @Provides
    @Singleton
    fun provideCabinetServicesRemoteDataSource(
        mock: dagger.Lazy<MockCabinetServicesRemoteDataSource>,
        phone: dagger.Lazy<PhoneCabinetServicesRemoteDataSource>,
    ): CabinetServicesRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else phone.get()
}

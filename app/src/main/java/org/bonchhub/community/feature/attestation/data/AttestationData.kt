package org.bonchhub.community.feature.attestation.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.mock.seededRandom
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.attestation.domain.Attestation
import org.bonchhub.community.feature.attestation.domain.AttestationEntry
import org.bonchhub.community.feature.attestation.domain.AttestationSection
import org.bonchhub.community.feature.attestation.domain.AttestationTerm
import org.bonchhub.community.feature.attestation.domain.defaultAttestationTerm
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

private val FRESHNESS = 30.minutes

@Serializable
data class AttestationDto(
    val terms: List<AttestationTermDto> = emptyList(),
    val attestations: List<AttestationSectionDto> = emptyList(),
    @SerialName("selected_term") val selectedTerm: String = "",
    @SerialName("is_cached") val isCached: Boolean? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
)

@Serializable
data class AttestationTermDto(
    val value: String,
    val label: String,
    @SerialName("is_selected") val isSelected: Boolean = false,
)

@Serializable
data class AttestationSectionDto(
    val title: String,
    val entries: List<AttestationEntryDto> = emptyList(),
)

@Serializable
data class AttestationEntryDto(
    val index: String = "",
    val discipline: String,
    val grade: String = "",
    val reason: String = "",
    val teacher: String = "",
)

interface AttestationRemoteDataSource {
    suspend fun fetchAttestation(userId: String, term: String): AttestationDto
}

@Singleton
class MockAttestationRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val clock: AppClock,
) : AttestationRemoteDataSource {
    override suspend fun fetchAttestation(userId: String, term: String): AttestationDto {
        university.simulateNetworkLatency()
        val catalog = university.catalog()
        val today = clock.today()
        val currentTerm = defaultAttestationTerm(today)
        val requested = term.ifBlank { currentTerm }

        val terms = generateTerms(currentTerm, count = 4)
        val known = terms.any { it.value == requested }
        val effective = if (known) requested else terms.first().value

        val random = seededRandom(userId, "attestation", effective)
        val academicYear = effective.substringBefore('_')
        val sections = listOf(2, 1).map { semester ->
            val subjects = catalog.subjects.shuffled(random).take(random.nextInt(4, 7))
            AttestationSectionDto(
                title = "$semester семестр $academicYear ($MOCK_COURSE курс $semester семестр)",
                entries = subjects.mapIndexed { position, subject ->
                    val failed = random.nextInt(100) < if (semester == 1) 18 else 9
                    AttestationEntryDto(
                        index = (position + 1).toString(),
                        discipline = subject.subject,
                        grade = if (failed) "неаттестован" else "аттестован",
                        reason = if (failed) FAILURE_REASONS.random(random) else "",
                        teacher = subject.teachers.random(random),
                    )
                },
            )
        }

        return AttestationDto(
            terms = terms.map { it.copy(isSelected = it.value == effective) },
            attestations = sections,
            selectedTerm = effective,
        )
    }

    private fun generateTerms(currentTerm: String, count: Int): List<AttestationTermDto> {
        val (years, index) = currentTerm.split("_").let { it[0] to it[1].toInt() }
        val startYear = years.substringBefore('/').toInt()

        return (0 until count).map { back ->
            val absolute = startYear * 2 + index - back
            val year = Math.floorDiv(absolute, 2)
            val termIndex = Math.floorMod(absolute, 2)
            AttestationTermDto(
                value = "$year/${year + 1}_$termIndex",
                label = "${if (termIndex == 1) 1 else 2} Аттестация $year/${year + 1}",
            )
        }
    }

    private companion object {
        const val MOCK_COURSE = 2

        val FAILURE_REASONS = listOf(
            "Не сданы лабораторные работы",
            "Пропуски занятий",
            "Не выполнено контрольное задание",
            "Задолженность по практическим",
        )
    }
}

@Singleton
class AttestationRepository @Inject constructor(
    private val remote: AttestationRemoteDataSource,
    private val cache: DocumentCache,
) {
    fun sectionFor(term: String) = DocumentSection(
        cache = cache,
        serializer = AttestationDto.serializer(),
        keyPrefix = "attestation:$term",
        freshness = FRESHNESS,
        fetch = { userId -> remote.fetchAttestation(userId, term) },
        toDomain = AttestationDto::toDomain,
    )
}

internal fun AttestationDto.toDomain() = Attestation(
    terms = terms.map { AttestationTerm(value = it.value, label = it.label) },
    sections = attestations
        .map { section ->
            AttestationSection(
                title = section.title,
                entries = section.entries.map {
                    AttestationEntry(
                        index = it.index,
                        discipline = it.discipline,
                        grade = it.grade,
                        reason = it.reason,
                        teacher = it.teacher,
                    )
                },
            )
        }
        .filter { it.entries.isNotEmpty() },
    selectedTerm = selectedTerm.ifBlank { terms.firstOrNull { it.isSelected }?.value.orEmpty() },
)

@Module
@InstallIn(SingletonComponent::class)
object AttestationDataModule {
    @Provides
    @Singleton
    fun provideAttestationApi(@SessionClient retrofit: Retrofit): AttestationApi =
        retrofit.create(AttestationApi::class.java)

    @Provides
    @Singleton
    fun provideAttestationRemoteDataSource(
        mock: dagger.Lazy<MockAttestationRemoteDataSource>,
        real: dagger.Lazy<RetrofitAttestationRemoteDataSource>,
    ): AttestationRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}

package org.bonchhub.community.feature.identitylink.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.feature.identitylink.domain.IdentityLinkConfirmation
import org.bonchhub.community.feature.identitylink.domain.IdentityLinkFailure
import org.bonchhub.community.feature.identitylink.domain.IdentityLinkRefusal
import org.bonchhub.community.feature.identitylink.domain.IdentityLinkStudent
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import retrofit2.Retrofit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class IdentityLinkRepository @Inject constructor(
    private val remote: IdentityLinkRemoteDataSource,
) {
    suspend fun confirmation(code: String): IdentityLinkConfirmation = remote.request(code).toDomain()

    suspend fun approve(code: String): IdentityLinkConfirmation = remote.approve(code).toDomain()

    suspend fun decline(code: String) {
        try {
            remote.decline(code)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
        }
    }
}

internal fun IdentityLinkRequestDto.toDomain() = IdentityLinkConfirmation(
    clientTitle = clientTitle,
    scopeSummary = scopeSummary,
    subjectLabel = subjectLabel?.takeIf { it.isNotBlank() },
    returnUrl = returnUrl?.takeIf { it.startsWith("https://") },
    student = IdentityLinkStudent(
        firstName = student.firstName,
        lastName = student.lastName,
        groupName = student.groupName?.takeIf { it.isNotBlank() },
    ),
    isRelink = isRelink,
)

internal fun Throwable.toIdentityLinkRefusal(): IdentityLinkRefusal {
    val error = this as? ApiException
        ?: return IdentityLinkRefusal(IdentityLinkFailure.UNAVAILABLE)

    val failure = when (error.code) {
        "lk_not_linked" -> IdentityLinkFailure.CABINET_NOT_LINKED
        "request_not_found", "request_used" -> IdentityLinkFailure.REQUEST_EXPIRED
        "account_already_linked", "subject_already_linked" -> IdentityLinkFailure.ALREADY_LINKED
        else -> when {
            error.isUnauthorized -> IdentityLinkFailure.SIGNED_OUT
            error.isTransient -> IdentityLinkFailure.UNAVAILABLE
            else -> IdentityLinkFailure.REFUSED
        }
    }

    return IdentityLinkRefusal(
        failure = failure,
        serverMessage = error.serverMessage?.takeIf { error.code != null },
    )
}

@Singleton
class MockIdentityLinkRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val userPreferences: UserPreferencesRepository,
) : IdentityLinkRemoteDataSource {
    override suspend fun request(code: String): IdentityLinkRequestDto {
        university.simulateNetworkLatency()
        val catalog = university.catalog()
        val student = catalog.studentProfile(catalog.demoStudent)
        return IdentityLinkRequestDto(
            clientTitle = DEMO_CLIENT_TITLE,
            scopeSummary = DEMO_SCOPE,
            subjectLabel = DEMO_SUBJECT_LABEL,
            returnUrl = DEMO_RETURN_URL,
            student = IdentityLinkStudentDto(
                firstName = student.firstName,
                lastName = student.lastName,
                groupName = userPreferences.selectedGroup.first()?.name,
            ),
        )
    }

    override suspend fun approve(code: String): IdentityLinkRequestDto {
        university.simulateNetworkLatency()
        return request(code)
    }

    override suspend fun decline(code: String) {
        university.simulateNetworkLatency()
    }

    private companion object {
        const val DEMO_CLIENT_TITLE = "Розыгрыши"
        const val DEMO_SCOPE = "имя, фамилию и группу"
        const val DEMO_SUBJECT_LABEL = "@student"
        const val DEMO_RETURN_URL = "https://t.me/"
    }
}

@Module
@InstallIn(SingletonComponent::class)
object IdentityLinkDataModule {
    @Provides
    @Singleton
    fun provideIdentityLinkApi(@SessionClient retrofit: Retrofit): IdentityLinkApi =
        retrofit.create(IdentityLinkApi::class.java)

    @Provides
    @Singleton
    fun provideIdentityLinkRemoteDataSource(
        mock: dagger.Lazy<MockIdentityLinkRemoteDataSource>,
        real: dagger.Lazy<RetrofitIdentityLinkRemoteDataSource>,
    ): IdentityLinkRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}

package org.bonchhub.community.core.account

import android.content.Context
import android.net.Uri
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.network.AccountApi
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.network.AuthApi
import org.bonchhub.community.core.network.AuthSessionDto
import org.bonchhub.community.core.network.AvatarUploadDto
import org.bonchhub.community.core.network.DeleteAvatarRequest
import org.bonchhub.community.core.network.LkLoginRequest
import org.bonchhub.community.core.network.SetGroupRequest
import org.bonchhub.community.core.network.SignOutRequest
import org.bonchhub.community.core.network.UpdateProfileRequest
import org.bonchhub.community.core.network.UserProfileDto
import dagger.Lazy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

interface AccountRemoteDataSource {
    suspend fun signIn(request: LkLoginRequest): AuthSessionDto

    suspend fun profile(): UserProfileDto

    suspend fun signOut(request: SignOutRequest)

    suspend fun setGroup(request: SetGroupRequest)

    suspend fun updateProfile(request: UpdateProfileRequest): UserProfileDto

    suspend fun uploadAvatar(
        userId: String,
        image: ByteArray,
        fileName: String,
        mimeType: String,
    ): AvatarUploadDto

    suspend fun deleteAvatar(userId: String)
}

@Singleton
class RetrofitAccountRemoteDataSource @Inject constructor(
    private val authApi: AuthApi,
    private val accountApi: AccountApi,
) : AccountRemoteDataSource {
    override suspend fun signIn(request: LkLoginRequest): AuthSessionDto = authApi.signIn(request)

    override suspend fun profile(): UserProfileDto = accountApi.profile()

    override suspend fun signOut(request: SignOutRequest) = accountApi.signOut(request)

    override suspend fun setGroup(request: SetGroupRequest) = accountApi.setGroup(request)

    override suspend fun updateProfile(request: UpdateProfileRequest): UserProfileDto =
        accountApi.updateProfile(request)

    override suspend fun uploadAvatar(
        userId: String,
        image: ByteArray,
        fileName: String,
        mimeType: String,
    ): AvatarUploadDto = accountApi.uploadAvatar(
        userId = userId.toRequestBody(FORM_FIELD),
        file = MultipartBody.Part.createFormData(
            name = "file",
            filename = fileName,
            body = image.toRequestBody(mimeType.toMediaType()),
        ),
    )

    override suspend fun deleteAvatar(userId: String) =
        accountApi.deleteAvatar(DeleteAvatarRequest(userId))

    private companion object {
        val FORM_FIELD = "text/plain".toMediaType()
    }
}

@Singleton
class MockAccountRemoteDataSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val university: MockUniversitySource,
) : AccountRemoteDataSource {
    private val mutex = Mutex()
    private var edited: UserProfileDto? = null

    override suspend fun signIn(request: LkLoginRequest): AuthSessionDto {
        university.simulateNetworkLatency()
        if (!isDemoCredentials(request.login, request.password)) {
            throw ApiException(statusCode = 401, code = "invalid_credentials")
        }

        val profile = storedProfile()
        return AuthSessionDto(
            accessToken = DEMO_ACCESS_TOKEN,
            refreshToken = DEMO_REFRESH_TOKEN,
            userId = profile.userId,
            expiresIn = DEMO_SESSION_SECONDS,
        )
    }

    override suspend fun profile(): UserProfileDto {
        university.simulateNetworkLatency()
        return storedProfile()
    }

    override suspend fun signOut(request: SignOutRequest) {
        university.simulateNetworkLatency()
        mutex.withLock { edited = null }
    }

    override suspend fun setGroup(request: SetGroupRequest) {
        university.simulateNetworkLatency()
    }

    override suspend fun updateProfile(request: UpdateProfileRequest): UserProfileDto {
        university.simulateNetworkLatency()
        return mutex.withLock {
            val current = storedProfileLocked()
            current.copy(
                firstName = request.firstName ?: current.firstName,
                lastName = request.lastName ?: current.lastName,
                status = request.status.orKeeping(current.status),
                description = request.description.orKeeping(current.description),
            ).also { edited = it }
        }
    }

    override suspend fun uploadAvatar(
        userId: String,
        image: ByteArray,
        fileName: String,
        mimeType: String,
    ): AvatarUploadDto {
        university.simulateNetworkLatency()
        val stored = withContext(ioDispatcher) {
            File(context.cacheDir, DEMO_AVATAR_FILE).apply { writeBytes(image) }
        }
        return mutex.withLock {
            val url = Uri.fromFile(stored).toString()
            edited = storedProfileLocked().copy(avatarUrl = url)
            AvatarUploadDto(avatarUrl = url)
        }
    }

    override suspend fun deleteAvatar(userId: String) {
        university.simulateNetworkLatency()
        withContext(ioDispatcher) { File(context.cacheDir, DEMO_AVATAR_FILE).delete() }
        mutex.withLock { edited = storedProfileLocked().copy(avatarUrl = null) }
    }

    suspend fun setUsername(username: String?): UserProfileDto = mutex.withLock {
        storedProfileLocked().copy(username = username).also { edited = it }
    }

    suspend fun releaseUsername(): String? = mutex.withLock {
        val current = storedProfileLocked().username?.takeIf { it.isNotBlank() } ?: return@withLock null
        edited = storedProfileLocked().copy(username = null)
        current
    }

    private suspend fun storedProfile(): UserProfileDto = mutex.withLock { storedProfileLocked() }

    private suspend fun storedProfileLocked(): UserProfileDto =
        edited ?: profileOf(university.catalog().demoStudent).also { edited = it }

    private suspend fun profileOf(studentName: String): UserProfileDto {
        val student = university.catalog().studentProfile(studentName)
        return UserProfileDto(
            userId = student.userId,
            firstName = student.firstName,
            lastName = student.lastName,
            email = "${student.userId}@demo.invalid",
            avatarUrl = null,
            description = student.about,
            status = student.status,
            username = student.username,
            emojiId = student.emojiId,
        )
    }

    private companion object {
        const val DEMO_ACCESS_TOKEN = "demo-access-token"
        const val DEMO_REFRESH_TOKEN = "demo-refresh-token"
        const val DEMO_SESSION_SECONDS = 365L * 24 * 60 * 60
        const val DEMO_AVATAR_FILE = "demo_avatar.jpg"
    }
}

internal const val DEMO_LOGIN = "test"

internal const val DEMO_PASSWORD = "test"

internal fun isDemoCredentials(login: String, password: String): Boolean =
    login.trim().lowercase() == DEMO_LOGIN && password.trim() == DEMO_PASSWORD

private fun String?.orKeeping(current: String?): String? = when {
    this == null -> current
    isBlank() -> null
    else -> this
}

@Module
@InstallIn(SingletonComponent::class)
object AccountRemoteModule {
    @Provides
    @Singleton
    fun provideAccountRemoteDataSource(
        mock: Lazy<MockAccountRemoteDataSource>,
        real: Lazy<RetrofitAccountRemoteDataSource>,
    ): AccountRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}

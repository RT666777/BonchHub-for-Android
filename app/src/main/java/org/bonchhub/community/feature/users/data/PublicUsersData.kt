package org.bonchhub.community.feature.users.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.media.UserBadgeDto
import org.bonchhub.community.core.media.statusEmojiOf
import org.bonchhub.community.core.media.toUserBadges
import org.bonchhub.community.core.mock.MockStudentProfile
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.feature.academicinfo.data.MockAcademicInfoRemoteDataSource
import org.bonchhub.community.feature.academicinfo.domain.academicEntriesOf
import org.bonchhub.community.feature.academicinfo.domain.academicValuesOf
import org.bonchhub.community.feature.users.domain.PublicUser
import org.bonchhub.community.feature.users.domain.PublicUserRole
import org.bonchhub.community.feature.users.domain.PublicUsersPage
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import javax.inject.Inject
import javax.inject.Singleton

const val PUBLIC_USERS_PAGE_SIZE = 20

@Serializable
data class PublicUsersPageDto(
    val items: List<PublicUserDto> = emptyList(),
    val page: Int = 1,
    @SerialName("has_more") val hasMore: Boolean = false,
)

@Serializable
data class PublicUserDto(
    val userId: String,
    val firstName: String = "",
    val lastName: String = "",
    val status: String? = null,
    val description: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("emoji_id") val emojiId: String? = null,
    val username: String? = null,
    val roles: List<PublicUserRoleDto> = emptyList(),
    val badges: List<UserBadgeDto> = emptyList(),
    val academic: Map<String, String?>? = null,
)

@Serializable
data class PublicUserRoleDto(
    val id: String,
    val name: String? = null,
    val emoji: String? = null,
)

interface PublicUsersRemoteDataSource {
    suspend fun fetchPage(page: Int, pageSize: Int, query: String?): PublicUsersPageDto

    suspend fun fetchProfile(userId: String): PublicUserDto?
}

@Singleton
class MockPublicUsersRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val academic: MockAcademicInfoRemoteDataSource,
) : PublicUsersRemoteDataSource {
    override suspend fun fetchPage(page: Int, pageSize: Int, query: String?): PublicUsersPageDto {
        university.simulateNetworkLatency()
        val all = allUsers()
        val filtered = if (query.isNullOrBlank()) {
            all
        } else {
            val normalised = query.trim().lowercase().replace('ё', 'е')
            val handle = normalised.trimStart('@').trim()
            all.filter { user ->
                "${user.firstName} ${user.lastName}".lowercase().replace('ё', 'е').contains(normalised) ||
                    (handle.isNotEmpty() && user.username?.lowercase()?.contains(handle) == true)
            }
        }

        val from = (page - 1).coerceAtLeast(0) * pageSize
        val items = filtered.drop(from).take(pageSize)
        return PublicUsersPageDto(
            items = items,
            page = page,
            hasMore = from + items.size < filtered.size,
        )
    }

    override suspend fun fetchProfile(userId: String): PublicUserDto? {
        university.simulateNetworkLatency()
        return allUsers().firstOrNull { it.userId == userId }
    }

    private suspend fun allUsers(): List<PublicUserDto> {
        val catalog = university.catalog()
        val demoAcademic = academic.publicValues()
        return catalog.students.map { name ->
            val shown = if (name == catalog.demoStudent) {
                demoAcademic
            } else {
                val visible = catalog.studentAcademicVisible(name)
                catalog.studentAcademicValues(name).filterKeys { it in visible }
            }
            catalog.studentProfile(name).toDto(academic = shown)
        }
    }
}

internal fun MockStudentProfile.toDto(academic: Map<String, String>? = null) = PublicUserDto(
    userId = userId,
    firstName = firstName,
    lastName = lastName,
    status = status,
    description = about,
    emojiId = emojiId,
    username = username,
    academic = academic,
)

fun interface CurrentUserId {
    suspend fun value(): String?
}

@Singleton
class PublicProfileMemory @Inject constructor() {
    private val entries = LinkedHashMap<String, PublicUser>()

    @Synchronized
    fun remember(users: List<PublicUser>) {
        users.forEach { user ->
            entries.remove(user.userId)
            entries[user.userId] = user
        }
        while (entries.size > MAX_ENTRIES) {
            entries.remove(entries.keys.first())
        }
    }

    @Synchronized
    operator fun get(userId: String): PublicUser? = entries[userId]

    @Synchronized
    fun byUsername(username: String): PublicUser? {
        val needle = username.lowercase()
        return entries.values.lastOrNull { it.username?.lowercase() == needle }
    }

    internal companion object {
        const val MAX_ENTRIES = PUBLIC_USERS_PAGE_SIZE * 10
    }
}

@Singleton
class PublicUsersRepository @Inject constructor(
    private val remote: PublicUsersRemoteDataSource,
    private val cache: DocumentCache,
    private val currentUserId: CurrentUserId,
    private val memory: PublicProfileMemory,
) {
    suspend fun readFirstPage(): PublicUsersPage? {
        val excluded = currentUserId.value()
        return cache.read(FIRST_PAGE_KEY, PublicUsersPageDto.serializer()) { it.toDomain(excluded) }
            ?.also { memory.remember(it.users) }
    }

    suspend fun fetchPage(page: Int, query: String?): PublicUsersPage {
        val result = remote.fetchPage(page, PUBLIC_USERS_PAGE_SIZE, query)
        if (page == 1 && query.isNullOrBlank()) {
            cache.write(FIRST_PAGE_KEY, PublicUsersPageDto.serializer(), result)
        }
        return result.toDomain(excluding = currentUserId.value())
            .also { memory.remember(it.users) }
    }

    fun peekProfile(userId: String): PublicUser? = memory[userId]

    suspend fun fetchProfile(userId: String): PublicUser? =
        remote.fetchProfile(userId)?.toDomain()?.also { memory.remember(listOf(it)) }

    private companion object {
        const val FIRST_PAGE_KEY = "public_users:first"
    }
}

fun PublicUsersPageDto.toDomain(excluding: String?) = PublicUsersPage(
    users = items.filterNot { it.userId == excluding }.map { it.toDomain() },
    hasMore = hasMore,
)

fun PublicUserDto.toDomain(): PublicUser =
    PublicUser(
        userId = userId,
        displayName = "$firstName $lastName".trim().ifBlank { UNNAMED_USER },
        firstName = firstName.trim(),
        lastName = lastName.trim(),
        status = status?.takeIf { it.isNotBlank() },
        about = description?.takeIf { it.isNotBlank() },
        avatarUrl = avatarUrl?.takeIf { it.isNotBlank() },
        username = username?.takeIf { it.isNotBlank() },
        emoji = statusEmojiOf(emojiId),
        badges = badges.toUserBadges(),
        academic = academicEntriesOf(academicValuesOf(academic)),
        roles = roles.map { role ->
            PublicUserRole(
                id = role.id,
                name = role.name?.takeIf { it.isNotBlank() } ?: role.id,
                emoji = statusEmojiOf(role.emoji),
            )
        },
    )

private const val UNNAMED_USER = "Пользователь"

@Module
@InstallIn(SingletonComponent::class)
object PublicUsersDataModule {
    @Provides
    @Singleton
    fun providePublicUsersApi(@SessionClient retrofit: Retrofit): PublicUsersApi =
        retrofit.create(PublicUsersApi::class.java)

    @Provides
    @Singleton
    fun provideCurrentUserId(accounts: AccountRepository): CurrentUserId =
        CurrentUserId { accounts.account.first()?.userId }

    @Provides
    @Singleton
    fun providePublicUsersRemoteDataSource(
        mock: dagger.Lazy<MockPublicUsersRemoteDataSource>,
        real: dagger.Lazy<RetrofitPublicUsersRemoteDataSource>,
    ): PublicUsersRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}

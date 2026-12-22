package org.bonchhub.community.core.account

import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import org.bonchhub.community.core.lkdirect.LkAccess
import org.bonchhub.community.core.media.StatusEmoji
import org.bonchhub.community.core.media.UserBadge
import org.bonchhub.community.core.media.UserBadgeDto
import org.bonchhub.community.core.media.statusEmojiOf
import org.bonchhub.community.core.media.toUserBadges
import org.bonchhub.community.core.network.AccountRoleDto
import org.bonchhub.community.core.network.CLIENT_PLATFORM
import org.bonchhub.community.core.network.LkLoginRequest
import org.bonchhub.community.core.network.SignOutRequest
import org.bonchhub.community.core.network.UpdateProfileRequest
import org.bonchhub.community.core.network.UserProfileDto
import org.bonchhub.community.core.network.toSessionTokens
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AccountRepository @Inject constructor(
    private val tokenStore: TokenStore,
    @param:SessionPreferences private val sessionPreferences: DataStore<Preferences>,
    private val remote: AccountRemoteDataSource,
    private val lkAccess: LkAccess,
) {
    val account: Flow<LinkedAccount?> = combine(
        tokenStore.tokens,
        sessionPreferences.data,
    ) { tokens, preferences ->
        tokens?.let {
            val firstName = preferences[FIRST_NAME].orEmpty()
            val lastName = preferences[LAST_NAME].orEmpty()
            val marks = decodeMarks(preferences[MARKS])
            LinkedAccount(
                userId = it.userId,
                firstName = firstName,
                lastName = lastName,
                displayName = joinName(firstName, lastName)
                    .ifBlank { preferences[DISPLAY_NAME].orEmpty() },
                avatarUrl = preferences[AVATAR_URL],
                status = preferences[STATUS],
                about = preferences[ABOUT],
                username = preferences[USERNAME],
                emoji = statusEmojiOf(marks.emojiId),
                roles = marks.roles.map { role ->
                    AccountRole(
                        id = role.id,
                        name = role.name?.takeIf { name -> name.isNotBlank() } ?: role.id,
                        emoji = statusEmojiOf(role.emoji),
                    )
                },
                badges = marks.badges.toUserBadges(),
            )
        }
    }
        .distinctUntilChanged()

    val isLinked: Flow<Boolean> = account.map { it != null }

    suspend fun signIn(login: String, password: String): Result<Unit> = runCatching {
        val session = remote.signIn(
            LkLoginRequest(
                login = login.trim(),
                password = password,
                deviceLabel = deviceLabel(),
                platform = CLIENT_PLATFORM,
            )
        )
        tokenStore.save(session.toSessionTokens())
        lkAccess.rememberSignIn(userId = session.userId, login = login, password = password)
        runCatching { refreshProfile() }
        Unit
    }

    suspend fun signOut(deviceToken: String? = null) {
        val session = tokenStore.read()
        if (session != null && session.refreshToken.isNotEmpty()) {
            runCatching {
                remote.signOut(SignOutRequest(session.refreshToken, deviceToken))
            }
        }
        lkAccess.forgetCredentials()
        tokenStore.clear()
        sessionPreferences.edit { preferences ->
            preferences.remove(DISPLAY_NAME)
            preferences.remove(AVATAR_URL)
        }
    }

    suspend fun refreshProfile() {
        if (tokenStore.read() == null) return
        store(remote.profile())
    }

    suspend fun updateProfile(
        firstName: String? = null,
        lastName: String? = null,
        status: String? = null,
        about: String? = null,
    ) {
        val userId = checkNotNull(tokenStore.read()) { "no session to update a profile for" }.userId
        store(
            remote.updateProfile(
                UpdateProfileRequest(
                    userId = userId,
                    firstName = firstName,
                    lastName = lastName,
                    status = status,
                    description = about,
                )
            )
        )
    }

    suspend fun uploadAvatar(image: ByteArray, fileName: String, mimeType: String): String? {
        val userId = checkNotNull(tokenStore.read()) { "no session to upload an avatar for" }.userId
        val uploaded = remote.uploadAvatar(
            userId = userId,
            image = image,
            fileName = fileName,
            mimeType = mimeType,
        )
        val url = uploaded.avatarUrl ?: return null
        sessionPreferences.edit { preferences -> preferences.put(AVATAR_URL, url) }
        return url
    }

    suspend fun deleteAvatar() {
        val userId = checkNotNull(tokenStore.read()) { "no session to delete an avatar for" }.userId
        remote.deleteAvatar(userId)
        sessionPreferences.edit { preferences -> preferences.remove(AVATAR_URL) }
    }

    suspend fun adopt(profile: UserProfileDto) = store(profile)

    suspend fun forgetUsername(username: String) {
        sessionPreferences.edit { preferences ->
            if (preferences[USERNAME].equals(username, ignoreCase = true)) preferences.remove(USERNAME)
        }
    }

    private suspend fun store(profile: UserProfileDto) {
        sessionPreferences.edit { preferences ->
            preferences.put(FIRST_NAME, profile.firstName)
            preferences.put(LAST_NAME, profile.lastName)
            preferences.remove(DISPLAY_NAME)
            preferences.put(AVATAR_URL, profile.avatarUrl)
            preferences.put(STATUS, profile.status?.takeIf { it.isNotBlank() })
            preferences.put(ABOUT, profile.description?.takeIf { it.isNotBlank() })
            preferences.put(USERNAME, profile.username?.takeIf { it.isNotBlank() })
            val marks = AccountMarksDto(
                emojiId = profile.emojiId?.takeIf { it.isNotBlank() },
                roles = profile.roles.orEmpty(),
                badges = profile.badges.orEmpty(),
            )
            preferences.put(
                MARKS,
                marks.takeUnless { it == AccountMarksDto() }
                    ?.let { marksJson.encodeToString(AccountMarksDto.serializer(), it) },
            )
        }
    }

    private fun deviceLabel(): String =
        listOf(Build.MANUFACTURER, Build.MODEL)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" ")
            .ifBlank { "Android" }
            .replaceFirstChar { it.uppercase() }

    private companion object {
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val FIRST_NAME = stringPreferencesKey("first_name")
        val LAST_NAME = stringPreferencesKey("last_name")
        val AVATAR_URL = stringPreferencesKey("avatar_url")
        val STATUS = stringPreferencesKey("status")
        val ABOUT = stringPreferencesKey("about")
        val USERNAME = stringPreferencesKey("username")

        val MARKS = stringPreferencesKey("profile_marks")

        val marksJson = Json { ignoreUnknownKeys = true }

        fun decodeMarks(stored: String?): AccountMarksDto =
            stored?.let { runCatching { marksJson.decodeFromString(AccountMarksDto.serializer(), it) }.getOrNull() }
                ?: AccountMarksDto()

        fun MutablePreferences.put(key: Preferences.Key<String>, value: String?) {
            if (value == null) remove(key) else set(key, value)
        }
    }
}

data class LinkedAccount(
    val userId: String,
    val firstName: String,
    val lastName: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val status: String? = null,
    val about: String? = null,
    val username: String? = null,
    val emoji: StatusEmoji? = null,
    val roles: List<AccountRole> = emptyList(),
    val badges: List<UserBadge> = emptyList(),
) {
    val badgeRoleName: String?
        get() = emoji?.let { badge -> roles.firstOrNull { it.emoji == badge }?.name }
}

data class AccountRole(
    val id: String,
    val name: String,
    val emoji: StatusEmoji?,
)

@Serializable
internal data class AccountMarksDto(
    @SerialName("emoji_id") val emojiId: String? = null,
    val roles: List<AccountRoleDto> = emptyList(),
    val badges: List<UserBadgeDto> = emptyList(),
)

private fun joinName(firstName: String, lastName: String): String =
    listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")

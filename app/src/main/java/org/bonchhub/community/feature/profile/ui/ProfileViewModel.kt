package org.bonchhub.community.feature.profile.ui

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.media.StatusEmoji
import org.bonchhub.community.core.media.UserBadge
import org.bonchhub.community.core.notifications.push.PushTokenRegistrar
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.toLoadError
import org.bonchhub.community.feature.academicinfo.data.AcademicInfoRepository
import org.bonchhub.community.feature.academicinfo.domain.AcademicEntry
import org.bonchhub.community.feature.profile.data.PhotoUploadOutcome
import org.bonchhub.community.feature.social.data.SocialStore
import org.bonchhub.community.feature.social.domain.SocialMe
import org.bonchhub.community.feature.social.domain.SocialPerson
import org.bonchhub.community.feature.profile.data.ProfilePhotoEditor
import org.bonchhub.community.feature.users.domain.studentCardNumber
import org.bonchhub.community.feature.users.domain.studentCardRole
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.bonchhub.community.feature.calendarsync.data.CalendarSyncSettingsStore
import javax.inject.Inject

enum class ProfileAccess { UNDECIDED, SIGNED_OUT, SIGNED_IN }

@Immutable
data class ProfileUiState(
    val access: ProfileAccess = ProfileAccess.UNDECIDED,
    val name: String = "",
    val avatarUrl: String? = null,
    val about: String? = null,
    val groupName: String? = null,
    val username: String? = null,
    val role: String? = null,
    val cardNumber: String? = null,
    val emoji: StatusEmoji? = null,
    val emojiRoleName: String? = null,
    val badges: List<UserBadge> = emptyList(),
    val academic: List<AcademicEntry> = emptyList(),
    val calendarSyncEnabled: Boolean = false,
    val isUploadingPhoto: Boolean = false,
    val isDeletingPhoto: Boolean = false,
    val social: SocialMe? = null,
    val requestPreview: List<SocialPerson> = emptyList(),
) {
    val isPhotoBusy: Boolean get() = isUploadingPhoto || isDeletingPhoto
}

sealed interface ProfileEvent {
    data class PhotoFailed(val error: LoadError) : ProfileEvent
    data class PhotoDeleteFailed(val error: LoadError) : ProfileEvent
    data object PhotoUnreadable : ProfileEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val accounts: AccountRepository,
    private val pushTokens: PushTokenRegistrar,
    private val photos: ProfilePhotoEditor,
    private val academicInfo: AcademicInfoRepository,
    userPreferences: UserPreferencesRepository,
    calendarSync: CalendarSyncSettingsStore,
    social: SocialStore,
) : ViewModel() {
    private val photoState = MutableStateFlow(PhotoState())

    private val eventChannel = Channel<ProfileEvent>(1, BufferOverflow.DROP_OLDEST)
    val events: Flow<ProfileEvent> = eventChannel.receiveAsFlow()

    private val userId: Flow<String?> = accounts.account.map { it?.userId }.distinctUntilChanged()

    private val academic: Flow<List<AcademicEntry>> = userId.flatMapLatest { id ->
        if (id == null) {
            flowOf(emptyList())
        } else {
            academicInfo.section.observe(id).map { it?.publicEntries.orEmpty() }
        }
    }

    val uiState: StateFlow<ProfileUiState> = combine(
        accounts.account,
        userPreferences.selectedGroup,
        academic,
        photoState,
        combine(
            calendarSync.settings.map { it.enabled }.distinctUntilChanged(),
            social.me,
            social.requestPreview,
            ::Extras,
        ),
    ) { account, group, academic, photo, extras ->
        ProfileUiState(
            access = if (account == null) ProfileAccess.SIGNED_OUT else ProfileAccess.SIGNED_IN,
            name = account?.displayName.orEmpty(),
            avatarUrl = account?.avatarUrl,
            about = account?.about,
            groupName = group?.name,
            username = account?.username,
            role = studentCardRole(account?.roles?.firstOrNull()?.name),
            cardNumber = account?.userId?.let(::studentCardNumber),
            emoji = account?.emoji,
            emojiRoleName = account?.badgeRoleName,
            badges = account?.badges.orEmpty(),
            academic = academic,
            isUploadingPhoto = photo.isUploading,
            isDeletingPhoto = photo.isDeleting,
            calendarSyncEnabled = extras.calendarSyncEnabled,
            social = extras.social.takeIf { account != null },
            requestPreview = extras.requestPreview.takeIf { account != null }.orEmpty(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ProfileUiState(),
    )

    init {
        viewModelScope.launch { runCatching { accounts.refreshProfile() } }
        viewModelScope.launch {
            userId.filterNotNull().collect { academicInfo.refreshIfStale(it) }
        }
    }

    fun onPhotoPicked(uri: Uri) {
        if (photoState.value.isBusy) return
        photoState.update { it.copy(isUploading = true) }
        viewModelScope.launch {
            val outcome = photos.upload(uri)
            photoState.update { it.copy(isUploading = false) }
            when (outcome) {
                is PhotoUploadOutcome.Uploaded -> Unit
                PhotoUploadOutcome.Unreadable -> eventChannel.trySend(ProfileEvent.PhotoUnreadable)
                is PhotoUploadOutcome.Failed ->
                    eventChannel.trySend(ProfileEvent.PhotoFailed(outcome.error.toLoadError()))
            }
        }
    }

    fun onDeletePhoto() {
        if (photoState.value.isBusy || uiState.value.avatarUrl == null) return
        photoState.update { it.copy(isDeleting = true) }
        viewModelScope.launch {
            val failure = photos.delete()
            photoState.update { it.copy(isDeleting = false) }
            failure?.let { eventChannel.trySend(ProfileEvent.PhotoDeleteFailed(it.toLoadError())) }
        }
    }

    fun onSignOut() {
        viewModelScope.launch {
            val deviceToken = runCatching { pushTokens.currentToken() }.getOrNull()
            accounts.signOut(deviceToken)
            pushTokens.forgetRegistration()
        }
    }

    private data class Extras(
        val calendarSyncEnabled: Boolean,
        val social: SocialMe?,
        val requestPreview: List<SocialPerson>,
    )

    private data class PhotoState(val isUploading: Boolean = false, val isDeleting: Boolean = false) {
        val isBusy: Boolean get() = isUploading || isDeleting
    }
}

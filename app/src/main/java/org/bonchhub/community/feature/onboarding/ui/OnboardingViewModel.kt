package org.bonchhub.community.feature.onboarding.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.account.LinkedAccount
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.media.StatusEmoji
import org.bonchhub.community.core.media.UserBadge
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.core.settings.AppSettings
import org.bonchhub.community.core.settings.AppSettingsRepository
import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.core.ui.toLoadError
import org.bonchhub.community.feature.onboarding.data.OnboardingStore
import org.bonchhub.community.feature.onboarding.domain.CurrentOnboardingRelease
import org.bonchhub.community.feature.onboarding.domain.OnboardingRelease
import org.bonchhub.community.feature.onboarding.domain.OnboardingSettingsChoice
import org.bonchhub.community.feature.onboarding.domain.OnboardingSettingsFacts
import org.bonchhub.community.feature.onboarding.domain.OnboardingSettingsRows
import org.bonchhub.community.feature.onboarding.domain.OnboardingSlide
import org.bonchhub.community.feature.onboarding.domain.offersSettingsPage
import org.bonchhub.community.feature.onboarding.domain.onboardingSlides
import org.bonchhub.community.feature.onboarding.domain.settingsRowsOf
import org.bonchhub.community.feature.onboarding.domain.settingsWritesOf
import org.bonchhub.community.feature.onboarding.domain.shouldPresentOnboarding
import org.bonchhub.community.feature.privacy.data.PrivacyRepository
import org.bonchhub.community.feature.settings.data.AppIconRepository
import org.bonchhub.community.feature.settings.domain.AppIcon
import org.bonchhub.community.feature.users.domain.studentCardNumber
import org.bonchhub.community.feature.users.domain.studentCardRole
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
sealed interface OnboardingGate {
    data object Undecided : OnboardingGate

    data object Hidden : OnboardingGate

    data class Shown(val presentation: OnboardingPresentation) : OnboardingGate
}

@Immutable
data class OnboardingPresentation(
    val release: OnboardingRelease,
    val slides: List<OnboardingSlide>,
    val version: String,
    val appIcon: AppIcon,
    val isDemo: Boolean,
    val isLeaving: Boolean = false,
)

enum class OnboardingSavePhase { EDITING, SAVING, FAILED_NETWORK, FAILED_UNKNOWN }

@Immutable
data class OnboardingSettingsState(
    val rows: OnboardingSettingsRows? = null,
    val choice: OnboardingSettingsChoice = OnboardingSettingsChoice(),
    val phase: OnboardingSavePhase = OnboardingSavePhase.EDITING,
    val profile: OnboardingProfilePreview? = null,
    val profilePublicNow: Boolean? = null,
    val feedTabEnabledNow: Boolean = false,
    val tabOrder: List<String> = emptyList(),
)

@Immutable
data class OnboardingProfilePreview(
    val name: String,
    val role: String?,
    val group: String?,
    val cardNumber: String?,
    val avatarUrl: String?,
    val emoji: StatusEmoji?,
    val badges: List<UserBadge>,
    val username: String?,
)

sealed interface OnboardingEvent {
    data class Saved(val changed: Boolean) : OnboardingEvent

    data object SaveRefused : OnboardingEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val store: OnboardingStore,
    private val appSettings: AppSettingsRepository,
    private val accounts: AccountRepository,
    private val privacy: PrivacyRepository,
    userPreferences: UserPreferencesRepository,
    private val appIcons: AppIconRepository,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) : ViewModel() {
    private val gateState = MutableStateFlow<OnboardingGate>(OnboardingGate.Undecided)
    val gate: StateFlow<OnboardingGate> = gateState.asStateFlow()

    private val eventChannel = Channel<OnboardingEvent>(1, BufferOverflow.DROP_OLDEST)
    val events: Flow<OnboardingEvent> = eventChannel.receiveAsFlow()

    private var feedTabEnabledAtPresentation = false

    private val draft = MutableStateFlow(OnboardingSettingsState())

    private val account: Flow<LinkedAccount?> = accounts.account

    private val profilePublic: Flow<Boolean?> = account
        .map { it?.userId }
        .distinctUntilChanged()
        .flatMapLatest { userId ->
            if (userId == null) flowOf(null) else privacy.section.observe(userId).map { it?.isProfilePublic }
        }

    val settings: StateFlow<OnboardingSettingsState> = combine(
        draft,
        account,
        userPreferences.selectedGroup,
        profilePublic,
        appSettings.settings,
    ) { draft, account, group, isPublic, app ->
        draft.copy(
            profile = account?.let { preview(it, group?.name) },
            profilePublicNow = isPublic,
            feedTabEnabledNow = app.feedTabEnabled,
            tabOrder = app.tabOrder,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), OnboardingSettingsState())

    init {
        viewModelScope.launch { decide(demo = false) }
    }

    fun presentDemo() {
        if (!BuildConfig.DEBUG) return
        viewModelScope.launch {
            gateState.first { it != OnboardingGate.Undecided }
            if (gateState.value is OnboardingGate.Shown) return@launch
            decide(demo = true)
        }
    }

    private suspend fun decide(demo: Boolean) {
        val release = CurrentOnboardingRelease
        if (!demo && !shouldPresentOnboarding(release, store.seenRelease())) {
            gateState.value = OnboardingGate.Hidden
            return
        }
        val app: AppSettings = appSettings.settings.first()
        val signedIn = account.first()
        val userId = signedIn?.userId
        val cachedPublic = userId?.let { runCatching { privacy.section.peek(it) }.getOrNull()?.isProfilePublic }
        feedTabEnabledAtPresentation = app.feedTabEnabled

        val facts = OnboardingSettingsFacts(
            signedIn = signedIn != null,
            feedTabEnabled = app.feedTabEnabled,
            profilePublic = cachedPublic,
        )
        val offersSettings = if (demo) facts.signedIn else offersSettingsPage(facts)
        draft.value = OnboardingSettingsState(rows = if (demo && offersSettings) OnboardingSettingsRows.Everything else null)

        gateState.value = OnboardingGate.Shown(
            OnboardingPresentation(
                release = release,
                slides = onboardingSlides(release, offersSettings),
                version = BuildConfig.VERSION_NAME.substringBefore('-'),
                appIcon = appIcons.selected.first(),
                isDemo = demo,
            ),
        )

        if (offersSettings && userId != null) {
            viewModelScope.launch {
                try {
                    privacy.refreshIfStale(userId)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: Exception) {
                }
            }
        }
    }

    fun onApproachingSettings() {
        if (draft.value.rows != null) return
        val isPublic = settings.value.profilePublicNow
        draft.update { it.copy(rows = settingsRowsOf(feedTabEnabledAtPresentation, isPublic)) }
    }

    fun onOpensProfileChanged(value: Boolean) = draft.update {
        it.copy(choice = it.choice.copy(opensProfile = value), phase = it.phase.afterEdit())
    }

    fun onAddsFeedTabChanged(value: Boolean) = draft.update {
        it.copy(choice = it.choice.copy(addsFeedTab = value), phase = it.phase.afterEdit())
    }

    fun onSave() {
        val state = settings.value
        val rows = state.rows ?: return
        if (state.phase == OnboardingSavePhase.SAVING) return
        val writes = settingsWritesOf(rows, state.choice, state.feedTabEnabledNow, state.profilePublicNow)
        draft.update { it.copy(phase = OnboardingSavePhase.SAVING) }

        viewModelScope.launch {
            val outcome = applicationScope.launchCatching {
                if (writes.enableFeedTab) appSettings.setFeedTabEnabled(true)
                if (writes.openProfile) {
                    val userId = accounts.account.first()?.userId ?: return@launchCatching
                    privacy.setProfilePublic(userId, true)
                }
            }
            when {
                outcome == null -> {
                    draft.update { it.copy(phase = OnboardingSavePhase.EDITING) }
                    eventChannel.send(OnboardingEvent.Saved(changed = writes.changesAnything))
                }
                outcome.isShownAsRateLimitAlert -> {
                    draft.update { it.copy(phase = OnboardingSavePhase.EDITING) }
                    eventChannel.send(OnboardingEvent.SaveRefused)
                }
                else -> {
                    val phase = if (outcome.toLoadError() == LoadError.NETWORK) {
                        OnboardingSavePhase.FAILED_NETWORK
                    } else {
                        OnboardingSavePhase.FAILED_UNKNOWN
                    }
                    draft.update { it.copy(phase = phase) }
                    eventChannel.send(OnboardingEvent.SaveRefused)
                }
            }
        }
    }

    fun onFinish() {
        val shown = gateState.value as? OnboardingGate.Shown ?: return
        if (shown.presentation.isLeaving) return
        if (!shown.presentation.isDemo) {
            applicationScope.launch { store.markCompleted(shown.presentation.release.key) }
        }
        gateState.value = OnboardingGate.Shown(shown.presentation.copy(isLeaving = true))
    }

    fun onDismissed() {
        gateState.value = OnboardingGate.Hidden
        draft.value = OnboardingSettingsState()
    }

    private fun preview(account: LinkedAccount, group: String?) = OnboardingProfilePreview(
        name = account.displayName,
        role = studentCardRole(account.roles.firstOrNull()?.name),
        group = group,
        cardNumber = studentCardNumber(account.userId),
        avatarUrl = account.avatarUrl,
        emoji = account.emoji,
        badges = account.badges,
        username = account.username,
    )

    private fun OnboardingSavePhase.afterEdit() =
        if (this == OnboardingSavePhase.FAILED_NETWORK || this == OnboardingSavePhase.FAILED_UNKNOWN) {
            OnboardingSavePhase.EDITING
        } else {
            this
        }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}

private suspend fun CoroutineScope.launchCatching(block: suspend () -> Unit): Exception? {
    var failure: Exception? = null
    launch {
        try {
            block()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            failure = error
        }
    }.join()
    return failure
}

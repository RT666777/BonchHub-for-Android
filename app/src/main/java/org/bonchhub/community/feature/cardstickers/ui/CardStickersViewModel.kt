package org.bonchhub.community.feature.cardstickers.ui

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.media.StatusEmoji
import org.bonchhub.community.core.media.UserBadge
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.feature.awards.data.AwardsRepository
import org.bonchhub.community.feature.awards.domain.AwardCardPlacement
import org.bonchhub.community.feature.awards.domain.AwardsError
import org.bonchhub.community.feature.awards.domain.AwardsProfile
import org.bonchhub.community.feature.awards.domain.DEFAULT_CARD_STICKER_LIMIT
import org.bonchhub.community.feature.awards.domain.UserAward
import org.bonchhub.community.feature.awards.domain.cardStickers
import org.bonchhub.community.feature.cardstickers.domain.CardStickerEditing
import org.bonchhub.community.feature.cardstickers.domain.PlacedSticker
import org.bonchhub.community.feature.social.data.SocialStore
import org.bonchhub.community.feature.users.domain.studentCardNumber
import org.bonchhub.community.feature.users.domain.studentCardRole
import org.bonchhub.community.navigation.CardStickersDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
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
data class EditorCard(
    val name: String,
    val role: String?,
    val group: String?,
    val cardNumber: String?,
    val avatarUrl: String?,
    val emoji: StatusEmoji?,
    val badges: List<UserBadge>,
    val friends: Int?,
    val followers: Int,
)

@Immutable
data class CardStickersUiState(
    val card: EditorCard? = null,
    val available: List<UserAward>? = null,
    val placed: List<PlacedSticker> = emptyList(),
    val limit: Int = DEFAULT_CARD_STICKER_LIMIT,
    val selectedId: Int? = null,
    val settlingId: Int? = null,
    val isSaving: Boolean = false,
    val hasChanges: Boolean = false,
)

sealed interface CardStickersEvent {
    data object Saved : CardStickersEvent

    data class SaveFailed(val error: AwardsError) : CardStickersEvent

    data object LimitReached : CardStickersEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CardStickersViewModel @Inject constructor(
    private val repository: AwardsRepository,
    private val accounts: AccountRepository,
    userPreferences: UserPreferencesRepository,
    social: SocialStore,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<CardStickersDestination>()

    private data class Draft(
        val seeded: Boolean = false,
        val initial: List<PlacedSticker> = emptyList(),
        val placed: List<PlacedSticker> = emptyList(),
        val selectedId: Int? = null,
        val settlingId: Int? = null,
        val isSaving: Boolean = false,
    )

    private val draft = MutableStateFlow(Draft())

    private val eventChannel = Channel<CardStickersEvent>(Channel.BUFFERED)
    val events: Flow<CardStickersEvent> = eventChannel.receiveAsFlow()

    private val ownerId: Flow<String?> = accounts.account.map { it?.userId }.distinctUntilChanged()

    private val profile: StateFlow<AwardsProfile?> = ownerId
        .flatMapLatest { id -> if (id == null) flowOf(null) else repository.observeOwn(id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val available: List<UserAward>? get() = profile.value?.awards?.filterNot { it.isHidden }

    private val card: Flow<EditorCard?> = combine(accounts.account, userPreferences.selectedGroup, social.me) { account, group, me ->
        account?.let {
            EditorCard(
                name = it.displayName,
                role = studentCardRole(it.roles.firstOrNull()?.name),
                group = group?.name,
                cardNumber = studentCardNumber(it.userId),
                avatarUrl = it.avatarUrl,
                emoji = it.emoji,
                badges = it.badges,
                friends = me?.friends,
                followers = me?.followers ?: 0,
            )
        }
    }

    val uiState: StateFlow<CardStickersUiState> = combine(card, profile, draft) { card, profile, draft ->
        val available = profile?.awards?.filterNot { it.isHidden }
        val placed = draft.placed.onCard(available)
        CardStickersUiState(
            card = card,
            available = available,
            placed = placed,
            limit = profile?.cardStickerLimit ?: DEFAULT_CARD_STICKER_LIMIT,
            selectedId = draft.selectedId?.takeIf { id -> placed.any { it.userAwardId == id } },
            settlingId = draft.settlingId,
            isSaving = draft.isSaving,
            hasChanges = draft.seeded && CardStickerEditing.hasChanges(placed, draft.initial),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CardStickersUiState())

    private fun List<PlacedSticker>.onCard(available: List<UserAward>?): List<PlacedSticker> =
        if (available == null) this else filter { sticker -> available.any { it.id == sticker.userAwardId } }

    init {
        viewModelScope.launch {
            val userId = ownerId.filterNotNull().first()
            if (repository.observeOwn(userId).first() == null) {
                try {
                    repository.refreshOwn(userId, force = true)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    Log.i(TAG, "own awards not loaded: ${error.javaClass.simpleName}")
                }
            }
            val stored = profile.filterNotNull().first().awards.cardStickers().mapNotNull { award ->
                award.cardSticker?.let { PlacedSticker(award.id, it) }
            }
            draft.update { it.copy(seeded = true, initial = stored, placed = stored) }
            if (route.addAwardId != 0) addOrSelect(route.addAwardId)
        }
    }

    fun select(userAwardId: Int?) {
        draft.update { it.copy(selectedId = userAwardId) }
    }

    fun lift(userAwardId: Int) {
        draft.update { current ->
            val sticker = current.placed.firstOrNull { it.userAwardId == userAwardId } ?: return@update current
            current.copy(placed = current.placed - sticker + sticker, selectedId = userAwardId)
        }
    }

    fun drop(userAwardId: Int, placement: AwardCardPlacement) {
        draft.update { current ->
            current.copy(
                placed = current.placed.map { if (it.userAwardId == userAwardId) it.copy(placement = placement) else it },
                settlingId = userAwardId,
            )
        }
    }

    fun addOrSelect(userAwardId: Int) {
        val current = draft.value
        if (current.placed.any { it.userAwardId == userAwardId }) {
            select(userAwardId)
            return
        }
        if (!admits(userAwardId, current)) return
        draft.update {
            it.copy(
                placed = it.placed + PlacedSticker(userAwardId, CardStickerEditing.freePlacement(it.placed)),
                selectedId = userAwardId,
                settlingId = userAwardId,
            )
        }
    }

    fun addLifted(userAwardId: Int, placement: AwardCardPlacement): Boolean {
        val current = draft.value
        if (current.placed.any { it.userAwardId == userAwardId }) return false
        if (!admits(userAwardId, current)) return false
        draft.update { it.copy(placed = it.placed + PlacedSticker(userAwardId, placement), selectedId = userAwardId) }
        return true
    }

    private fun admits(userAwardId: Int, current: Draft): Boolean {
        if (!current.seeded || current.isSaving) return false
        val available = available
        if (available?.any { it.id == userAwardId } != true) return false
        if (current.placed.onCard(available).size >= (profile.value?.cardStickerLimit ?: DEFAULT_CARD_STICKER_LIMIT)) {
            eventChannel.trySend(CardStickersEvent.LimitReached)
            return false
        }
        return true
    }

    fun remove(userAwardId: Int) {
        draft.update { current ->
            current.copy(
                placed = current.placed.filterNot { it.userAwardId == userAwardId },
                selectedId = current.selectedId.takeIf { it != userAwardId },
            )
        }
    }

    fun save() {
        val current = draft.value
        if (current.isSaving || !current.seeded) return
        val placed = current.placed.onCard(available)
        if (!CardStickerEditing.hasChanges(placed, current.initial)) {
            eventChannel.trySend(CardStickersEvent.Saved)
            return
        }
        draft.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val userId = ownerId.first()
            try {
                if (userId == null) throw AwardsError.Unavailable
                repository.setCardStickers(userId, placed.map { it.userAwardId to it.placement })
                eventChannel.trySend(CardStickersEvent.Saved)
            } catch (error: AwardsError) {
                draft.update { it.copy(isSaving = false) }
                eventChannel.trySend(CardStickersEvent.SaveFailed(error))
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                draft.update { it.copy(isSaving = false) }
                if (!error.isShownAsRateLimitAlert) throw error
            }
        }
    }

    private companion object {
        const val TAG = "CardStickers"
    }
}

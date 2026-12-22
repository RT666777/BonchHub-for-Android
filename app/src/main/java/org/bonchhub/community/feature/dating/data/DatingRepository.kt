package org.bonchhub.community.feature.dating.data

import android.net.Uri
import androidx.compose.runtime.Immutable
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.media.ImageDownscaler
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.academicinfo.data.AcademicInfoRepository
import org.bonchhub.community.feature.academicinfo.domain.AcademicField
import org.bonchhub.community.feature.dating.domain.DatingAcademic
import org.bonchhub.community.feature.dating.domain.DatingBadgeSource
import org.bonchhub.community.feature.dating.domain.DatingFilters
import org.bonchhub.community.feature.dating.domain.DatingIncomingLike
import org.bonchhub.community.feature.dating.domain.DatingLikeResult
import org.bonchhub.community.feature.dating.domain.DatingLikeTarget
import org.bonchhub.community.feature.dating.domain.DatingMatch
import org.bonchhub.community.feature.dating.domain.DatingOwnProfile
import org.bonchhub.community.feature.dating.domain.DatingPhoto
import org.bonchhub.community.feature.dating.domain.DatingProfile
import org.bonchhub.community.feature.dating.domain.DatingProfileDraft
import org.bonchhub.community.feature.dating.domain.DatingQuota
import org.bonchhub.community.feature.dating.domain.DatingRules
import org.bonchhub.community.feature.dating.domain.DatingSentLike
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

sealed interface DatingPhase {
    data object Idle : DatingPhase
    data object Loading : DatingPhase
    data object SignedOut : DatingPhase
    data object NeedsProfile : DatingPhase
    data object Ready : DatingPhase
    data class Failed(val error: Throwable) : DatingPhase
}

sealed interface DatingLoad {
    data object Loading : DatingLoad
    data object Loaded : DatingLoad
    data class Failed(val error: Throwable) : DatingLoad
}

@Immutable
data class DatingState(
    val userId: String? = null,
    val firstName: String = "",
    val phase: DatingPhase = DatingPhase.Idle,
    val own: DatingOwnProfile? = null,
    val viewerAcademic: DatingAcademic? = null,
    val viewerVerified: Boolean = false,

    val deck: List<DatingProfile> = emptyList(),
    val deckLoad: DatingLoad = DatingLoad.Loading,
    val deckHasSkipped: Boolean = false,
    val quota: DatingQuota? = null,
    val undoCandidate: DatingProfile? = null,
    val filters: DatingFilters = DatingFilters(),

    val likes: List<DatingIncomingLike> = emptyList(),
    val likesLoad: DatingLoad = DatingLoad.Loading,
    val unseenLikes: Int = 0,
    val matches: List<DatingMatch> = emptyList(),
    val sentLikes: List<DatingSentLike> = emptyList(),

    val blocked: List<DatingProfile> = emptyList(),
    val blockedLoad: DatingLoad = DatingLoad.Loading,

    val presentedMatch: DatingMatch? = null,
) {
    val availableModes get() = own?.content?.modes.orEmpty()
}

@Singleton
class DatingRepository @Inject constructor(
    private val remote: DatingRemoteDataSource,
    private val local: DatingLocalStore,
    private val academicInfo: AcademicInfoRepository,
    private val images: ImageDownscaler,
    private val clock: AppClock,
    accounts: AccountRepository,
    @param:ApplicationScope private val scope: CoroutineScope,
) : DatingBadgeSource {
    private val mutableState = MutableStateFlow(DatingState())
    val state: StateFlow<DatingState> = mutableState.asStateFlow()

    private val mutableWizard = MutableStateFlow(StoredWizard())

    val wizard: StateFlow<StoredWizard> = mutableWizard.asStateFlow()

    private var session = 0
    private val refreshLock = Mutex()
    private var refreshing: Deferred<Unit>? = null
    private var lastRefresh: Instant? = null

    private var deckGeneration = 0
    private var deckCursor: String? = null
    private var loadingMore = false

    private val locallyRemoved = mutableSetOf<String>()
    private var undoExpiry: Job? = null

    private var pendingMatch: DatingMatch? = null

    init {
        scope.launch {
            accounts.account
                .map { it?.userId to it?.firstName.orEmpty() }
                .distinctUntilChanged()
                .collect { (userId, firstName) -> switchAccount(userId, firstName) }
        }
    }

    private suspend fun switchAccount(userId: String?, firstName: String) {
        val current = mutableState.value
        if (userId == current.userId) {
            if (firstName != current.firstName) mutableState.update { it.copy(firstName = firstName) }
            return
        }
        clearSession()
        if (userId == null) {
            if (current.userId != null) local.eraseAll()
            mutableWizard.value = StoredWizard()
            mutableState.value = DatingState(phase = DatingPhase.SignedOut)
            return
        }
        mutableState.value = DatingState(
            userId = userId,
            firstName = firstName,
            filters = local.filters(userId),
        )
        mutableWizard.value = local.wizard(userId, keepPhoto = ::isPhotoUsable)
        scope.launch { observeViewerAcademic(userId) }
    }

    private suspend fun observeViewerAcademic(userId: String) {
        val owner = session
        academicInfo.section.observe(userId).collect { info ->
            if (owner != session) return@collect
            val faculty = info?.takeIf { it.isVisible(AcademicField.FACULTY) }?.values?.get(AcademicField.FACULTY)
            val course = info?.takeIf { it.isVisible(AcademicField.COURSE) }?.values?.get(AcademicField.COURSE)?.toIntOrNull()
            val academic = DatingAcademic(faculty, course).takeUnless { it.isEmpty }
            mutableState.update { it.copy(viewerAcademic = academic, viewerVerified = info?.values?.isNotEmpty() == true) }
        }
    }

    private fun clearSession() {
        session += 1
        refreshing?.cancel()
        refreshing = null
        lastRefresh = null
        deckGeneration += 1
        deckCursor = null
        locallyRemoved.clear()
        undoExpiry?.cancel()
        pendingMatch = null
    }

    private fun isPhotoUsable(photo: DatingPhoto): Boolean =
        BuildConfig.USE_MOCK_DATA || !(photo.url.startsWith("file:") || photo.url.startsWith("$DATING_DEMO_SCHEME:"))

    suspend fun start(force: Boolean = false) {
        val userId = mutableState.value.userId ?: return
        val pending = refreshLock.withLock {
            refreshing?.takeIf { it.isActive }?.let { return@withLock it }
            val fresh = lastRefresh?.let { clock.instant().toEpochMilli() - it.toEpochMilli() < FRESHNESS_MILLIS } == true
            val phase = mutableState.value.phase
            if (!force && fresh && (phase == DatingPhase.Ready || phase == DatingPhase.NeedsProfile)) return
            scope.async { loadMe(userId) }.also { refreshing = it }
        }
        runCatching { pending.await() }
    }

    suspend fun retry() = start(force = true)

    private suspend fun loadMe(userId: String) {
        val owner = session
        if (mutableState.value.own == null) mutableState.update { it.copy(phase = DatingPhase.Loading) }
        try {
            val loaded = remote.me()
            if (owner != session) return
            mutableState.update { it.copy(own = loaded) }
            if (loaded == null) {
                mutableState.update { it.copy(phase = DatingPhase.NeedsProfile) }
            } else {
                coroutineScope {
                    listOf(async { reloadDeck(keepingCurrent = true) }, async { reloadLikes() }).awaitAll()
                }
                if (owner != session) return
                mutableState.update { it.copy(phase = DatingPhase.Ready) }
            }
            lastRefresh = clock.instant()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            if (owner != session) return
            if (error is DatingException.SignInRequired) {
                mutableState.update { it.copy(phase = DatingPhase.SignedOut) }
            } else if (mutableState.value.own == null) {
                mutableState.update { it.copy(phase = DatingPhase.Failed(error)) }
            }
        }
    }

    override fun observeUnseenLikes(): Flow<Int> = state
        .map { it.unseenLikes }
        .distinctUntilChanged()
        .onStart { scope.launch { start() } }

    suspend fun publish(draft: DatingProfileDraft) {
        val saved = save(draft)
        mutableState.update { it.copy(own = saved) }
        coroutineScope {
            listOf(async { reloadDeck() }, async { reloadLikes() }).awaitAll()
        }
        lastRefresh = clock.instant()
    }

    fun showPublished() {
        if (mutableState.value.own != null) mutableState.update { it.copy(phase = DatingPhase.Ready) }
    }

    suspend fun update(draft: DatingProfileDraft) {
        val before = mutableState.value.own?.content
        val modesChanged = draft.modes != before?.modes || draft.gender != before?.gender ||
            draft.audience != before?.audience || draft.hidesFromClassmates != before?.hidesFromClassmates
        val saved = save(draft)
        mutableState.update { it.copy(own = saved) }
        val filters = mutableState.value.filters
        if (filters.mode != null && filters.mode !in saved.content.modes) {
            setFilters(filters.copy(mode = null))
        } else if (modesChanged) {
            scope.launch { reloadDeck() }
        }
        scope.launch { reloadLikes() }
    }

    private suspend fun save(draft: DatingProfileDraft): DatingOwnProfile {
        val normalized = DatingRules.normalized(draft)
        DatingRules.issues(normalized).firstOrNull()?.let { throw DatingDraftInvalidException(it) }
        return remote.save(normalized)
    }

    suspend fun uploadPhoto(uri: Uri): DatingPhoto {
        val jpeg = try {
            images.croppedJpeg(
                uri = uri,
                aspect = DatingRules.PHOTO_ASPECT,
                verticalBias = PHOTO_VERTICAL_BIAS,
                maxDimension = PHOTO_MAX_DIMENSION,
                maxBytes = PHOTO_MAX_BYTES,
            )
        } catch (error: java.io.IOException) {
            throw DatingException.Refused("photo_unreadable", null)
        }
        return remote.uploadPhoto(jpeg)
    }

    suspend fun setPaused(paused: Boolean) {
        val saved = remote.setPaused(paused)
        mutableState.update { it.copy(own = saved) }
    }

    suspend fun deleteProfile() {
        remote.deleteProfile()
        deckGeneration += 1
        undoExpiry?.cancel()
        val userId = mutableState.value.userId
        if (userId != null) local.saveFilters(userId, DatingFilters())
        mutableState.update {
            it.copy(
                own = null,
                deck = emptyList(),
                deckLoad = DatingLoad.Loading,
                likes = emptyList(),
                likesLoad = DatingLoad.Loading,
                matches = emptyList(),
                sentLikes = emptyList(),
                undoCandidate = null,
                unseenLikes = 0,
                filters = DatingFilters(),
                phase = DatingPhase.NeedsProfile,
            )
        }
    }

    fun updateWizard(draft: DatingProfileDraft) {
        mutableWizard.update { it.copy(draft = draft) }
        persistWizard()
    }

    fun setWizardStep(step: DatingRules.WizardStep) {
        mutableWizard.update { it.copy(step = step) }
        persistWizard()
    }

    fun clearWizard() {
        mutableWizard.value = StoredWizard()
        val userId = mutableState.value.userId ?: return
        scope.launch { local.clearWizard(userId) }
    }

    private fun persistWizard() {
        val userId = mutableState.value.userId ?: return
        val value = mutableWizard.value
        scope.launch { local.saveWizard(userId, value.draft, value.step) }
    }

    fun setFilters(filters: DatingFilters) {
        val current = mutableState.value
        if (filters == current.filters) return
        mutableState.update { it.copy(filters = filters) }
        current.userId?.let { userId -> scope.launch { local.saveFilters(userId, filters) } }
        scope.launch { reloadDeck() }
    }

    suspend fun reloadDeck(keepingCurrent: Boolean = false) {
        if (mutableState.value.own == null) return
        deckGeneration += 1
        val generation = deckGeneration
        if (mutableState.value.deckLoad != DatingLoad.Loaded) mutableState.update { it.copy(deckLoad = DatingLoad.Loading) }
        try {
            val page = remote.deck(mutableState.value.filters, cursor = null)
            if (generation != deckGeneration) return
            mutableState.update { state ->
                var profiles = page.profiles.filterNot { it.id in locallyRemoved }
                val current = state.deck.firstOrNull()
                if (keepingCurrent && current != null) {
                    profiles = listOf(current) + profiles.filterNot { it.id == current.id }
                }
                deckCursor = page.nextCursor
                state.copy(
                    deck = profiles,
                    deckHasSkipped = page.hasSkipped,
                    quota = page.quota,
                    deckLoad = DatingLoad.Loaded,
                )
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            if (generation != deckGeneration) return
            if (mutableState.value.deckLoad != DatingLoad.Loaded) mutableState.update { it.copy(deckLoad = DatingLoad.Failed(error)) }
        }
    }

    private suspend fun loadMoreIfNeeded() {
        val cursor = deckCursor ?: return
        if (mutableState.value.deck.size >= DECK_RESTOCK_BELOW || loadingMore) return
        loadingMore = true
        val generation = deckGeneration
        try {
            val page = remote.deck(mutableState.value.filters, cursor)
            if (generation != deckGeneration) return
            mutableState.update { state ->
                val known = state.deck.map { it.id }.toSet() + locallyRemoved
                deckCursor = page.nextCursor
                state.copy(
                    deck = state.deck + page.profiles.filterNot { it.id in known },
                    deckHasSkipped = page.hasSkipped,
                    quota = page.quota,
                )
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
        } finally {
            loadingMore = false
        }
    }

    suspend fun like(profile: DatingProfile, target: DatingLikeTarget, comment: String?) {
        try {
            val result = remote.like(profile.id, target, comment, mutableState.value.filters.mode)
            mutableState.update { it.copy(quota = result.quota) }
            if (result is DatingLikeResult.Matched) pendingMatch = result.match
            scope.launch { reloadConnections() }
        } catch (exhausted: DatingException.QuotaExhausted) {
            mutableState.update { state ->
                state.copy(quota = state.quota?.copy(remaining = 0, resetsAt = exhausted.resetsAt))
            }
            throw exhausted
        }
    }

    fun completeLike(profileId: String) {
        val match = pendingMatch
        pendingMatch = null
        mutableState.update { state ->
            state.copy(deck = state.deck.filterNot { it.id == profileId }, presentedMatch = match ?: state.presentedMatch)
        }
        scope.launch { loadMoreIfNeeded() }
    }

    fun skip(profile: DatingProfile) {
        mutableState.update { state ->
            state.copy(deck = state.deck.filterNot { it.id == profile.id }, undoCandidate = profile, deckHasSkipped = true)
        }
        undoExpiry?.cancel()
        undoExpiry = scope.launch {
            delay(DatingRules.UNDO_WINDOW_MILLIS)
            mutableState.update { if (it.undoCandidate?.id == profile.id) it.copy(undoCandidate = null) else it }
        }
        locallyRemoved += profile.id
        val owner = session
        scope.launch {
            runCatching { remote.skip(profile.id) }
            if (owner != session) return@launch
            locallyRemoved -= profile.id
            loadMoreIfNeeded()
        }
    }

    fun undoSkip() {
        val profile = mutableState.value.undoCandidate ?: return
        undoExpiry?.cancel()
        locallyRemoved -= profile.id
        mutableState.update { state ->
            state.copy(undoCandidate = null, deck = listOf(profile) + state.deck.filterNot { it.id == profile.id })
        }
        scope.launch { runCatching { remote.undoSkip(profile.id) } }
    }

    suspend fun showSkippedAgain() {
        remote.resetSkipped()
        mutableState.update { it.copy(undoCandidate = null) }
        reloadDeck()
    }

    fun reported(profile: DatingProfile) {
        mutableState.update { state -> state.copy(deck = state.deck.filterNot { it.id == profile.id }) }
        locallyRemoved += profile.id
        val owner = session
        scope.launch {
            runCatching { remote.skip(profile.id) }
            if (owner != session) return@launch
            locallyRemoved -= profile.id
            loadMoreIfNeeded()
        }
    }

    suspend fun reloadLikes() {
        if (mutableState.value.own == null) return
        if (mutableState.value.likesLoad != DatingLoad.Loaded) mutableState.update { it.copy(likesLoad = DatingLoad.Loading) }
        val owner = session
        try {
            val page = coroutineScope {
                val connections = async { reloadConnections() }
                val incoming = remote.incomingLikes(cursor = null)
                connections.await()
                incoming
            }
            if (owner != session) return
            mutableState.update { state ->
                state.copy(likes = page.likes, unseenLikes = page.likes.count { it.isNew }, likesLoad = DatingLoad.Loaded)
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            if (owner != session) return
            if (mutableState.value.likesLoad != DatingLoad.Loaded) mutableState.update { it.copy(likesLoad = DatingLoad.Failed(error)) }
        }
    }

    suspend fun reloadConnections() {
        if (mutableState.value.own == null) return
        val owner = session
        val (matches, sent) = coroutineScope {
            val matches = async { runCatchingDating { remote.matches() } }
            val sent = async { runCatchingDating { remote.sentLikes() } }
            matches.await() to sent.await()
        }
        if (owner != session) return
        mutableState.update { state ->
            state.copy(matches = matches ?: state.matches, sentLikes = sent ?: state.sentLikes)
        }
    }

    fun markLikesSeen() {
        val state = mutableState.value
        if (state.unseenLikes == 0) return
        val ids = state.likes.filter { it.isNew }.map { it.id }
        mutableState.update { it.copy(unseenLikes = 0) }
        scope.launch { runCatching { remote.markLikesSeen(ids) } }
    }

    suspend fun respond(like: DatingIncomingLike) {
        val target = like.profile.mainPhoto?.let { DatingLikeTarget.Photo(it.id) } ?: like.target
        val result = remote.like(like.profile.id, target, comment = null, mode = like.mode)
        mutableState.update { state ->
            state.copy(
                quota = result.quota,
                likes = state.likes.filterNot { it.id == like.id },
                presentedMatch = (result as? DatingLikeResult.Matched)?.match ?: state.presentedMatch,
            )
        }
        scope.launch { reloadConnections() }
    }

    fun dismiss(like: DatingIncomingLike) {
        mutableState.update { state -> state.copy(likes = state.likes.filterNot { it.id == like.id }) }
        scope.launch { runCatching { remote.dismissLike(like.id) } }
    }

    suspend fun withdraw(like: DatingSentLike) {
        val before = mutableState.value.sentLikes
        mutableState.update { state -> state.copy(sentLikes = state.sentLikes.filterNot { it.id == like.id }) }
        try {
            remote.withdrawLike(like.id)
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            mutableState.update { it.copy(sentLikes = before) }
            throw error
        }
    }

    fun dismissPresentedMatch() {
        mutableState.update { it.copy(presentedMatch = null) }
    }

    suspend fun block(profile: DatingProfile) {
        remote.block(profile.id)
        mutableState.update { state ->
            state.copy(
                deck = state.deck.filterNot { it.id == profile.id },
                likes = state.likes.filterNot { it.profile.id == profile.id },
                matches = state.matches.filterNot { it.peerUserId == profile.id },
                sentLikes = state.sentLikes.filterNot { it.id == profile.id },
                undoCandidate = state.undoCandidate?.takeUnless { it.id == profile.id },
            )
        }
        scope.launch { loadMoreIfNeeded() }
    }

    suspend fun unblock(profile: DatingProfile) {
        remote.unblock(profile.id)
        mutableState.update { state -> state.copy(blocked = state.blocked.filterNot { it.id == profile.id }) }
        scope.launch {
            listOf(async { reloadDeck(keepingCurrent = true) }, async { reloadLikes() }).awaitAll()
        }
    }

    suspend fun loadBlocked() {
        if (mutableState.value.blockedLoad != DatingLoad.Loaded) mutableState.update { it.copy(blockedLoad = DatingLoad.Loading) }
        try {
            val blocked = remote.blocked()
            mutableState.update { it.copy(blocked = blocked, blockedLoad = DatingLoad.Loaded) }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            if (mutableState.value.blockedLoad != DatingLoad.Loaded) mutableState.update { it.copy(blockedLoad = DatingLoad.Failed(error)) }
        }
    }

    private suspend fun <T> runCatchingDating(block: suspend () -> T): T? = try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        null
    }

    private companion object {
        const val FRESHNESS_MILLIS = 60_000L
        const val DECK_RESTOCK_BELOW = 3

        const val PHOTO_VERTICAL_BIAS = 0.35f
        const val PHOTO_MAX_DIMENSION = 2048
        const val PHOTO_MAX_BYTES = 3 * 1024 * 1024
    }
}

class DatingDraftInvalidException(val issue: DatingRules.Issue) : Exception()

val Throwable.needsDatingMessage: Boolean get() = !isShownAsRateLimitAlert

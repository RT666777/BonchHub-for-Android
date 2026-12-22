package org.bonchhub.community.feature.dating.data

import android.content.Context
import android.net.Uri
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.account.LinkedAccount
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.mock.MockUniversity
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.academicinfo.data.MockAcademicInfoRemoteDataSource
import org.bonchhub.community.feature.dating.domain.DatingAcademic
import org.bonchhub.community.feature.dating.domain.DatingDeckPage
import org.bonchhub.community.feature.dating.domain.DatingFilters
import org.bonchhub.community.feature.dating.domain.DatingIncomingLike
import org.bonchhub.community.feature.dating.domain.DatingLikeResult
import org.bonchhub.community.feature.dating.domain.DatingLikeTarget
import org.bonchhub.community.feature.dating.domain.DatingLikesPage
import org.bonchhub.community.feature.dating.domain.DatingMatch
import org.bonchhub.community.feature.dating.domain.DatingMode
import org.bonchhub.community.feature.dating.domain.DatingOwnProfile
import org.bonchhub.community.feature.dating.domain.DatingPhoto
import org.bonchhub.community.feature.dating.domain.DatingProfile
import org.bonchhub.community.feature.dating.domain.DatingProfileDraft
import org.bonchhub.community.feature.dating.domain.DatingProfileStatus
import org.bonchhub.community.feature.dating.domain.DatingQuota
import org.bonchhub.community.feature.dating.domain.DatingRules
import org.bonchhub.community.feature.dating.domain.DatingSentLike
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Duration
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MockDatingRemoteDataSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val university: MockUniversitySource,
    private val accounts: AccountRepository,
    private val academicInfo: MockAcademicInfoRemoteDataSource,
    private val clock: AppClock,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : DatingRemoteDataSource {
    private val mutex = Mutex()
    private var server: DatingDemoServer? = null

    private val photoDirectory: File get() = File(context.cacheDir, DEMO_PHOTO_DIRECTORY)

    override suspend fun me(): DatingOwnProfile? = withServer { me() }

    override suspend fun save(draft: DatingProfileDraft): DatingOwnProfile {
        val saved = withServer { save(draft) }
        prunePhotos(keep = saved.content.photos.map { it.id }.toSet())
        return saved
    }

    override suspend fun uploadPhoto(jpeg: ByteArray): DatingPhoto {
        accounts.account.first() ?: throw DatingException.SignInRequired()
        university.simulateNetworkLatency()
        val id = UUID.randomUUID().toString()
        val file = withContext(ioDispatcher) {
            photoDirectory.mkdirs()
            File(photoDirectory, "$id.jpg").also { it.writeBytes(jpeg) }
        }
        val url = Uri.fromFile(file).toString()
        return DatingPhoto(id = id, url = url, fullUrl = url)
    }

    override suspend fun setPaused(paused: Boolean): DatingOwnProfile = withServer { setPaused(paused) }

    override suspend fun deleteProfile() {
        withServer { deleteProfile() }
        prunePhotos(keep = emptySet())
    }

    override suspend fun deck(filters: DatingFilters, cursor: String?): DatingDeckPage = withServer { deck(filters, cursor) }

    override suspend fun like(userId: String, target: DatingLikeTarget, comment: String?, mode: DatingMode?): DatingLikeResult =
        withServer { like(userId, target, comment, mode) }

    override suspend fun skip(userId: String): Unit = withServer { skip(userId) }

    override suspend fun undoSkip(userId: String): Unit = withServer { undoSkip(userId) }

    override suspend fun resetSkipped(): Unit = withServer { resetSkipped() }

    override suspend fun incomingLikes(cursor: String?): DatingLikesPage = withServer { incomingLikes() }

    override suspend fun markLikesSeen(ids: List<String>): Unit = withServer { markLikesSeen(ids) }

    override suspend fun dismissLike(id: String): Unit = withServer { dismissLike(id) }

    override suspend fun matches(): List<DatingMatch> = withServer { matches() }

    override suspend fun sentLikes(): List<DatingSentLike> = withServer { sentLikes() }

    override suspend fun withdrawLike(userId: String): Unit = withServer { withdrawLike(userId) }

    override suspend fun block(userId: String): Unit = withServer { block(userId) }

    override suspend fun unblock(userId: String): Unit = withServer { unblock(userId) }

    override suspend fun blocked(): List<DatingProfile> = withServer { blocked() }

    private suspend fun <T> withServer(block: DatingDemoServer.() -> T): T {
        val account = accounts.account.first() ?: throw DatingException.SignInRequired()
        university.simulateNetworkLatency()
        val catalog = university.catalog()
        val shown = academicInfo.publicValues()
        return mutex.withLock {
            val current = server?.takeIf { it.viewer.userId == account.userId }
                ?: DatingDemoServer(
                    viewer = viewerOf(catalog, account, shown),
                    seeds = datingDemoSeeds(messengerPeersOf(catalog)),
                    clock = clock,
                ).also { server = it }
            current.block()
        }
    }

    private suspend fun prunePhotos(keep: Set<String>) = withContext(ioDispatcher) {
        photoDirectory.listFiles()?.forEach { file ->
            if (file.nameWithoutExtension !in keep) file.delete()
        }
    }
}

internal fun messengerPeersOf(catalog: MockUniversity): List<DatingDemoPeer> = catalog.students
    .filter { it != catalog.demoStudent }
    .sortedBy { catalog.studentIdOf(it) }
    .take(DATING_DEMO_PEER_COUNT)
    .map { DatingDemoPeer(userId = catalog.studentIdOf(it), firstName = it.substringBefore(' ')) }

private fun viewerOf(catalog: MockUniversity, account: LinkedAccount, shown: Map<String, String>): DatingDemoViewer {
    val values = catalog.studentAcademicValues(catalog.demoStudent)
    val academic = DatingAcademic(
        faculty = shown["faculty"],
        course = shown["course"]?.toIntOrNull(),
    ).takeUnless { it.isEmpty }
    return DatingDemoViewer(
        userId = account.userId,
        firstName = account.firstName.trim().substringBefore(' ')
            .ifBlank { catalog.demoStudent.substringBefore(' ') },
        academic = academic,
        isVerifiedStudent = true,
        groupId = values["group"],
    )
}

private const val DEMO_PHOTO_DIRECTORY = "dating_demo"

internal const val DATING_DEMO_PAGE_SIZE = 10

internal data class DatingDemoViewer(
    val userId: String,
    val firstName: String,
    val academic: DatingAcademic?,
    val isVerifiedStudent: Boolean,
    val groupId: String?,
)

internal class DatingDemoServer(
    val viewer: DatingDemoViewer,
    private val seeds: List<DatingDemoSeed>,
    private val clock: AppClock,
    private val dailyLimit: Int = DatingRules.DAILY_LIKE_LIMIT,
    private val pageSize: Int = DATING_DEMO_PAGE_SIZE,
) {
    private var own: DatingOwnProfile? = null
    private val blockedIds = mutableListOf<String>()

    private val likedIds = mutableSetOf<String>()
    private val skippedIds = mutableListOf<String>()
    private val likesSentAt = mutableListOf<Instant>()
    private val matchList = mutableListOf<DatingMatch>()
    private val sent = mutableListOf<DatingSentLike>()
    private val seenLikeIds = mutableSetOf<String>()

    private val dismissedLikeIds = mutableSetOf<String>()

    private val revokedLikeIds = mutableSetOf<String>()

    private val seedsById = seeds.associateBy { it.profile.id }

    fun me(): DatingOwnProfile? = own

    fun save(draft: DatingProfileDraft): DatingOwnProfile {
        val normalized = DatingRules.normalized(draft)
        val birth = normalized.birthDate
        if (birth != null && DatingRules.age(birth, clock.today()) < DatingRules.MIN_AGE) {
            throw DatingException.Refused("too_young", "Знакомства доступны с ${DatingRules.MIN_AGE} лет.")
        }
        if (DatingRules.issues(normalized).isNotEmpty()) {
            throw DatingException.Refused("profile_invalid", "Анкета заполнена не полностью.")
        }
        val profile = DatingOwnProfile(
            userId = viewer.userId,
            firstName = viewer.firstName,
            content = normalized,
            status = own?.status ?: DatingProfileStatus.Active,
            academic = viewer.academic.takeIf { normalized.showsAcademic },
            isVerifiedStudent = viewer.isVerifiedStudent,
            createdAt = own?.createdAt ?: clock.instant(),
        )
        own = profile
        return profile
    }

    fun setPaused(paused: Boolean): DatingOwnProfile {
        val profile = own ?: throw DatingException.ProfileRequired()
        if (profile.isHiddenByModeration) return profile
        return profile.copy(status = if (paused) DatingProfileStatus.Paused else DatingProfileStatus.Active)
            .also { own = it }
    }

    fun deleteProfile() {
        own = null
        likedIds.clear()
        skippedIds.clear()
        matchList.clear()
        sent.clear()
        dismissedLikeIds.clear()
        seenLikeIds.clear()
    }

    fun deck(filters: DatingFilters, cursor: String?): DatingDeckPage {
        val me = viewerCandidate() ?: throw DatingException.ProfileRequired()
        val pending = currentIncoming().map { it.profile.id }.toSet()
        val excluded = likedIds + skippedIds + blockedIds + matchedIds() + pending
        val visible = seeds
            .filter { it.profile.id !in excluded }
            .filter { DatingRules.isVisible(it.candidate, me, filters.mode, filters) }
            .map { it.profile }

        val start = cursor?.let { id -> visible.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.plus(1) } ?: 0
        val page = visible.drop(start).take(pageSize)
        val hasMore = start + page.size < visible.size
        return DatingDeckPage(
            profiles = page,
            nextCursor = if (hasMore) page.lastOrNull()?.id else null,
            quota = quota(),
            hasSkipped = skippedIds.isNotEmpty(),
        )
    }

    fun like(userId: String, target: DatingLikeTarget, comment: String?, mode: DatingMode?): DatingLikeResult {
        val me = viewerCandidate() ?: throw DatingException.ProfileRequired()
        if (own?.isHiddenByModeration == true) {
            throw DatingException.Refused(
                "profile_hidden",
                "Анкета скрыта модерацией — пока её проверяют, лайки ставить нельзя.",
            )
        }
        val seed = seedsById[userId]?.takeIf { userId !in blockedIds } ?: throw DatingException.NotFound()
        val now = clock.instant()

        val theirs = incomingOf(seed)
        if (theirs != null) {
            likedIds += userId
            skippedIds -= userId
            val match = DatingMatch(
                id = "match-$userId",
                profile = seed.profile,
                target = theirs.target,
                startedByMe = false,
                comment = theirs.comment,
                mode = theirs.mode,
                peerUserId = userId,
                createdAt = now,
            )
            remember(match)
            return DatingLikeResult.Matched(match, quota())
        }
        matchList.firstOrNull { it.peerUserId == userId }?.let { return DatingLikeResult.Matched(it, quota()) }
        if (sent.any { it.id == userId }) return DatingLikeResult.Sent(quota())

        val allowance = quota()
        if (allowance.isExhausted) throw DatingException.QuotaExhausted(allowance.resetsAt)
        likesSentAt += now
        likedIds += userId
        skippedIds -= userId

        val sharedMode = DatingRules.sharedMode(me, seed.candidate, mode) ?: mode ?: DatingMode.FRIENDSHIP
        val cleanComment = comment?.trim()?.takeIf { it.isNotEmpty() }?.let { DatingRules.clamp(it, DatingRules.COMMENT_LIMIT) }
        if (seed.likesMe) {
            val match = DatingMatch(
                id = "match-$userId",
                profile = seed.profile,
                target = target,
                startedByMe = true,
                comment = cleanComment,
                mode = sharedMode,
                peerUserId = userId,
                createdAt = now,
            )
            remember(match)
            return DatingLikeResult.Matched(match, quota())
        }
        sent.removeAll { it.id == userId }
        sent.add(
            0,
            DatingSentLike(
                id = userId,
                profile = seed.profile,
                target = target,
                comment = cleanComment,
                mode = sharedMode,
                createdAt = now,
            ),
        )
        return DatingLikeResult.Sent(quota())
    }

    fun skip(userId: String) {
        skippedIds -= userId
        skippedIds += userId
    }

    fun undoSkip(userId: String) {
        skippedIds -= userId
    }

    fun resetSkipped() {
        skippedIds.clear()
    }

    fun incomingLikes(): DatingLikesPage {
        if (own == null) throw DatingException.ProfileRequired()
        return DatingLikesPage(likes = currentIncoming(), nextCursor = null)
    }

    fun markLikesSeen(ids: List<String>) {
        seenLikeIds += ids
    }

    fun dismissLike(id: String) {
        dismissedLikeIds += id
        seeds.firstOrNull { likeIdOf(it) == id }?.let { skip(it.profile.id) }
    }

    fun matches(): List<DatingMatch> = matchList.filter { it.peerUserId !in blockedIds }

    fun sentLikes(): List<DatingSentLike> = sent.filter { it.id !in blockedIds }

    fun withdrawLike(userId: String) {
        sent.removeAll { it.id == userId }
        if (userId !in skippedIds) skippedIds += userId
    }

    fun block(userId: String) {
        if (userId !in blockedIds) blockedIds += userId
        sent.removeAll { it.id == userId }
        matchList.removeAll { it.peerUserId == userId }
        likedIds -= userId
        seedsById[userId]?.let { revokedLikeIds += likeIdOf(it) }
    }

    fun unblock(userId: String) {
        blockedIds -= userId
        likedIds -= userId
        skippedIds -= userId
    }

    fun blocked(): List<DatingProfile> = blockedIds.mapNotNull { seedsById[it]?.profile }

    fun quota(): DatingQuota = DatingRules.quota(likesSentAt, clock.instant(), dailyLimit)

    private fun matchedIds(): Set<String> = matchList.map { it.peerUserId }.toSet()

    private fun remember(match: DatingMatch) {
        sent.removeAll { it.id == match.peerUserId }
        matchList.removeAll { it.peerUserId == match.peerUserId }
        matchList.add(0, match)
    }

    private fun likeIdOf(seed: DatingDemoSeed): String = "like-${seed.profile.id}"

    private fun currentIncoming(): List<DatingIncomingLike> = seeds
        .mapNotNull(::incomingOf)
        .filter { it.id !in dismissedLikeIds && it.profile.id !in likedIds }
        .sortedByDescending { it.createdAt }

    private fun incomingOf(seed: DatingDemoSeed): DatingIncomingLike? {
        val prepared = seed.incoming ?: return null
        val profile = own ?: return null
        val photos = profile.content.photos.takeIf { it.isNotEmpty() } ?: return null
        val me = viewerCandidate() ?: return null
        val id = likeIdOf(seed)
        val other = seed.profile.id
        if (other in blockedIds || other in matchedIds() || id in revokedLikeIds) return null
        val mode = DatingRules.sharedMode(me, seed.candidate, null) ?: return null

        val main = DatingLikeTarget.Photo(photos.first().id)
        val answers = profile.content.answers
        val target = when (prepared.target) {
            DatingDemoIncomingTarget.MAIN_PHOTO -> main
            DatingDemoIncomingTarget.LAST_PHOTO -> DatingLikeTarget.Photo(photos.last().id)
            DatingDemoIncomingTarget.FIRST_ANSWER -> answers.firstOrNull()?.let { DatingLikeTarget.Prompt(it.promptId) } ?: main
            DatingDemoIncomingTarget.LAST_ANSWER -> answers.lastOrNull()?.let { DatingLikeTarget.Prompt(it.promptId) } ?: main
        }
        return DatingIncomingLike(
            id = id,
            profile = seed.profile,
            target = target,
            comment = prepared.comment,
            mode = mode,
            createdAt = clock.instant().minus(Duration.ofMinutes((prepared.hoursAgo * 60).toLong())),
            isNew = id !in seenLikeIds,
        )
    }

    private fun viewerCandidate(): DatingRules.Candidate? {
        val profile = own ?: return null
        return DatingRules.Candidate(
            profile = DatingRules.preview(
                draft = profile.content,
                userId = viewer.userId,
                firstName = profile.firstName,
                academic = profile.academic,
                isVerifiedStudent = profile.isVerifiedStudent,
                today = clock.today(),
            ),
            gender = profile.content.gender,
            audience = profile.content.audience,
            groupId = viewer.groupId,
            hidesFromClassmates = profile.content.hidesFromClassmates,
            isPaused = profile.status == DatingProfileStatus.Paused,
        )
    }

}

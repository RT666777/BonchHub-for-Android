package org.bonchhub.community.feature.feed.data

import org.bonchhub.community.testing.serverOnlyLkAccess
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import org.bonchhub.community.core.account.AccountRemoteDataSource
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.account.SessionTokens
import org.bonchhub.community.core.account.TokenStore
import org.bonchhub.community.core.media.ImageDownscaler
import org.bonchhub.community.core.report.ReportRequest
import org.bonchhub.community.core.report.ReportsRemoteDataSource
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.messenger.data.realtime.RealtimeTopics
import org.bonchhub.community.feature.messenger.data.realtime.TopicFrame
import org.bonchhub.community.feature.wall.data.WallAuthorDto
import org.bonchhub.community.feature.wall.data.WallPostDto
import org.bonchhub.community.feature.wall.data.WallPostStore
import org.bonchhub.community.feature.wall.data.WallReactionDto
import org.bonchhub.community.feature.wall.data.WallReactionUpdateDto
import org.bonchhub.community.feature.wall.data.WallRemoteDataSource
import org.bonchhub.community.feature.wall.data.WallReports
import org.bonchhub.community.feature.wall.data.WallRepository
import org.bonchhub.community.feature.wall.data.WallUploadedPhotoDto
import org.bonchhub.community.testing.wireJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.lang.reflect.Proxy
import java.time.Instant

internal const val VIEWER_A = "viewer-a"
internal const val VIEWER_B = "viewer-b"

internal val StartOfTest: Instant = Instant.parse("2026-10-30T12:00:00Z")

internal class FakeClock(var now: Instant = StartOfTest) : AppClock {
    override fun instant(): Instant = now

    fun advanceSeconds(seconds: Long) {
        now = now.plusSeconds(seconds)
    }
}

internal class FakeTokenStore(viewer: String?) : TokenStore {
    private val state = MutableStateFlow(viewer?.let(::sessionOf))
    override val tokens: StateFlow<SessionTokens?> = state

    fun signIn(viewer: String?) {
        state.value = viewer?.let(::sessionOf)
    }

    override suspend fun read(): SessionTokens? = state.value

    override suspend fun save(tokens: SessionTokens) {
        state.value = tokens
    }

    override suspend fun clear() {
        state.value = null
    }

    override suspend fun replaceIfCurrent(expectedAccessToken: String, tokens: SessionTokens): Boolean {
        state.value = tokens
        return true
    }

    private fun sessionOf(viewer: String) = SessionTokens("access-$viewer", "refresh-$viewer", viewer, Long.MAX_VALUE)
}

internal class InMemoryPreferences : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())

    var beforeWrite: suspend () -> Unit = {}

    override val data: Flow<Preferences> = state

    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
        val updated = transform(state.value)
        beforeWrite()
        state.value = updated
        return updated
    }
}

internal class FakeTopics : RealtimeTopics {
    override val frames: SharedFlow<TopicFrame> = MutableSharedFlow()
    override val resubscribed: SharedFlow<Unit> = MutableSharedFlow()

    override fun setTopics(owner: String, topics: Set<String>) = Unit
}

private inline fun <reified T : Any> unreachable(): T = Proxy.newProxyInstance(
    T::class.java.classLoader,
    arrayOf(T::class.java),
) { _, method, _ -> throw AssertionError("unexpected call of ${method.name}") } as T

private fun unusableDownscaler(): ImageDownscaler {
    val unsafeClass = Class.forName("sun.misc.Unsafe")
    val unsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
    return unsafeClass.getMethod("allocateInstance", Class::class.java)
        .invoke(unsafe, ImageDownscaler::class.java) as ImageDownscaler
}

internal class FakeReports : ReportsRemoteDataSource {
    val sent = ArrayList<ReportRequest>()
    var failure: Exception? = null

    override suspend fun create(request: ReportRequest) {
        failure?.let { throw it }
        sent += request
    }
}

internal class FakeFeedRemote : FeedRemoteDataSource {
    override val isLive: Boolean = false

    val log = ArrayList<String>()

    fun requests(prefix: String): List<String> = log.filter { it.startsWith(prefix) }

    var onPage: suspend (scope: String, cursor: String?, refresh: String) -> FeedPageDto = { _, _, _ -> pageDto(emptyList()) }
    var onPosts: suspend (List<Long>) -> FeedPostsDto = { ids -> FeedPostsDto(ids.map { postDto(it) }) }
    var onPost: suspend (Long) -> FeedPostEnvelopeDto = { FeedPostEnvelopeDto(postDto(it)) }
    var onWalls: suspend (scope: String, beforeId: Long?) -> FeedWallPageDto = { _, _ -> FeedWallPageDto() }
    var onReplies: suspend (postId: Long, sort: String, offset: Int) -> FeedRepliesPageDto = { id, _, _ -> FeedRepliesPageDto(postId = id) }
    var onReaction: suspend (Long, String?) -> WallReactionUpdateDto = { _, emoji -> reactionAnswer(emoji, version = 2) }
    var onReplyReaction: suspend (Long, String?) -> WallReactionUpdateDto = { _, emoji -> reactionAnswer(emoji, version = 2) }
    var onVote: suspend (Long, Long?) -> FeedVoteAnswerDto = { _, optionId -> FeedVoteAnswerDto(poll = pollDto(myVote = optionId)) }
    var onHidden: suspend (Long, Boolean) -> Unit = { _, _ -> }
    var onMuted: suspend (String, Boolean) -> Unit = { _, _ -> }
    var onCreatePost: suspend (CreateFeedPostRequest) -> FeedPostDto = { postDto(500, body = it.body) }
    var onUpdatePost: suspend (Long, UpdateFeedPostRequest) -> FeedPostDto = { id, request -> postDto(id, body = request.body) }
    var onDeletePost: suspend (Long) -> Unit = { }
    var onCreateReply: suspend (Long, CreateFeedReplyRequest) -> FeedReplyDto = { _, request ->
        replyDto(900, clientReplyId = request.clientReplyId)
    }
    var onDeleteReply: suspend (Long) -> FeedReplyDeletionDto = { FeedReplyDeletionDto(replyCount = 0) }
    var onViews: suspend (FeedViewBatchRequest) -> Unit = { }

    override suspend fun page(scope: String, cursor: String?, refresh: String, limit: Int): FeedPageDto {
        log += "page $scope $cursor $refresh"
        return onPage(scope, cursor, refresh)
    }

    override suspend fun walls(scope: String, beforeId: Long?, limit: Int): FeedWallPageDto {
        log += "walls $scope $beforeId"
        return onWalls(scope, beforeId)
    }

    override suspend fun posts(ids: List<Long>): FeedPostsDto {
        log += "posts ${ids.joinToString(",")}"
        return onPosts(ids)
    }

    override suspend fun post(postId: Long): FeedPostEnvelopeDto {
        log += "post $postId"
        return onPost(postId)
    }

    override suspend fun createPost(request: CreateFeedPostRequest): FeedPostDto {
        log += "create ${request.body}"
        return onCreatePost(request)
    }

    override suspend fun updatePost(postId: Long, request: UpdateFeedPostRequest): FeedPostDto {
        log += "update $postId ${request.body}"
        return onUpdatePost(postId, request)
    }

    override suspend fun deletePost(postId: Long) {
        log += "delete $postId"
        onDeletePost(postId)
    }

    override suspend fun setReaction(postId: Long, emoji: String?): WallReactionUpdateDto {
        log += "reaction $postId $emoji"
        return onReaction(postId, emoji)
    }

    override suspend fun vote(postId: Long, optionId: Long?): FeedVoteAnswerDto {
        log += "vote $postId $optionId"
        return onVote(postId, optionId)
    }

    override suspend fun setHidden(postId: Long, hidden: Boolean) {
        log += "hidden $postId $hidden"
        onHidden(postId, hidden)
    }

    override suspend fun setMuted(userId: String, muted: Boolean) {
        log += "muted $userId $muted"
        onMuted(userId, muted)
    }

    override suspend fun muted(): FeedMutedDto = FeedMutedDto()

    override suspend fun replies(postId: Long, sort: String, offset: Int, limit: Int): FeedRepliesPageDto {
        log += "replies $postId $sort $offset"
        return onReplies(postId, sort, offset)
    }

    override suspend fun createReply(postId: Long, request: CreateFeedReplyRequest): FeedReplyDto {
        log += "reply $postId ${request.body}"
        return onCreateReply(postId, request)
    }

    override suspend fun deleteReply(replyId: Long): FeedReplyDeletionDto {
        log += "delete-reply $replyId"
        return onDeleteReply(replyId)
    }

    override suspend fun setReplyReaction(replyId: Long, emoji: String?): WallReactionUpdateDto {
        log += "reply-reaction $replyId $emoji"
        return onReplyReaction(replyId, emoji)
    }

    override suspend fun recordViews(request: FeedViewBatchRequest) {
        log += "views ${request.batchId}"
        onViews(request)
    }

    override suspend fun uploadPhoto(jpeg: ByteArray): WallUploadedPhotoDto = throw AssertionError("no photos here")
}

internal class FeedRig(
    scope: CoroutineScope,
    viewer: String? = VIEWER_A,
    val clock: AppClock = FakeClock(),
    val preferences: InMemoryPreferences = InMemoryPreferences(),
) {
    val tokens = FakeTokenStore(viewer)
    val remote = FakeFeedRemote()
    val reportsRemote = FakeReports()
    private val accounts = AccountRepository(tokens, InMemoryPreferences(), unreachable<AccountRemoteDataSource>(), serverOnlyLkAccess(tokens))
    private val wallRepository = WallRepository(
        unreachable<WallRemoteDataSource>(),
        FakeTopics(),
        accounts,
        unusableDownscaler(),
        clock,
        wireJson,
    )
    val repository = FeedRepository(
        remote,
        FakeTopics(),
        accounts,
        wallRepository,
        { error("no video in a feed rig") },
        { error("no video in a feed rig") },
        clock,
        wireJson,
        scope,
    )
    val wallPosts = WallPostStore(wallRepository, scope)
    val store = FeedStore(repository, wallPosts, scope)
    val sync = FeedSync(store, repository, clock, scope)
    val notices = FeedNotices()
    val writer = FeedWriter(
        store,
        sync,
        repository,
        FeedReports(reportsRemote),
        WallReports(reportsRemote),
        notices,
        clock,
        scope,
    )
    val persistence = FeedImpressionPersistence(preferences, wireJson)

    fun tracker(scope: CoroutineScope) = FeedImpressionTracker(repository, persistence, clock, scope)
}

internal fun postDto(
    id: Long,
    authorId: String = "author",
    body: String = "Запись $id",
    replyCount: Int = 0,
    topReply: FeedReplyDto? = null,
    capabilities: FeedCapabilitiesDto = FeedCapabilitiesDto(),
    reactions: List<WallReactionDto> = emptyList(),
    reactionsVersion: Long = 1,
    myReaction: String? = null,
    poll: FeedPollDto? = null,
    editableUntil: String? = null,
    photos: List<org.bonchhub.community.feature.wall.data.WallPhotoDto> = emptyList(),
) = FeedPostDto(
    id = id,
    author = FeedAuthorDto(userId = authorId, name = "Автор"),
    body = body,
    replyCount = replyCount,
    topReply = topReply,
    capabilities = capabilities,
    reactions = reactions,
    reactionsVersion = reactionsVersion,
    myReaction = myReaction,
    poll = poll,
    editableUntil = editableUntil,
    photos = photos,
)

internal fun replyDto(
    id: Long,
    rootId: Long? = null,
    authorId: String = "replier",
    clientReplyId: String? = null,
    children: List<FeedReplyDto> = emptyList(),
) = FeedReplyDto(
    id = id,
    rootReplyId = rootId,
    author = FeedAuthorDto(userId = authorId, name = "Отвечающий"),
    body = "Ответ $id",
    clientReplyId = clientReplyId,
    reactionsVersion = 1,
    children = children,
)

internal fun pageDto(
    ids: List<Long>,
    session: String? = null,
    nextCursor: String? = null,
    hasMore: Boolean = false,
    newCount: Int = 0,
    throttled: Boolean = false,
    refreshAfterSeconds: Int = 0,
) = FeedPageDto(
    session = session,
    items = ids.map { postDto(it) },
    nextCursor = nextCursor,
    hasMore = hasMore,
    newCount = newCount,
    throttled = throttled,
    refreshAfterSeconds = refreshAfterSeconds,
)

internal fun pollDto(myVote: Long? = null, votes: List<Int> = listOf(1, 1), closed: Boolean = false) = FeedPollDto(
    options = votes.mapIndexed { index, count -> FeedPollOptionDto(id = index + 1L, title = "Вариант", votes = count) },
    myVote = myVote,
    closesAt = "2030-01-01T00:00:00Z",
    isClosed = closed,
)

internal fun reactionAnswer(emoji: String?, version: Long, others: Int = 0) = WallReactionUpdateDto(
    reactions = buildList {
        if (emoji != null) add(WallReactionDto(emoji, 1))
        if (others > 0) add(WallReactionDto("🔥", others))
    },
    myReaction = emoji,
    reactionsVersion = version,
)

internal fun wallItem(id: Long, authorId: String = "wall-author", ownerId: String = "wall-owner"): JsonObject {
    val post = wireJson.encodeToJsonElement(
        WallPostDto.serializer(),
        WallPostDto(id = id, ownerUserId = ownerId, author = WallAuthorDto(userId = authorId, name = "Автор"), body = "Стена $id"),
    ).jsonObject
    val owner = wireJson.encodeToJsonElement(WallAuthorDto.serializer(), WallAuthorDto(userId = ownerId, name = "Хозяин"))
    return JsonObject(post + ("owner" to owner))
}

internal fun wallPageDto(ids: List<Long>, nextBeforeId: Long? = null, hasMore: Boolean = false) =
    FeedWallPageDto(items = ids.map { wallItem(it) }, nextBeforeId = nextBeforeId, hasMore = hasMore)

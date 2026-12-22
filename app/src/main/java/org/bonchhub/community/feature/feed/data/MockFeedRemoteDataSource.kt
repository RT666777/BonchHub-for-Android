package org.bonchhub.community.feature.feed.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.feature.feed.domain.FEED_COUNTERS_BATCH
import org.bonchhub.community.feature.feed.domain.FEED_MAX_POST_PHOTOS
import org.bonchhub.community.feature.feed.domain.FEED_POLL_OPTION_MAX_LENGTH
import org.bonchhub.community.feature.feed.domain.FEED_REPLY_MAX_LENGTH
import org.bonchhub.community.feature.feed.domain.FeedAudience
import org.bonchhub.community.feature.feed.domain.FeedBodyProblem
import org.bonchhub.community.feature.feed.domain.FeedPollDuration
import org.bonchhub.community.feature.feed.domain.FeedPollProblem
import org.bonchhub.community.feature.feed.domain.FeedReplyPolicy
import org.bonchhub.community.feature.feed.domain.FeedReplySort
import org.bonchhub.community.feature.feed.domain.FeedScope
import org.bonchhub.community.feature.feed.domain.cleanFeedBody
import org.bonchhub.community.feature.feed.domain.cleanPollOptions
import org.bonchhub.community.feature.feed.domain.feedBodyProblem
import org.bonchhub.community.feature.feed.domain.feedTextLength
import org.bonchhub.community.feature.feed.domain.oneLine
import org.bonchhub.community.feature.feed.domain.pollProblem
import org.bonchhub.community.feature.wall.data.MockWallRemoteDataSource
import org.bonchhub.community.feature.wall.data.WallPhotoDto
import org.bonchhub.community.feature.wall.data.WallReactionUpdateDto
import org.bonchhub.community.feature.wall.data.WallUploadedPhotoDto
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MockFeedRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val accounts: AccountRepository,
    private val graph: MockFeedSocialGraph,
    private val wallMock: MockWallRemoteDataSource,
    private val clock: AppClock,
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val dispatcher: CoroutineDispatcher,
) : FeedRemoteDataSource {
    override val isLive: Boolean = false

    private val mutex = Mutex()

    private class Viewer(val id: String, val name: String, val username: String?, val avatarUrl: String?)

    private class StoredReply(
        val id: Long,
        val authorId: String,
        val createdAt: Instant,
        val body: String,
        val rootId: Long?,
        val replyToId: Long?,
        val clientReplyId: String?,
        val reactions: MockReactionBook,
    )

    private class StoredPoll(
        val options: List<Pair<Long, String>>,
        val baseVotes: Map<Long, Int>,
        val voters: MutableMap<String, Long> = mutableMapOf(),
        val closesAt: Instant,
    )

    private class StoredPost(
        val id: Long,
        val authorId: String,
        var body: String,
        val createdAt: Instant,
        var editedAt: Instant? = null,
        val clientPostId: String?,
        val audience: FeedAudience,
        val replyPolicy: FeedReplyPolicy,
        val audienceGroup: String?,
        var photos: List<WallPhotoDto>,
        var media: List<FeedMediaItemDto>? = null,
        val poll: StoredPoll?,
        val lesson: FeedLessonDto?,
        val reactions: MockReactionBook,
        var views: Int,
        val replies: MutableList<StoredReply> = mutableListOf(),
    )

    private class Snapshot(val session: String, val ids: List<Long>)

    private var seededFor: Any? = Unseeded
    private lateinit var people: MockFeedPeople
    private val posts = LinkedHashMap<Long, StoredPost>()
    private val incoming = ArrayDeque<SeedPost>()
    private val hidden = HashSet<Long>()
    private val muted = LinkedHashMap<String, Instant>()
    private val unattached = HashMap<Long, WallPhotoDto>()
    private val clientPostIds = HashMap<String, Long>()
    private var snapshot: Snapshot? = null
    private var nextId = FIRST_MADE_ID

    private object Unseeded

    private var servedViewer: Viewer? = null

    override suspend fun page(scope: String, cursor: String?, refresh: String, limit: Int): FeedPageDto =
        serve { viewer ->
            val feedScope = FeedScope.entries.firstOrNull { it.wireName == scope }
                ?: throw refused(422, null, "Неверный раздел ленты.")
            if (feedScope.requiresAccount && viewer == null) throw signInForSection()
            if (refresh == "hard" && cursor == null) publishNextIncoming()
            if (feedScope == FeedScope.FOR_YOU) {
                forYouPage(viewer, cursor, refresh == "hard", limit)
            } else {
                chronologicalPage(feedScope, viewer, cursor, limit)
            }
        }

    private fun forYouPage(viewer: Viewer?, cursor: String?, hard: Boolean, limit: Int): FeedPageDto {
        val current: Snapshot
        val offset: Int
        if (cursor != null) {
            val (session, rawOffset) = cursor.split(':', limit = 2).let { it.first() to it.getOrNull(1)?.toIntOrNull() }
            if (session.isEmpty() || rawOffset == null || rawOffset < 0) throw refused(422, "invalid_cursor", "Неверный курсор ленты.")
            current = snapshot?.takeIf { it.session == session }
                ?: throw refused(409, "feed_session_expired", "Лента обновилась. Потяните вниз, чтобы увидеть новое.")
            offset = rawOffset
        } else {
            val ordered = posts.values.sortedWith(compareByDescending<StoredPost> { it.createdAt }.thenByDescending { it.id })
                .filter { canView(it, viewer) }
            val existing = snapshot
            current = if (existing == null || hard) {
                Snapshot(newSession(), ordered.map { it.id })
            } else {
                val fresh = ordered.map { it.id }.filter { it !in existing.ids }
                Snapshot(existing.session, fresh + existing.ids)
            }
            snapshot = current
            offset = 0
        }
        val slice = current.ids.drop(offset).take(limit)
        val shown = slice.mapNotNull(posts::get).filter { isShown(it, viewer) }
        val end = offset + limit
        val hasMore = end < current.ids.size
        return FeedPageDto(
            scope = FeedScope.FOR_YOU.wireName,
            session = current.session,
            items = spacingPreviews(shown.map { present(it, viewer) }),
            nextCursor = if (hasMore) "${current.session}:$end" else null,
            hasMore = hasMore,
            seenBoundaryPostId = null,
            newCount = 0,
            throttled = false,
            refreshAfterSeconds = FOR_YOU_REFRESH_SECONDS,
        )
    }

    private fun chronologicalPage(scope: FeedScope, viewer: Viewer?, cursor: String?, limit: Int): FeedPageDto {
        val before = cursor?.let {
            it.removePrefix("c:").toLongOrNull() ?: throw refused(422, "invalid_cursor", "Неверный курсор ленты.")
        }
        val matching = posts.values.filter { post -> isShown(post, viewer) && inScope(post, scope, viewer) }
            .sortedByDescending { it.id }
            .filter { before == null || it.id < before }
        val page = matching.take(limit)
        val hasMore = matching.size > limit
        return FeedPageDto(
            scope = scope.wireName,
            session = null,
            items = page.map { present(it, viewer) },
            nextCursor = if (hasMore) "c:${page.last().id}" else null,
            hasMore = hasMore,
            refreshAfterSeconds = 0,
        )
    }

    override suspend fun walls(scope: String, beforeId: Long?, limit: Int): FeedWallPageDto {
        val feedScope = FeedScope.entries.firstOrNull { it.wireName == scope } ?: FeedScope.FOR_YOU
        class Filter(
            val viewerId: String?,
            val muted: Set<String>,
            val followed: Set<String>,
            val owners: List<String>,
        )
        val filter = serve(latency = false) { viewer ->
            if (feedScope.requiresAccount && viewer == null) throw signInForSection()
            Filter(
                viewerId = viewer?.id,
                muted = muted.keys.toSet(),
                followed = graph.snapshot(),
                owners = people.wallOwners,
            )
        }
        return wallMock.feedWalls(filter.owners, beforeId, limit) { post ->
            val author = post.author.userId
            author !in filter.muted && when (feedScope) {
                FeedScope.FOR_YOU -> true
                FeedScope.FOLLOWING -> author in filter.followed || author == filter.viewerId
            }
        }
    }

    override suspend fun posts(ids: List<Long>): FeedPostsDto = serve { viewer ->
        val items = ids.distinct().take(FEED_COUNTERS_BATCH).mapNotNull(posts::get)
            .filter { isShown(it, viewer) }
            .map { present(it, viewer) }
        FeedPostsDto(items)
    }

    override suspend fun post(postId: Long): FeedPostEnvelopeDto = serve { viewer ->
        val stored = posts[postId]?.takeIf { canView(it, viewer) } ?: throw notFound()
        FeedPostEnvelopeDto(present(stored, viewer))
    }

    override suspend fun createPost(request: CreateFeedPostRequest): FeedPostDto = serve { viewer ->
        viewer ?: throw signIn()
        val audience = FeedAudience.entries.firstOrNull { it.wireName == request.audience }
            ?: throw refused(422, "invalid_setting", "Неизвестное значение настройки.")
        val policy = FeedReplyPolicy.entries.firstOrNull { it.wireName == request.replyPolicy }
            ?: throw refused(422, "invalid_setting", "Неизвестное значение настройки.")
        val group = viewerGroup(viewer)
        if (audience == FeedAudience.GROUP && group == null) {
            throw refused(422, "group_unknown", "Группа ещё не подтверждена личным кабинетом. Войдите в ЛК, чтобы писать для группы.")
        }
        checkPhotoSet(request.photoIds)
        val pollOptions = request.poll?.let { poll ->
            pollProblem(poll.options)?.let { throw refused(422, "invalid_poll", pollSentence(it)) }
            cleanPollOptions(poll.options)
        }
        val lesson = request.lesson?.let(::cleanedLesson)
        val body = cleanFeedBody(request.body)
        val hasAttachments = request.photoIds.isNotEmpty() || request.poll != null || lesson != null
        when (feedBodyProblem(body, hasAttachments)) {
            FeedBodyProblem.EMPTY -> throw refused(422, "empty_body", "Нельзя отправить пустую запись.")
            FeedBodyProblem.TOO_LONG -> throw refused(422, "body_too_long", "Текст длиннее 500 символов.")
            null -> Unit
        }
        clientPostIds[request.clientPostId]?.let { id ->
            return@serve present(posts[id] ?: throw notFound(), viewer)
        }
        val attached = request.photoIds.map { unattached[it] ?: throw photoUnavailable() }

        val now = clock.instant().truncatedTo(ChronoUnit.SECONDS)
        val stored = StoredPost(
            id = nextId++,
            authorId = viewer.id,
            body = body,
            createdAt = now,
            clientPostId = request.clientPostId,
            audience = audience,
            replyPolicy = policy,
            audienceGroup = group,
            photos = attached,
            poll = pollOptions?.let { options ->
                StoredPoll(
                    options = options.mapIndexed { index, title -> index + 1L to title },
                    baseVotes = emptyMap(),
                    closesAt = now.plus(pollSpan(request.poll?.duration)),
                )
            },
            lesson = lesson,
            reactions = MockReactionBook(),
            views = 0,
        )
        request.photoIds.forEach(unattached::remove)
        posts[stored.id] = stored
        clientPostIds[request.clientPostId] = stored.id
        snapshot?.let { current -> snapshot = Snapshot(current.session, listOf(stored.id) + current.ids) }
        present(stored, viewer)
    }

    override suspend fun updatePost(postId: Long, request: UpdateFeedPostRequest): FeedPostDto = serve { viewer ->
        viewer ?: throw signIn()
        val stored = posts[postId]?.takeIf { canView(it, viewer) } ?: throw notFound()
        if (stored.authorId != viewer.id) throw refused(403, "not_allowed", "Изменить можно только свою запись.")
        if (!clock.instant().isBefore(stored.createdAt.plus(EditWindow))) {
            throw refused(409, "edit_window_closed", "Запись можно изменить только в первые сутки после публикации.")
        }
        checkPhotoSet(request.photoIds)
        val body = cleanFeedBody(request.body)
        val hasAttachments = request.photoIds.isNotEmpty() || stored.poll != null || stored.lesson != null
        when (feedBodyProblem(body, hasAttachments)) {
            FeedBodyProblem.EMPTY -> throw refused(422, "empty_body", "Нельзя отправить пустую запись.")
            FeedBodyProblem.TOO_LONG -> throw refused(422, "body_too_long", "Текст длиннее 500 символов.")
            null -> Unit
        }
        val kept = stored.photos.associateBy { it.id }
        val photos = request.photoIds.map { id -> kept[id] ?: unattached[id] ?: throw photoUnavailable() }
        val changed = body != stored.body || photos.map { it.id } != stored.photos.map { it.id }
        if (changed) {
            request.photoIds.forEach(unattached::remove)
            stored.body = body
            stored.photos = photos
            stored.editedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS)
        }
        present(stored, viewer)
    }

    override suspend fun deletePost(postId: Long): Unit = serve { viewer ->
        viewer ?: throw signIn()
        val stored = posts[postId] ?: throw notFound()
        if (stored.authorId != viewer.id) throw refused(403, "not_allowed", "Удалить можно только свою запись.")
        posts.remove(postId)
        hidden.remove(postId)
    }

    override suspend fun setReaction(postId: Long, emoji: String?): WallReactionUpdateDto = serve { viewer ->
        viewer ?: throw signIn()
        if (emoji != null && !isKnownReaction(emoji)) throw invalidReaction()
        val stored = posts[postId]?.takeIf { canView(it, viewer) } ?: throw notFound()
        stored.reactions.react(viewer.id, emoji)
        WallReactionUpdateDto(
            reactions = stored.reactions.counts(),
            myReaction = stored.reactions.mineOf(viewer.id),
            reactionsVersion = stored.reactions.version,
            postId = postId,
        )
    }

    override suspend fun vote(postId: Long, optionId: Long?): FeedVoteAnswerDto = serve { viewer ->
        viewer ?: throw signIn()
        val stored = posts[postId]?.takeIf { canView(it, viewer) } ?: throw notFound()
        val poll = stored.poll ?: throw refused(404, "no_poll", "В записи нет опроса.")
        if (!clock.instant().isBefore(poll.closesAt)) throw refused(409, "poll_closed", "Опрос уже закрыт.")
        if (optionId == null) {
            poll.voters.remove(viewer.id)
        } else {
            if (poll.options.none { it.first == optionId }) throw refused(422, "unknown_option", "Такого варианта нет.")
            poll.voters[viewer.id] = optionId
        }
        FeedVoteAnswerDto(postId = postId, poll = pollDto(poll, viewer.id, clock.instant()))
    }

    override suspend fun setHidden(postId: Long, hidden: Boolean): Unit = serve(latency = false) { viewer ->
        viewer ?: throw signIn()
        if (hidden) {
            posts[postId]?.takeIf { canView(it, viewer) } ?: throw notFound()
            this.hidden.add(postId)
        } else {
            this.hidden.remove(postId)
        }
    }

    override suspend fun setMuted(userId: String, muted: Boolean): Unit = serve(latency = false) { viewer ->
        viewer ?: throw signIn()
        if (muted) {
            if (userId == viewer.id) throw refused(422, "self", "Себя скрыть нельзя.")
            this.muted.putIfAbsent(userId, clock.instant().truncatedTo(ChronoUnit.SECONDS))
        } else {
            this.muted.remove(userId)
        }
    }

    override suspend fun muted(): FeedMutedDto = serve { viewer ->
        viewer ?: throw signIn()
        FeedMutedDto(
            users = muted.entries.toList().asReversed().map { (userId, since) ->
                val person = people.byId(userId)
                FeedMutedUserDto(
                    userId = userId,
                    name = person?.name ?: "Студент",
                    username = person?.username,
                    since = wire(since),
                )
            },
        )
    }

    override suspend fun replies(postId: Long, sort: String, offset: Int, limit: Int): FeedRepliesPageDto =
        serve { viewer ->
            val stored = posts[postId]?.takeIf { canView(it, viewer) } ?: throw notFound()
            val order = FeedReplySort.entries.firstOrNull { it.wireName == sort } ?: FeedReplySort.TOP
            val roots = stored.replies.filter { it.rootId == null }
            val ordered = sortedRoots(roots, order, { it.id }, { it.reactions.total })
            val (page, next) = pageByOffset(ordered, offset, limit)
            FeedRepliesPageDto(
                postId = postId,
                threads = page.map { root ->
                    replyDto(
                        reply = root,
                        postId = postId,
                        viewer = viewer?.id,
                        children = stored.replies.filter { it.rootId == root.id }.map { replyDto(it, postId, viewer?.id) },
                    )
                },
                replyCount = stored.replies.size,
                nextOffset = next,
                hasMore = next != null,
                capabilities = capabilitiesOf(stored, viewer),
            )
        }

    override suspend fun createReply(postId: Long, request: CreateFeedReplyRequest): FeedReplyDto = serve { viewer ->
        viewer ?: throw signIn()
        val stored = posts[postId]?.takeIf { canView(it, viewer) } ?: throw notFound()
        capabilitiesOf(stored, viewer).replyDenial?.let { throw refused(403, it.code, it.message) }
        val body = cleanFeedBody(request.body)
        when {
            body.isEmpty() -> throw refused(422, "empty_body", "Нельзя отправить пустую запись.")
            feedTextLength(body) > FEED_REPLY_MAX_LENGTH -> throw refused(422, "body_too_long", "Текст длиннее 500 символов.")
        }
        stored.replies.firstOrNull { it.clientReplyId == request.clientReplyId }?.let {
            return@serve replyDto(it, postId, viewer.id)
        }
        val threads = stored.replies.filter { it.rootId != null }.groupBy({ it.rootId!! }, { it.id })
        val rootIds = stored.replies.filter { it.rootId == null }.associate { it.id to threads[it.id].orEmpty() }
        val placement = placeReply(request.replyToId, rootIds)
        if (placement == ReplyPlacement.TargetMissing) throw refused(404, "reply_not_found", "Ответ уже удалён.")
        val reply = StoredReply(
            id = nextId++,
            authorId = viewer.id,
            createdAt = clock.instant().truncatedTo(ChronoUnit.SECONDS),
            body = body,
            rootId = (placement as? ReplyPlacement.InThread)?.rootId,
            replyToId = (placement as? ReplyPlacement.InThread)?.replyToId,
            clientReplyId = request.clientReplyId,
            reactions = MockReactionBook(),
        )
        stored.replies += reply
        replyDto(reply, postId, viewer.id)
    }

    override suspend fun deleteReply(replyId: Long): FeedReplyDeletionDto = serve { viewer ->
        viewer ?: throw signIn()
        val (post, reply) = posts.values.firstNotNullOfOrNull { post ->
            post.replies.firstOrNull { it.id == replyId }?.let { post to it }
        } ?: throw refused(404, "reply_not_found", "Ответ уже удалён.")
        if (reply.authorId != viewer.id && post.authorId != viewer.id) {
            throw refused(403, "not_allowed", "Удалить можно свой ответ или любой под своей записью.")
        }
        post.replies.removeAll { it.id == replyId || it.rootId == replyId }
        FeedReplyDeletionDto(postId = post.id, replyId = replyId, replyCount = post.replies.size)
    }

    override suspend fun setReplyReaction(replyId: Long, emoji: String?): WallReactionUpdateDto = serve { viewer ->
        viewer ?: throw signIn()
        if (emoji != null && !isKnownReaction(emoji)) throw invalidReaction()
        val (post, reply) = posts.values.firstNotNullOfOrNull { post ->
            post.replies.firstOrNull { it.id == replyId }?.let { post to it }
        } ?: throw refused(404, "reply_not_found", "Ответ уже удалён.")
        reply.reactions.react(viewer.id, emoji)
        WallReactionUpdateDto(
            reactions = reply.reactions.counts(),
            myReaction = reply.reactions.mineOf(viewer.id),
            reactionsVersion = reply.reactions.version,
            postId = post.id,
        )
    }

    override suspend fun recordViews(request: FeedViewBatchRequest): Unit = serve(latency = false) { viewer ->
        viewer ?: throw signIn()
    }

    override suspend fun uploadPhoto(jpeg: ByteArray): WallUploadedPhotoDto = serve { viewer ->
        viewer ?: throw signIn()
        val id = nextId++
        val file = withContext(dispatcher) {
            File(context.cacheDir, PHOTO_DIRECTORY).apply { mkdirs() }.resolve("upload-$id.jpg").apply { writeBytes(jpeg) }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
        val url = file.toURI().toString()
        val photo = WallPhotoDto(id = id, url = url, previewUrl = url, width = bounds.outWidth, height = bounds.outHeight)
        unattached[id] = photo
        WallUploadedPhotoDto(photoId = id, photo = photo)
    }

    private fun viewerGroup(viewer: Viewer?): String? = viewer?.let { people.you.academicGroup }

    private fun canView(post: StoredPost, viewer: Viewer?): Boolean = when {
        viewer?.id == post.authorId -> true
        post.audience == FeedAudience.EVERYONE -> true
        viewer == null -> false
        post.audience == FeedAudience.GROUP -> post.audienceGroup != null && post.audienceGroup == viewerGroup(viewer)
        else -> graph.follows(post.authorId)
    }

    private fun isShown(post: StoredPost, viewer: Viewer?): Boolean =
        canView(post, viewer) && post.id !in hidden && post.authorId !in muted

    private fun inScope(post: StoredPost, scope: FeedScope, viewer: Viewer?): Boolean = when (scope) {
        FeedScope.FOR_YOU -> true
        FeedScope.FOLLOWING -> post.authorId == viewer?.id || graph.follows(post.authorId)
    }

    private fun capabilitiesOf(post: StoredPost, viewer: Viewer?): FeedCapabilitiesDto =
        preparedCapabilities(viewer?.id, post.authorId, post.replyPolicy, graph.follows(post.authorId))

    private fun checkPhotoSet(photoIds: List<Long>) {
        if (photoIds.size > FEED_MAX_POST_PHOTOS) throw refused(422, "too_many_photos", "Не больше 4 фото.")
        if (photoIds.toSet().size != photoIds.size) throw refused(422, "duplicate_photo", "Одно фото приложено дважды.")
    }

    private fun pollSentence(problem: FeedPollProblem): String = when (problem) {
        FeedPollProblem.TOO_FEW, FeedPollProblem.TOO_MANY -> "В опросе от 2 до 4 вариантов."
        FeedPollProblem.TOO_LONG -> "Вариант опроса длиннее $FEED_POLL_OPTION_MAX_LENGTH символов."
        FeedPollProblem.DUPLICATE -> "Варианты опроса повторяются."
    }

    private fun cleanedLesson(request: FeedLessonRequest): FeedLessonDto {
        val lesson = FeedLessonDto(oneLine(request.subject), oneLine(request.kind), oneLine(request.time), oneLine(request.room))
        if (lesson.subject.isEmpty()) throw refused(422, "invalid_lesson", "У пары нет названия.")
        if (feedTextLength(lesson.subject) > 200 || feedTextLength(lesson.kind) > 40 ||
            feedTextLength(lesson.time) > 60 || feedTextLength(lesson.room) > 60
        ) {
            throw refused(422, "invalid_lesson", "Слишком длинное описание пары.")
        }
        return lesson
    }

    private fun pollSpan(duration: String?): Duration = when (FeedPollDuration.entries.firstOrNull { it.wireName == duration }) {
        FeedPollDuration.THREE_DAYS -> Duration.ofDays(3)
        FeedPollDuration.WEEK -> Duration.ofDays(7)
        else -> Duration.ofDays(1)
    }

    private fun publishNextIncoming() {
        val seed = incoming.removeFirstOrNull() ?: return
        val author = people.of(seed.author)
        val now = clock.instant().truncatedTo(ChronoUnit.SECONDS)
        val stored = storedFromSeed(seed, id = nextId++, createdAt = now, authorId = author.userId, photos = emptyList())
        posts[stored.id] = stored
    }

    private fun present(post: StoredPost, viewer: Viewer?): FeedPostDto {
        val viewerId = viewer?.id
        val roots = post.replies.filter { it.rootId == null }
        val pick = previewOptions(
            viewerId = viewerId,
            postAuthorId = post.authorId,
            postViews = post.views,
            postReactors = post.reactions.total,
            followed = graph.snapshot(),
            roots = roots.map { root ->
                PreviewReply(
                    id = root.id,
                    authorId = root.authorId,
                    body = root.body,
                    reactors = root.reactions.total,
                    childAuthorIds = post.replies.filter { it.rootId == root.id }.map { it.authorId },
                )
            },
        ).firstOrNull()
        val top = pick?.let { chosen ->
            val reply = roots.first { it.id == chosen.replyId }
            replyDto(reply, post.id, viewerId).copy(
                childCount = post.replies.count { it.rootId == reply.id },
                reason = chosen.reason.wireName,
            )
        }
        return FeedPostDto(
            id = post.id,
            author = authorDto(post.authorId, viewer),
            body = post.body,
            createdAt = wire(post.createdAt),
            editedAt = post.editedAt?.let(::wire),
            editableUntil = wire(post.createdAt.plus(EditWindow)),
            clientPostId = post.clientPostId,
            audience = post.audience.wireName,
            replyPolicy = post.replyPolicy.wireName,
            photos = post.photos,
            media = post.media,
            poll = post.poll?.let { pollDto(it, viewerId, clock.instant()) },
            lesson = post.lesson,
            reactions = post.reactions.counts(),
            myReaction = post.reactions.mineOf(viewerId),
            reactionsVersion = post.reactions.version,
            replyCount = post.replies.size,
            views = post.views,
            topReply = top,
            isSeen = false,
            capabilities = capabilitiesOf(post, viewer),
        )
    }

    private fun pollDto(poll: StoredPoll, viewerId: String?, now: Instant): FeedPollDto {
        val tally = poll.voters.values.groupingBy { it }.eachCount()
        val options = poll.options.map { (id, title) ->
            FeedPollOptionDto(id = id, title = title, votes = (poll.baseVotes[id] ?: 0) + (tally[id] ?: 0))
        }
        return FeedPollDto(
            options = options,
            totalVotes = options.sumOf { it.votes },
            myVote = viewerId?.let(poll.voters::get),
            closesAt = wire(poll.closesAt),
            isClosed = !now.isBefore(poll.closesAt),
        )
    }

    private fun replyDto(
        reply: StoredReply,
        postId: Long,
        viewer: String?,
        children: List<FeedReplyDto> = emptyList(),
    ): FeedReplyDto {
        val target = reply.replyToId?.let { id -> posts[postId]?.replies?.firstOrNull { it.id == id } }
        return FeedReplyDto(
            id = reply.id,
            postId = postId,
            rootReplyId = reply.rootId,
            author = replyAuthorDto(reply.authorId),
            body = reply.body,
            createdAt = wire(reply.createdAt),
            isDeleted = false,
            isMine = viewer != null && reply.authorId == viewer,
            replyTo = target?.let {
                val person = replyAuthorDto(it.authorId)
                FeedReplyTargetDto(replyId = it.id, userId = it.authorId, name = person.name, username = person.username)
            },
            clientReplyId = reply.clientReplyId,
            reactions = reply.reactions.counts(),
            myReaction = reply.reactions.mineOf(viewer),
            reactionsVersion = reply.reactions.version,
            children = children,
        )
    }

    private fun authorDto(userId: String, viewer: Viewer?): FeedAuthorDto {
        if (viewer != null && userId == viewer.id) {
            return FeedAuthorDto(
                userId = userId,
                name = viewer.name.ifBlank { people.you.name },
                username = viewer.username,
                avatarUrl = viewer.avatarUrl,
                group = people.you.shownGroup,
                isOfficial = false,
                profileVisible = true,
            )
        }
        return people.byId(userId)?.author() ?: FeedAuthorDto(userId = userId, name = "Студент", isOfficial = false, profileVisible = true)
    }

    private fun replyAuthorDto(userId: String): FeedAuthorDto {
        val author = authorDto(userId, servedViewer)
        return FeedAuthorDto(userId = author.userId, name = author.name, username = author.username, avatarUrl = author.avatarUrl)
    }

    private suspend fun <T> serve(latency: Boolean = true, block: suspend (Viewer?) -> T): T {
        if (latency) university.simulateNetworkLatency()
        val account = accounts.account.first()
        val viewer = account?.let { Viewer(it.userId, it.displayName, it.username, it.avatarUrl) }
        return mutex.withLock {
            seedIfNeeded(viewer?.id)
            servedViewer = viewer
            block(viewer)
        }
    }

    private suspend fun seedIfNeeded(viewerId: String?) {
        if (seededFor == viewerId) return
        graph.ensureSeeded(viewerId)
        val catalog = university.catalog()
        people = mockFeedPeople(catalog)
        val launch = clock.instant().truncatedTo(ChronoUnit.SECONDS)
        posts.clear()
        hidden.clear()
        muted.clear()
        unattached.clear()
        clientPostIds.clear()
        snapshot = null
        nextId = FIRST_MADE_ID
        incoming.clear()
        incoming.addAll(mockFeedIncoming())

        val alexey = people.of(MockFeedSlot.ALEXEY).username
        val demoGroup = people.you.academicGroup
        mockFeedSeeds(alexey).forEach { seed ->
            val photos = withContext(dispatcher) {
                seed.photos.mapIndexed { index, photo -> renderTile(seed.id, index, photo) }
            }
            val stored = storedFromSeed(
                seed = seed,
                id = seed.id,
                createdAt = launch.minus(Duration.ofMinutes(seed.minutesAgo ?: 0)),
                authorId = people.of(seed.author).userId,
                photos = photos,
                audienceGroup = demoGroup,
                launch = launch,
            )
            posts[stored.id] = stored
        }
        seededFor = viewerId
    }

    private fun storedFromSeed(
        seed: SeedPost,
        id: Long,
        createdAt: Instant,
        authorId: String,
        photos: List<WallPhotoDto>,
        audienceGroup: String? = people.of(seed.author).academicGroup ?: people.you.academicGroup,
        launch: Instant = createdAt,
    ): StoredPost {
        val post = StoredPost(
            id = id,
            authorId = authorId,
            body = seed.body,
            createdAt = createdAt,
            clientPostId = null,
            audience = seed.audience,
            replyPolicy = seed.replyPolicy,
            audienceGroup = audienceGroup,
            photos = photos,
            media = seed.video?.let { video ->
                val poster = "file:///android_asset/${video.poster}"
                listOf(
                    FeedMediaItemDto(
                        type = "video",
                        id = id * 10,
                        url = "asset:///${video.asset}",
                        width = video.width,
                        height = video.height,
                        posterUrl = poster,
                        thumbnailUrl = poster,
                        durationMs = video.durationMs,
                        hasAudio = video.hasAudio,
                    ),
                )
            },
            poll = seed.poll?.let { poll ->
                StoredPoll(
                    options = poll.options.mapIndexed { index, (title, _) -> index + 1L to title },
                    baseVotes = poll.options.mapIndexed { index, (_, votes) -> index + 1L to votes }.toMap(),
                    closesAt = launch.plus(Duration.ofMinutes(poll.closesInMinutes)),
                )
            },
            lesson = seed.lesson,
            reactions = MockReactionBook(seed.reactions, initialVersion = if (seed.reactions.isEmpty()) 0 else 1),
            views = seed.views,
        )
        fun add(reply: SeedReply, rootId: Long?) {
            post.replies += StoredReply(
                id = reply.id,
                authorId = people.of(reply.author).userId,
                createdAt = launch.minus(Duration.ofMinutes(reply.minutesAgo)),
                body = reply.body,
                rootId = rootId,
                replyToId = reply.replyTo,
                clientReplyId = null,
                reactions = MockReactionBook(reply.reactions, initialVersion = if (reply.reactions.isEmpty()) 0 else 1),
            )
            reply.children.forEach { add(it, rootId = reply.id) }
        }
        seed.replies.forEach { add(it, rootId = null) }
        return post
    }

    private fun renderTile(postId: Long, index: Int, photo: SeedPhoto): WallPhotoDto {
        val width = if (photo.portrait) TILE_SHORT else TILE_LONG
        val height = if (photo.portrait) TILE_LONG else TILE_SHORT
        val file = File(context.cacheDir, "feed_demo").apply { mkdirs() }.resolve("$postId-$index.png")
        if (!file.exists()) {
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(photo.argb.toInt())
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        val url = file.toURI().toString()
        return WallPhotoDto(id = postId * 10 + index, url = url, previewUrl = url, width = width, height = height)
    }

    private fun wire(instant: Instant): String =
        WireFormat.format(LocalDateTime.ofInstant(instant.truncatedTo(ChronoUnit.SECONDS), UniversityZone))

    private fun newSession(): String = UUID.randomUUID().toString().replace("-", "").take(16)

    private fun notFound() = refused(404, "post_not_found", "Запись удалена или недоступна.")

    private fun photoUnavailable() = refused(409, "photo_unavailable", "Фото больше недоступно. Выберите его ещё раз.")

    private fun invalidReaction() = refused(400, "invalid_reaction", "This reaction is not available")

    private fun signIn() = ApiException(statusCode = 401, serverMessage = "Not authenticated")

    private fun signInForSection() = refused(401, "sign_in", "Войдите в профиль, чтобы видеть этот раздел.")

    private fun refused(status: Int, code: String?, message: String) =
        ApiException(statusCode = status, code = code, serverMessage = message)

    private companion object {
        const val FIRST_MADE_ID = 10_000L
        const val FOR_YOU_REFRESH_SECONDS = 10
        const val PHOTO_DIRECTORY = "feed_demo"
        const val TILE_LONG = 640
        const val TILE_SHORT = 480
        val EditWindow: Duration = Duration.ofHours(24)
        val WireFormat: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE_TIME
    }
}

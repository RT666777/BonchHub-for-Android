package org.bonchhub.community.feature.wall.data

import android.content.Context
import android.graphics.BitmapFactory
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.mock.seededRandom
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.feature.feed.data.FeedWallPageDto
import org.bonchhub.community.feature.wall.domain.ReactionCatalog
import org.bonchhub.community.feature.wall.domain.WALL_MAX_POST_PHOTOS
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MockWallRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val accounts: AccountRepository,
    private val clock: AppClock,
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val dispatcher: CoroutineDispatcher,
) : WallRemoteDataSource {
    override val isLive: Boolean = false

    private val mutex = Mutex()
    private val posts = LinkedHashMap<Long, StoredPost>()
    private val comments = HashMap<Long, MutableList<StoredComment>>()
    private val pinned = HashMap<String, Long>()
    private val seeded = HashSet<String>()
    private val unattached = HashMap<Long, WallPhotoDto>()
    private var settings = WallSettingsDto(whoCanPost = "everyone", whoCanComment = "everyone")
    private var nextId = 1_000L

    private data class StoredPost(
        val dto: WallPostDto,
        val reactors: MutableMap<String, String> = mutableMapOf(),
        var version: Long = 0,
    )

    private data class StoredComment(
        val dto: WallCommentDto,
        val reactors: MutableMap<String, String> = mutableMapOf(),
        var version: Long = 0,
    )

    override suspend fun wall(ownerUserId: String, beforeId: Long?, limit: Int): WallPageDto {
        university.simulateNetworkLatency()
        return mutex.withLock {
            seedIfNeeded(ownerUserId)
            val viewer = viewerId()
            val pinnedId = pinned[ownerUserId]
            val all = posts.values.filter { it.dto.ownerUserId == ownerUserId && it.dto.id != pinnedId }
                .sortedByDescending { it.dto.id }
            val older = beforeId?.let { cursor -> all.filter { it.dto.id < cursor } } ?: all
            val page = older.take(limit)
            val hasMore = older.size > limit
            WallPageDto(
                ownerUserId = ownerUserId,
                capabilities = capabilities(ownerUserId, viewer),
                settings = if (ownerUserId == viewer) settings else null,
                pinned = if (beforeId == null) pinnedId?.let(posts::get)?.let { present(it, viewer) } else null,
                posts = page.map { present(it, viewer) },
                postsCount = if (beforeId == null) posts.values.count { it.dto.ownerUserId == ownerUserId } else null,
                nextBeforeId = if (hasMore) page.lastOrNull()?.dto?.id else null,
                hasMore = hasMore,
            )
        }
    }

    override suspend fun post(postId: Long): WallPostResponseDto = mutex.withLock {
        val stored = posts[postId] ?: throw notFound()
        val viewer = viewerId()
        WallPostResponseDto(present(stored, viewer), capabilities(stored.dto.ownerUserId, viewer))
    }

    override suspend fun createPost(ownerUserId: String, request: CreateWallPostRequest): WallPostDto {
        university.simulateNetworkLatency()
        val author = viewerAuthor() ?: throw signIn()
        return mutex.withLock {
            seedIfNeeded(ownerUserId)
            if (request.body.isBlank() && request.photoIds.isEmpty()) throw refused(422, "empty_body", "Напишите текст или добавьте фото.")
            val now = clock.instant()
            val dto = WallPostDto(
                id = nextId++,
                ownerUserId = ownerUserId,
                author = author,
                body = request.body.trim(),
                createdAt = wire(now),
                editableUntil = wire(now.plus(Duration.ofDays(1))),
                clientPostId = request.clientPostId,
                photos = attach(request.photoIds),
            )
            posts[dto.id] = StoredPost(dto)
            present(posts.getValue(dto.id), author.userId)
        }
    }

    override suspend fun updatePost(postId: Long, request: WallPostContentRequest): WallPostDto {
        university.simulateNetworkLatency()
        return mutex.withLock {
            val stored = posts[postId] ?: throw notFound()
            val viewer = viewerId()
            val editableUntil = stored.dto.editableUntil?.let(::instantOf)
            if (stored.dto.author.userId != viewer || editableUntil == null || !clock.instant().isBefore(editableUntil)) {
                throw refused(409, "edit_window_closed", "Запись можно изменить только в первые сутки после публикации.")
            }
            val kept = stored.dto.photos.associateBy { it.id }
            val photos = request.photoIds.map { id -> kept[id] ?: attach(listOf(id)).single() }
            val updated = stored.copy(dto = stored.dto.copy(body = request.body.trim(), photos = photos, editedAt = wire(clock.instant())))
            posts[postId] = updated
            present(updated, viewer)
        }
    }

    override suspend fun deletePost(postId: Long): WallPostDeletionDto = mutex.withLock {
        val stored = posts.remove(postId) ?: throw notFound()
        val owner = stored.dto.ownerUserId
        if (pinned[owner] == postId) pinned.remove(owner)
        comments.remove(postId)
        WallPostDeletionDto(postId, posts.values.count { it.dto.ownerUserId == owner })
    }

    override suspend fun setPinned(postId: Long, pinned: Boolean): WallPinDto = mutex.withLock {
        val stored = posts[postId] ?: throw notFound()
        val owner = stored.dto.ownerUserId
        if (owner != viewerId()) throw refused(403, "owner_only", "Закреплять записи может только владелец стены.")
        if (pinned) {
            this.pinned[owner] = postId
        } else if (this.pinned[owner] == postId) {
            this.pinned.remove(owner)
        }
        WallPinDto(this.pinned[owner])
    }

    override suspend fun setPostReaction(postId: Long, emoji: String?): WallReactionUpdateDto = mutex.withLock {
        val stored = posts[postId] ?: throw notFound()
        val viewer = viewerId() ?: throw signIn()
        react(stored.reactors, viewer, emoji)?.let { stored.version++ }
        WallReactionUpdateDto(
            reactions = counts(stored.reactors),
            myReaction = stored.reactors[viewer],
            reactionsVersion = stored.version,
            postId = postId,
        )
    }

    suspend fun feedWalls(
        owners: List<String>,
        beforeId: Long?,
        limit: Int,
        include: (WallPostDto) -> Boolean,
    ): FeedWallPageDto {
        university.simulateNetworkLatency()
        return mutex.withLock {
            owners.forEach { seedIfNeeded(it) }
            val viewer = viewerId()
            val all = posts.values.filter { it.dto.ownerUserId in owners && include(it.dto) }
                .sortedByDescending { it.dto.id }
            val older = beforeId?.let { cursor -> all.filter { it.dto.id < cursor } } ?: all
            val page = older.take(limit)
            val hasMore = older.size > limit
            val authors = HashMap<String, WallAuthorDto>()
            FeedWallPageDto(
                items = page.map { stored ->
                    val owner = authors.getOrPut(stored.dto.ownerUserId) { ownerAuthor(stored.dto.ownerUserId) }
                    feedWallItem(present(stored, viewer), owner, capabilities(stored.dto.ownerUserId, viewer))
                },
                nextBeforeId = if (hasMore) page.lastOrNull()?.dto?.id else null,
                hasMore = hasMore,
            )
        }
    }

    private fun feedWallItem(post: WallPostDto, owner: WallAuthorDto, capabilities: WallCapabilitiesDto): JsonObject {
        val fields = FeedWallJson.encodeToJsonElement(WallPostDto.serializer(), post).jsonObject.toMutableMap()
        fields["owner"] = FeedWallJson.encodeToJsonElement(WallAuthorDto.serializer(), owner)
        fields["capabilities"] = FeedWallJson.encodeToJsonElement(WallCapabilitiesDto.serializer(), capabilities)
        return JsonObject(fields)
    }

    private suspend fun ownerAuthor(ownerUserId: String): WallAuthorDto {
        val catalog = university.catalog()
        val student = catalog.students.map(catalog::studentProfile).firstOrNull { it.userId == ownerUserId }
        return student?.let { WallAuthorDto(it.userId, it.fullName, null, it.username) }
            ?: viewerAuthor()?.takeIf { it.userId == ownerUserId }
            ?: WallAuthorDto(ownerUserId, "Студент", null, null)
    }

    override suspend fun comments(postId: Long, beforeId: Long?, limit: Int): WallCommentsPageDto {
        university.simulateNetworkLatency()
        return mutex.withLock {
            val stored = posts[postId] ?: throw notFound()
            val viewer = viewerId()
            val all = comments[postId].orEmpty()
            val older = beforeId?.let { cursor -> all.filter { it.dto.id < cursor } } ?: all
            val page = older.takeLast(limit)
            val hasMore = older.size > limit
            WallCommentsPageDto(
                comments = page.map { present(it, viewer) },
                nextBeforeId = if (hasMore) page.firstOrNull()?.dto?.id else null,
                hasMore = hasMore,
                capabilities = capabilities(stored.dto.ownerUserId, viewer),
            )
        }
    }

    override suspend fun createComment(postId: Long, request: CreateWallCommentRequest): WallCommentDto {
        university.simulateNetworkLatency()
        val author = viewerAuthor() ?: throw signIn()
        return mutex.withLock {
            if (postId !in posts) throw notFound()
            if (request.body.isBlank() && request.photoId == null) throw refused(422, "empty_body", "Напишите текст или добавьте фото.")
            val dto = WallCommentDto(
                id = nextId++,
                postId = postId,
                body = request.body.trim(),
                createdAt = wire(clock.instant()),
                clientCommentId = request.clientCommentId,
                author = author,
                photo = request.photoId?.let { attach(listOf(it)).single() },
            )
            val stored = StoredComment(dto)
            comments.getOrPut(postId) { mutableListOf() } += stored
            present(stored, author.userId)
        }
    }

    override suspend fun deleteComment(commentId: Long): WallCommentDeletionDto = mutex.withLock {
        val (postId, list) = comments.entries.firstOrNull { (_, list) -> list.any { it.dto.id == commentId } }
            ?.toPair() ?: throw notFound()
        val index = list.indexOfFirst { it.dto.id == commentId }
        list[index] = StoredComment(list[index].dto.copy(isDeleted = true, body = "", photo = null))
        WallCommentDeletionDto(postId, commentId, list.count { !it.dto.isDeleted })
    }

    override suspend fun setCommentReaction(commentId: Long, emoji: String?): WallReactionUpdateDto = mutex.withLock {
        val stored = comments.values.flatten().firstOrNull { it.dto.id == commentId } ?: throw notFound()
        if (stored.dto.isDeleted) throw refused(409, "comment_deleted", "Комментарий удалён.")
        val viewer = viewerId() ?: throw signIn()
        react(stored.reactors, viewer, emoji)?.let { stored.version++ }
        WallReactionUpdateDto(
            reactions = counts(stored.reactors),
            myReaction = stored.reactors[viewer],
            reactionsVersion = stored.version,
            postId = stored.dto.postId,
            commentId = commentId,
        )
    }

    override suspend fun uploadPostPhoto(jpeg: ByteArray): WallUploadedPhotoDto = upload(jpeg)

    override suspend fun uploadCommentPhoto(jpeg: ByteArray): WallUploadedPhotoDto = upload(jpeg)

    private suspend fun upload(jpeg: ByteArray): WallUploadedPhotoDto {
        university.simulateNetworkLatency()
        val id = mutex.withLock { nextId++ }
        val file = withContext(dispatcher) {
            File(context.cacheDir, PHOTO_DIRECTORY).apply { mkdirs() }.resolve("$id.jpg").apply { writeBytes(jpeg) }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
        val url = file.toURI().toString()
        val photo = WallPhotoDto(id = id, url = url, previewUrl = url, width = bounds.outWidth, height = bounds.outHeight)
        mutex.withLock { unattached[id] = photo }
        return WallUploadedPhotoDto(photoId = id, photo = photo)
    }

    override suspend fun settings(): WallSettingsDto = mutex.withLock { settings }

    override suspend fun updateSettings(settings: WallSettingsDto): WallSettingsDto {
        university.simulateNetworkLatency()
        return mutex.withLock {
            this.settings = settings
            settings
        }
    }

    private suspend fun viewerId(): String? = accounts.account.first()?.userId

    private suspend fun viewerAuthor(): WallAuthorDto? = accounts.account.first()?.let {
        WallAuthorDto(userId = it.userId, name = it.displayName, avatarUrl = it.avatarUrl, username = it.username)
    }

    private fun capabilities(ownerUserId: String, viewer: String?): WallCapabilitiesDto {
        val isOwner = viewer == ownerUserId
        val signIn = WallDenialDto("sign_in", "Войдите, чтобы писать на стене.")
        return when {
            viewer == null -> WallCapabilitiesDto(
                postDenial = signIn,
                commentDenial = WallDenialDto("sign_in", "Войдите, чтобы комментировать."),
            )
            isOwner -> WallCapabilitiesDto(isOwner = true, canPost = true, canComment = true, canReact = true)
            else -> WallCapabilitiesDto(canPost = true, canComment = true, canReact = true)
        }
    }

    private fun present(stored: StoredPost, viewer: String?): WallPostDto = stored.dto.copy(
        reactions = counts(stored.reactors),
        myReaction = viewer?.let(stored.reactors::get),
        reactionsVersion = stored.version,
        commentsCount = comments[stored.dto.id].orEmpty().count { !it.dto.isDeleted },
        isPinned = pinned[stored.dto.ownerUserId] == stored.dto.id,
    )

    private fun present(stored: StoredComment, viewer: String?): WallCommentDto = stored.dto.copy(
        isMine = viewer != null && stored.dto.author.userId == viewer,
        reactions = if (stored.dto.isDeleted) emptyList() else counts(stored.reactors),
        myReaction = if (stored.dto.isDeleted) null else viewer?.let(stored.reactors::get),
        reactionsVersion = stored.version,
    )

    private fun react(reactors: MutableMap<String, String>, viewer: String, emoji: String?): Unit? {
        val canonical = emoji?.let(ReactionCatalog::canonical)
        if (reactors[viewer] == canonical) return null
        if (canonical == null) reactors.remove(viewer) else reactors[viewer] = canonical
        return Unit
    }

    private fun counts(reactors: Map<String, String>): List<WallReactionDto> =
        reactors.values.groupingBy { it }.eachCount()
            .entries.sortedByDescending { it.value }
            .map { WallReactionDto(it.key, it.value) }

    private fun attach(ids: List<Long>): List<WallPhotoDto> {
        if (ids.size > WALL_MAX_POST_PHOTOS) throw refused(422, "too_many_photos", "Не больше четырёх фото.")
        return ids.map { id ->
            unattached.remove(id) ?: throw refused(409, "photo_unavailable", "Выберите фото ещё раз.")
        }
    }

    private suspend fun seedIfNeeded(ownerUserId: String) {
        if (!seeded.add(ownerUserId)) return
        val catalog = university.catalog()
        val random = seededRandom("wall", ownerUserId)
        val students = catalog.students.map(catalog::studentProfile).filter { it.userId != ownerUserId }
        if (students.isEmpty()) return
        val owner = catalog.students.map(catalog::studentProfile).firstOrNull { it.userId == ownerUserId }
        val now = clock.instant().truncatedTo(ChronoUnit.MINUTES)

        val count = 3 + random.nextInt(3)
        val seeds = (0 until count).map { index ->
            val author = if (owner != null && index == count - 1) owner else students.random(random)
            author to now.minus(Duration.ofHours(5L + index * 19L + random.nextInt(6)))
        }.sortedBy { (_, at) -> at }

        seeds.forEachIndexed { index, (student, at) ->
            val dto = WallPostDto(
                id = nextId++,
                ownerUserId = ownerUserId,
                author = WallAuthorDto(student.userId, student.fullName, null, student.username),
                body = SEED_POSTS.random(random),
                createdAt = wire(at),
                editableUntil = wire(at.plus(Duration.ofDays(1))),
            )
            val stored = StoredPost(dto)
            students.shuffled(random).take(random.nextInt(6)).forEach { reactor ->
                stored.reactors[reactor.userId] = ReactionCatalog.canonical(ReactionCatalog.Quick.take(4).random(random))
            }
            stored.version = stored.reactors.size.toLong()
            posts[dto.id] = stored

            val replies = if (index % 2 == 0) random.nextInt(4) else 0
            comments[dto.id] = (0 until replies).mapTo(mutableListOf()) { reply ->
                val commenter = students.random(random)
                StoredComment(
                    WallCommentDto(
                        id = nextId++,
                        postId = dto.id,
                        body = SEED_COMMENTS.random(random),
                        createdAt = wire(at.plus(Duration.ofMinutes(20L + reply * 37L))),
                        author = WallAuthorDto(commenter.userId, commenter.fullName, null, commenter.username),
                    ),
                )
            }
        }
    }

    private fun wire(instant: Instant): String = WireFormat.format(LocalDateTime.ofInstant(instant, UniversityZone))

    private fun instantOf(wire: String): Instant = LocalDateTime.parse(wire, WireFormat).atZone(UniversityZone).toInstant()

    private fun notFound() = refused(404, "post_not_found", "Запись удалена или недоступна.")

    private fun signIn() = ApiException(statusCode = 401, serverMessage = "Not authenticated")

    private fun refused(status: Int, code: String, message: String) =
        ApiException(statusCode = status, code = code, serverMessage = message)
}

private const val PHOTO_DIRECTORY = "wall_demo_photos"

private val FeedWallJson = Json { encodeDefaults = true }

private val WireFormat: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE_TIME

private val SEED_POSTS = listOf(
    "С днём рождения! Пусть сессия сдаётся сама, а пары начинаются не раньше второй 🎉",
    "Спасибо за конспекты по матанализу, без них я бы не сдал коллоквиум.",
    "Кто идёт в субботу на хакатон в 5-м корпусе? Собираем команду, нужен фронтендер.",
    "Нашёл твою флешку в 513/1, отдам завтра на первой паре.",
    "Напоминаю: лабораторную по физике сдаём до пятницы, а журнал у старосты.",
    "Отличный доклад сегодня! Особенно часть про маршрутизацию 👏",
    "Ссылка на запись вебинара: https://example.org/webinar — смотреть с 12-й минуты.",
    "Кто-нибудь знает, перенесли ли консультацию по английскому?",
)

private val SEED_COMMENTS = listOf(
    "Присоединяюсь!",
    "Спасибо 🙏",
    "Я тоже иду, могу взять бэкенд.",
    "Не перенесли, всё в силе.",
    "Ахаха, точно",
    "Скинь, пожалуйста, ещё раз в личку.",
)

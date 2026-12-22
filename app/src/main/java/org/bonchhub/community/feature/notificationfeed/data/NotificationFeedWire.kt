package org.bonchhub.community.feature.notificationfeed.data

import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.parseServerTimestamp
import org.bonchhub.community.feature.notificationfeed.domain.FeedEvent
import org.bonchhub.community.feature.notificationfeed.domain.FeedSnapshot
import org.bonchhub.community.feature.notificationfeed.domain.NotificationKind
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

internal const val FEED_PAGE_SIZE = 30

interface NotificationFeedApi {
    @GET("me/notifications/feed")
    suspend fun page(
        @Query("limit") limit: Int,
        @Query("before_id") beforeId: Long?,
    ): FeedPageDto

    @POST("me/notifications/feed/read")
    suspend fun markRead(@Body request: FeedActionRequest): FeedCountersDto

    @POST("me/notifications/feed/dismiss")
    suspend fun dismiss(@Body request: FeedActionRequest): FeedCountersDto
}

@Serializable
data class FeedItemDto(
    val id: Long,
    val kind: String,
    val title: String,
    val body: String? = null,
    val link: String? = null,
    val occurrences: Int = 1,
    @SerialName("created_at") val createdAt: String,
    @SerialName("read_at") val readAt: String? = null,
)

@Serializable
data class FeedPageDto(
    val items: List<FeedItemDto> = emptyList(),
    @SerialName("has_more") val hasMore: Boolean = false,
    @SerialName("unread_count") val unreadCount: Int = 0,
)

@Serializable
data class FeedCountersDto(
    @SerialName("unread_count") val unreadCount: Int = 0,
)

@Serializable
data class FeedActionRequest(
    val ids: List<Long>,
    val all: Boolean,
)

@Serializable
data class FeedDocumentDto(
    val items: List<FeedItemDto> = emptyList(),
    @SerialName("unread_count") val unreadCount: Int = 0,
    @SerialName("has_more") val hasMore: Boolean = false,
)

internal fun FeedItemDto.toDomain(): FeedEvent? {
    val created = parseServerTimestamp(createdAt) ?: return null
    if (title.isBlank()) return null
    return FeedEvent(
        id = id,
        kind = kind,
        title = title.trim(),
        body = body?.trim().orEmpty(),
        link = link?.trim()?.takeIf(String::isNotEmpty),
        occurrences = occurrences.coerceAtLeast(1),
        createdAt = created,
        readAt = parseServerTimestamp(readAt),
    )
}

internal fun FeedDocumentDto.toDomain(): FeedSnapshot = FeedSnapshot(
    events = items.mapNotNull(FeedItemDto::toDomain),
    unreadCount = unreadCount.coerceAtLeast(0),
    hasMore = hasMore,
)

internal fun mergeFirstPage(cached: FeedDocumentDto?, page: FeedPageDto): FeedDocumentDto {
    val oldest = page.items.lastOrNull()
    val joins = cached != null && page.hasMore && oldest != null && cached.items.any { it.id == oldest.id }
    if (!joins) return FeedDocumentDto(page.items, page.unreadCount, page.hasMore)
    val pageIds = page.items.mapTo(HashSet()) { it.id }
    val tail = cached!!.items.filter { it.id < oldest!!.id && it.id !in pageIds }
    return FeedDocumentDto(page.items + tail, page.unreadCount, cached.hasMore)
}

internal fun appendPage(cached: FeedDocumentDto, page: FeedPageDto, keepCount: Boolean): FeedDocumentDto {
    val known = cached.items.mapTo(HashSet()) { it.id }
    return FeedDocumentDto(
        items = cached.items + page.items.filter { it.id !in known },
        unreadCount = if (keepCount) cached.unreadCount else page.unreadCount,
        hasMore = page.hasMore,
    )
}

internal sealed interface FeedOp {
    data class Read(val ids: Set<Long>) : FeedOp

    data class ReadAll(val throughId: Long) : FeedOp
    data class Dismiss(val ids: Set<Long>) : FeedOp
    data class Clear(val throughId: Long) : FeedOp
}

internal fun FeedOp.applyTo(document: FeedDocumentDto, now: Instant): FeedDocumentDto {
    val stamp = now.toString()
    return when (this) {
        is FeedOp.Read -> markRead(document, stamp) { it.id in ids }
        is FeedOp.ReadAll -> markRead(document, stamp) { it.id <= throughId }.let { read ->
            if (read.items.none { it.readAt == null }) read.copy(unreadCount = 0) else read
        }
        is FeedOp.Dismiss -> remove(document) { it.id in ids }
        is FeedOp.Clear -> remove(document) { it.id <= throughId }.let { left ->
            if (left.items.isEmpty()) left.copy(unreadCount = 0, hasMore = false) else left
        }
    }
}

private fun markRead(document: FeedDocumentDto, stamp: String, which: (FeedItemDto) -> Boolean): FeedDocumentDto {
    var affected = 0
    val items = document.items.map { item ->
        if (item.readAt == null && which(item)) {
            affected++
            item.copy(readAt = stamp)
        } else {
            item
        }
    }
    if (affected == 0) return document
    return document.copy(items = items, unreadCount = (document.unreadCount - affected).coerceAtLeast(0))
}

private fun remove(document: FeedDocumentDto, which: (FeedItemDto) -> Boolean): FeedDocumentDto {
    val (gone, kept) = document.items.partition(which)
    if (gone.isEmpty()) return document
    val unreadGone = gone.count { it.readAt == null }
    return document.copy(items = kept, unreadCount = (document.unreadCount - unreadGone).coerceAtLeast(0))
}

interface NotificationFeedRemoteDataSource {
    suspend fun page(limit: Int, beforeId: Long?): FeedPageDto
    suspend fun markRead(ids: List<Long>, all: Boolean): Int
    suspend fun dismiss(ids: List<Long>, all: Boolean): Int
}

@Singleton
class RetrofitNotificationFeedRemoteDataSource @Inject constructor(
    private val api: NotificationFeedApi,
) : NotificationFeedRemoteDataSource {
    override suspend fun page(limit: Int, beforeId: Long?): FeedPageDto = api.page(limit, beforeId)

    override suspend fun markRead(ids: List<Long>, all: Boolean): Int =
        api.markRead(FeedActionRequest(ids, all)).unreadCount

    override suspend fun dismiss(ids: List<Long>, all: Boolean): Int =
        api.dismiss(FeedActionRequest(ids, all)).unreadCount
}

@Singleton
class MockNotificationFeedRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val clock: AppClock,
) : NotificationFeedRemoteDataSource {
    private val mutex = Mutex()
    private var items: MutableList<FeedItemDto>? = null

    override suspend fun page(limit: Int, beforeId: Long?): FeedPageDto {
        university.simulateNetworkLatency()
        return mutex.withLock {
            val all = seeded()
            val page = all.filter { beforeId == null || it.id < beforeId }
            FeedPageDto(page.take(limit), hasMore = page.size > limit, unreadCount = all.count { it.readAt == null })
        }
    }

    override suspend fun markRead(ids: List<Long>, all: Boolean): Int {
        university.simulateNetworkLatency()
        return mutex.withLock {
            val list = seeded()
            val stamp = clock.instant().toString()
            list.replaceAll { if (it.readAt == null && (all || it.id in ids)) it.copy(readAt = stamp) else it }
            list.count { it.readAt == null }
        }
    }

    override suspend fun dismiss(ids: List<Long>, all: Boolean): Int {
        university.simulateNetworkLatency()
        return mutex.withLock {
            val list = seeded()
            list.removeAll { all || it.id in ids }
            list.count { it.readAt == null }
        }
    }

    private fun seeded(): MutableList<FeedItemDto> = items ?: run {
        val now = clock.instant().truncatedTo(ChronoUnit.SECONDS)
        fun ago(hours: Long) = now.minus(hours, ChronoUnit.HOURS).toString()
        mutableListOf(
            FeedItemDto(
                id = 9106,
                kind = NotificationKind.AUTO_MARK,
                title = "Автоотметка сработала",
                body = "Вы отмечены на паре «Базы данных»",
                link = "bonchhub://menu/auto-attendance",
                createdAt = ago(1),
            ),
            FeedItemDto(
                id = 9105,
                kind = NotificationKind.SCHEDULE_CHANGE,
                title = "Изменения в расписании",
                body = "Расписание вашей группы изменилось — посмотрите, что именно",
                link = "bonchhub://schedule/changes",
                createdAt = ago(2),
            ),
            FeedItemDto(
                id = 9104,
                kind = NotificationKind.LK_ZACHETKA,
                title = "Появились новые оценки",
                body = "В зачётке добавлены 2 оценки",
                link = "bonchhub://menu/zachetka",
                occurrences = 2,
                createdAt = ago(6),
            ),
            FeedItemDto(
                id = 9103,
                kind = NotificationKind.AWARD,
                title = "Новая награда",
                body = "Вам вручили награду «Первый отзыв»",
                link = "bonchhub://profile",
                createdAt = ago(27),
                readAt = ago(20),
            ),
            FeedItemDto(
                id = 9102,
                kind = NotificationKind.LK_GROUP_FILES,
                title = "Файлы группы",
                body = "Преподаватель добавил 3 файла",
                link = "bonchhub://messages/files",
                createdAt = ago(30),
                readAt = ago(28),
            ),
            FeedItemDto(
                id = 9101,
                kind = NotificationKind.SUGGESTION_STATUS,
                title = "Предложение в работе",
                body = "«Добавить быстрый переход из пары к карте корпуса» взято в работу",
                link = "bonchhub://profile/my-suggestions",
                createdAt = ago(54),
                readAt = ago(50),
            ),
        ).also { items = it }
    }
}

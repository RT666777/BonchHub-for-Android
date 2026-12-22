package org.bonchhub.community.feature.announcements.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.parseServerTimestamp
import org.bonchhub.community.feature.announcements.domain.Announcement
import org.bonchhub.community.feature.announcements.domain.AnnouncementRichText
import org.bonchhub.community.feature.announcements.domain.AnnouncementsSnapshot
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.POST
import javax.inject.Inject
import java.time.Instant
import javax.inject.Singleton
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.toJavaDuration

private val FRESHNESS = 1.minutes

interface AnnouncementsApi {
    @POST("announcements/list")
    suspend fun unread(): List<AnnouncementDto>

    @POST("announcements/mark_read")
    suspend fun markRead(@Body request: MarkAnnouncementsReadRequest)
}

private const val READ_HISTORY_LIMIT = 20
private val READ_HISTORY_LIFETIME = 30.days

@Serializable
data class AnnouncementDto(
    val id: Int,
    val title: String,
    val description: String = "",
    @SerialName("detailed_description") val detailedDescription: String? = null,
    val link: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class MarkAnnouncementsReadRequest(
    @SerialName("announcement_ids") val announcementIds: List<Int>,
)

@Serializable
data class AnnouncementsDocumentDto(
    val unread: List<AnnouncementDto> = emptyList(),
    val dismissed: List<Int> = emptyList(),
    val read: List<AnnouncementDto> = emptyList(),
)

internal fun AnnouncementsDocumentDto.toDomain(): AnnouncementsSnapshot {
    val closed = dismissed.toSet()
    val unreadShown = unread.filter { it.id !in closed && it.title.isNotBlank() }
    val unreadIds = unreadShown.mapTo(HashSet()) { it.id }
    return AnnouncementsSnapshot(
        unread = unreadShown.map(AnnouncementDto::toDomain),
        read = read.filter { it.id !in unreadIds && it.title.isNotBlank() }.map(AnnouncementDto::toDomain),
    )
}

private fun AnnouncementDto.toDomain() = Announcement(
    id = id,
    title = title.trim(),
    description = description.trim(),
    details = AnnouncementRichText.parse(detailedDescription),
    link = link?.trim()?.takeIf(String::isNotEmpty),
    createdAt = parseServerTimestamp(createdAt),
)

internal fun rememberRead(
    history: List<AnnouncementDto>,
    added: List<AnnouncementDto>,
    now: Instant,
): List<AnnouncementDto> {
    val addedIds = added.mapTo(HashSet()) { it.id }
    val horizon = now.minus(READ_HISTORY_LIFETIME.toJavaDuration())
    return (added + history.filter { it.id !in addedIds })
        .filterNot { dto -> parseServerTimestamp(dto.createdAt)?.isBefore(horizon) == true }
        .take(READ_HISTORY_LIMIT)
}

interface AnnouncementsRemoteDataSource {
    suspend fun unread(): List<AnnouncementDto>
    suspend fun markRead(ids: List<Int>)
}

@Singleton
class RetrofitAnnouncementsRemoteDataSource @Inject constructor(
    private val api: AnnouncementsApi,
) : AnnouncementsRemoteDataSource {
    override suspend fun unread(): List<AnnouncementDto> = api.unread()

    override suspend fun markRead(ids: List<Int>) = api.markRead(MarkAnnouncementsReadRequest(ids))
}

@Singleton
class MockAnnouncementsRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val clock: AppClock,
) : AnnouncementsRemoteDataSource {
    private val mutex = Mutex()
    private val read = mutableSetOf<Int>()

    override suspend fun unread(): List<AnnouncementDto> {
        university.simulateNetworkLatency()
        val now = clock.now().withNano(0)
        return mutex.withLock {
            MOCK_ANNOUNCEMENTS
                .filter { it.id !in read }
                .map { it.copy(createdAt = now.minusHours(MOCK_AGES_HOURS[it.id] ?: 0).toString()) }
        }
    }

    override suspend fun markRead(ids: List<Int>) {
        university.simulateNetworkLatency()
        mutex.withLock { read += ids }
    }
}

private val MOCK_AGES_HOURS = mapOf(9001 to 3L, 9002 to 26L)

private val MOCK_ANNOUNCEMENTS = listOf(
    AnnouncementDto(
        id = 9001,
        title = "Демо-режим активен",
        description = "Все основные разделы заполнены тестовыми данными.",
        detailedDescription = """
            # Что можно посмотреть
            Расписание, меню и сообщения работают на **тестовых данных** — ни один запрос не уходит на сервер.

            ## Попробуйте
            Откройте [историю изменений расписания](bonchhub://schedule/changes) или напишите разработчику: @bonchhub.
            Подробнее о приложении — на [сайте университета](https://www.sut.ru).
        """.trimIndent(),
        link = "bonchhub://schedule/changes",
    ),
    AnnouncementDto(
        id = 9002,
        title = "Столовая в главном корпусе",
        description = "В пятницу работает до 15:00 — пары после обеда лучше не планировать впритык.",
    ),
)

@Singleton
class AnnouncementsRepository @Inject constructor(
    private val remote: AnnouncementsRemoteDataSource,
    private val cache: DocumentCache,
    @param:ApplicationScope private val scope: CoroutineScope,
    private val clock: AppClock,
) {
    val section = DocumentSection(
        cache = cache,
        serializer = AnnouncementsDocumentDto.serializer(),
        keyPrefix = KEY_PREFIX,
        freshness = FRESHNESS,
        fetch = { userId -> fetch(userId) },
        toDomain = AnnouncementsDocumentDto::toDomain,
    )

    suspend fun refreshIfStale(userId: String) {
        if (section.isFresh(userId)) return
        try {
            section.refresh(userId)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
        }
    }

    suspend fun refreshQuietly(userId: String) {
        try {
            section.refresh(userId)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
        }
    }

    fun dismissAll(userId: String) {
        scope.launch {
            var closed = emptyList<Int>()
            section.replaceWith(userId, AnnouncementsDocumentDto()) { document ->
                val closing = document.unread.filterNot { it.id in document.dismissed }
                closed = closing.map { it.id }
                if (closed.isEmpty()) {
                    document
                } else {
                    document.copy(
                        dismissed = document.dismissed + closed,
                        read = rememberRead(document.read, closing, clock.instant()),
                    )
                }
            }
            if (closed.isNotEmpty()) runCatching { remote.markRead(closed) }
        }
    }

    fun markRead(userId: String, id: Int) {
        scope.launch {
            var marked = false
            section.replaceWith(userId, AnnouncementsDocumentDto()) { document ->
                val announcement = document.unread.firstOrNull { it.id == id && it.id !in document.dismissed }
                    ?: return@replaceWith document
                marked = true
                document.copy(
                    dismissed = document.dismissed + id,
                    read = rememberRead(document.read, listOf(announcement), clock.instant()),
                )
            }
            if (marked) runCatching { remote.markRead(listOf(id)) }
        }
    }

    fun forget(userId: String, id: Int) = editHistory(userId) { read -> read.filterNot { it.id == id } }

    fun clearReadHistory(userId: String) = editHistory(userId) { emptyList() }

    private fun editHistory(userId: String, change: (List<AnnouncementDto>) -> List<AnnouncementDto>) {
        scope.launch {
            section.replaceWith(userId, AnnouncementsDocumentDto()) { document ->
                val read = change(document.read)
                if (read == document.read) document else document.copy(read = read)
            }
        }
    }

    private suspend fun fetch(userId: String): AnnouncementsDocumentDto {
        val unread = remote.unread()
        val stored = cache.read("$KEY_PREFIX:$userId", AnnouncementsDocumentDto.serializer()) { it }
        val pending = pendingDismissals(stored?.dismissed.orEmpty(), unread)
        if (pending.isNotEmpty()) runCatching { remote.markRead(pending) }
        return AnnouncementsDocumentDto(
            unread = unread,
            dismissed = pending,
            read = keptReadHistory(stored?.read.orEmpty(), unread, pending, clock.instant()),
        )
    }

    private companion object {
        const val KEY_PREFIX = "announcements"
    }
}

internal fun pendingDismissals(dismissed: List<Int>, unread: List<AnnouncementDto>): List<Int> {
    val live = unread.mapTo(HashSet()) { it.id }
    return dismissed.filter { it in live }
}

internal fun keptReadHistory(
    history: List<AnnouncementDto>,
    unread: List<AnnouncementDto>,
    pending: List<Int>,
    now: Instant,
): List<AnnouncementDto> {
    val reissued = unread.mapTo(HashSet()) { it.id } - pending.toSet()
    return rememberRead(history.filterNot { it.id in reissued }, emptyList(), now)
}

@Module
@InstallIn(SingletonComponent::class)
object AnnouncementsDataModule {
    @Provides
    @Singleton
    fun provideAnnouncementsApi(@SessionClient retrofit: Retrofit): AnnouncementsApi =
        retrofit.create(AnnouncementsApi::class.java)

    @Provides
    @Singleton
    fun provideAnnouncementsRemoteDataSource(
        mock: dagger.Lazy<MockAnnouncementsRemoteDataSource>,
        real: dagger.Lazy<RetrofitAnnouncementsRemoteDataSource>,
    ): AnnouncementsRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}

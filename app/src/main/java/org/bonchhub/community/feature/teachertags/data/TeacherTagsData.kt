package org.bonchhub.community.feature.teachertags.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.feature.teachertags.domain.TeacherTag
import org.bonchhub.community.feature.teachertags.domain.TeacherTagCategory
import org.bonchhub.community.feature.teachertags.domain.TeacherTagEntry
import org.bonchhub.community.feature.teachertags.domain.TeacherTagLimitReached
import org.bonchhub.community.feature.teachertags.domain.TeacherTagLimits
import org.bonchhub.community.feature.teachertags.domain.TeacherTagRefusal
import org.bonchhub.community.feature.teachertags.domain.TeacherTagRefusedException
import org.bonchhub.community.feature.teachertags.domain.TeacherTagReportReason
import org.bonchhub.community.feature.teachertags.domain.TeacherTagSelection
import org.bonchhub.community.feature.teachertags.domain.TeacherTagTitle
import org.bonchhub.community.feature.teachertags.domain.TeacherTagVote
import org.bonchhub.community.feature.teachertags.domain.TeacherTagsSnapshot
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

interface TeacherTagsApi {
    @GET("teacher_tags/{teacherId}")
    suspend fun snapshot(@Path("teacherId") teacherId: Int): TeacherTagsDocument

    @PUT("teacher_tags/{teacherId}/votes")
    suspend fun replaceVotes(
        @Path("teacherId") teacherId: Int,
        @Body request: ReplaceTeacherTagVotesRequest,
    ): TeacherTagsDocument

    @POST("teacher_tags/{teacherId}/reports")
    suspend fun report(
        @Path("teacherId") teacherId: Int,
        @Body request: ReportTeacherTagRequest,
    ): TeacherTagsDocument
}

@Serializable
data class ReplaceTeacherTagVotesRequest(
    val votes: Map<String, String>,
    val newCustomTitles: List<String>,
)

@Serializable
data class ReportTeacherTagRequest(
    val tagId: String,
    val reason: String,
)

@Serializable
data class TeacherTagsDocument(
    val teacherId: Int,
    val limits: TeacherTagLimitsDto,
    val tags: List<TeacherTagDto> = emptyList(),
)

@Serializable
data class TeacherTagLimitsDto(
    val maxAgree: Int,
    val maxDisagree: Int,
    val maxCustomTags: Int,
)

@Serializable
data class TeacherTagDto(
    val id: String,
    val title: String,
    val category: String,
    val status: String = STATUS_PUBLIC,
    val agreeCount: Int = 0,
    val disagreeCount: Int = 0,
    val myVote: String? = null,
    val authoredByMe: Boolean = false,
)

internal fun TeacherTagsDocument.toDomain() = TeacherTagsSnapshot(
    entries = tags.mapNotNull { tag ->
        val category = TeacherTagCategory.fromWire(tag.category) ?: return@mapNotNull null
        TeacherTagEntry(
            tag = TeacherTag(
                id = tag.id,
                title = tag.title,
                category = category,
                isPendingReview = tag.status == STATUS_PENDING,
            ),
            agreeCount = tag.agreeCount.coerceAtLeast(0),
            disagreeCount = tag.disagreeCount.coerceAtLeast(0),
            myVote = TeacherTagVote.fromWire(tag.myVote),
            isAuthoredByMe = tag.authoredByMe,
        )
    },
    limits = limits.toDomain(),
)

internal fun TeacherTagLimitsDto.toDomain() =
    TeacherTagLimits(maxAgree = maxAgree, maxDisagree = maxDisagree, maxCustomTags = maxCustomTags)

internal fun TeacherTagsDocument.myVotes(): Map<String, TeacherTagVote> =
    tags.mapNotNull { tag -> TeacherTagVote.fromWire(tag.myVote)?.let { tag.id to it } }.toMap()

internal fun TeacherTagsDocument.withMyVote(tagId: String, vote: TeacherTagVote?): TeacherTagsDocument =
    copy(
        tags = tags.map { tag ->
            if (tag.id != tagId) return@map tag
            var agree = tag.agreeCount
            var disagree = tag.disagreeCount
            when (TeacherTagVote.fromWire(tag.myVote)) {
                TeacherTagVote.AGREE -> agree = (agree - 1).coerceAtLeast(0)
                TeacherTagVote.DISAGREE -> disagree = (disagree - 1).coerceAtLeast(0)
                null -> Unit
            }
            when (vote) {
                TeacherTagVote.AGREE -> agree++
                TeacherTagVote.DISAGREE -> disagree++
                null -> Unit
            }
            tag.copy(agreeCount = agree, disagreeCount = disagree, myVote = vote?.wire)
        },
    )

internal fun TeacherTagsDocument.without(tagId: String): TeacherTagsDocument =
    copy(tags = tags.filterNot { it.id == tagId })

internal fun Map<String, TeacherTagVote>.toWire(): Map<String, String> = mapValues { it.value.wire }

internal fun ApiException.toTeacherTagRefusal(): TeacherTagRefusal {
    val detail = detail
    if (code != null && detail != null) {
        val limit = detail.int("limit")
        when (code) {
            "agree_limit" -> limit?.let { return TeacherTagRefusal.LimitReached(TeacherTagLimitReached.Agree(it)) }
            "disagree_limit" -> limit?.let { return TeacherTagRefusal.LimitReached(TeacherTagLimitReached.Disagree(it)) }
            "custom_tag_limit" ->
                limit?.let { return TeacherTagRefusal.LimitReached(TeacherTagLimitReached.CustomTags(it)) }
            "invalid_title" ->
                TeacherTagTitle.Problem.fromWire(detail.string("problem"))?.let { return TeacherTagRefusal.InvalidTitle(it) }
            "title_blocked" -> detail.string("title")?.let { return TeacherTagRefusal.TitleBlocked(it) }
            "tag_not_found" -> return TeacherTagRefusal.TagNotFound
            "duplicate_title" -> return TeacherTagRefusal.DuplicateTitle
        }
        serverMessage?.takeIf { it.isNotBlank() }?.let { return TeacherTagRefusal.Refused(it) }
    }
    return if (isUnauthorized) TeacherTagRefusal.SignInRequired else TeacherTagRefusal.Unavailable
}

private fun JsonObject.int(name: String): Int? = runCatching { get(name)?.jsonPrimitive?.intOrNull }.getOrNull()

private fun JsonObject.string(name: String): String? =
    runCatching { get(name)?.jsonPrimitive?.contentOrNull }.getOrNull()

interface TeacherTagsRemoteDataSource {
    suspend fun snapshot(teacherId: Int, viewer: String?): TeacherTagsDocument

    suspend fun replaceVotes(
        teacherId: Int,
        viewer: String,
        votes: Map<String, TeacherTagVote>,
        newCustomTitles: List<String>,
    ): TeacherTagsDocument

    suspend fun report(
        teacherId: Int,
        viewer: String,
        tagId: String,
        reason: TeacherTagReportReason,
    ): TeacherTagsDocument
}

@Singleton
class RetrofitTeacherTagsRemoteDataSource @Inject constructor(
    private val api: TeacherTagsApi,
) : TeacherTagsRemoteDataSource {
    override suspend fun snapshot(teacherId: Int, viewer: String?) = api.snapshot(teacherId)

    override suspend fun replaceVotes(
        teacherId: Int,
        viewer: String,
        votes: Map<String, TeacherTagVote>,
        newCustomTitles: List<String>,
    ) = write {
        api.replaceVotes(teacherId, ReplaceTeacherTagVotesRequest(votes.toWire(), newCustomTitles))
    }

    override suspend fun report(teacherId: Int, viewer: String, tagId: String, reason: TeacherTagReportReason) =
        write { api.report(teacherId, ReportTeacherTagRequest(tagId = tagId, reason = reason.wire)) }

    private suspend fun write(request: suspend () -> TeacherTagsDocument): TeacherTagsDocument = try {
        request()
    } catch (error: ApiException) {
        if (error.isShownAsRateLimitAlert) throw error
        throw TeacherTagRefusedException(error.toTeacherTagRefusal())
    }
}

@Singleton
class TeacherTagsRepository @Inject constructor(
    private val remote: TeacherTagsRemoteDataSource,
    private val cache: DocumentCache,
) {
    fun observe(teacherId: Int, viewer: String?): Flow<TeacherTagsSnapshot?> =
        section(teacherId).observe(keyOf(viewer))

    suspend fun peek(teacherId: Int, viewer: String?): TeacherTagsSnapshot? = section(teacherId).peek(keyOf(viewer))

    suspend fun isFresh(teacherId: Int, viewer: String?): Boolean = section(teacherId).isFresh(keyOf(viewer))

    suspend fun refresh(teacherId: Int, viewer: String?) = section(teacherId).refresh(keyOf(viewer))

    suspend fun setVote(userId: String, teacherId: Int, tagId: String, vote: TeacherTagVote?) =
        optimistic(userId, teacherId, change = { it.withMyVote(tagId, vote) }) { next ->
            remote.replaceVotes(teacherId, userId, next.myVotes(), newCustomTitles = emptyList())
        }

    suspend fun deleteCustomTag(userId: String, teacherId: Int, tagId: String) =
        optimistic(userId, teacherId, change = { it.without(tagId) }) { next ->
            remote.replaceVotes(teacherId, userId, next.myVotes(), newCustomTitles = emptyList())
        }

    suspend fun report(userId: String, teacherId: Int, tagId: String, reason: TeacherTagReportReason) =
        optimistic(userId, teacherId, change = { it.without(tagId) }) {
            remote.report(teacherId, userId, tagId, reason)
        }

    suspend fun commitSelection(
        userId: String,
        teacherId: Int,
        selection: TeacherTagSelection,
    ) {
        val section = section(teacherId)
        try {
            section.replaceWith(userId, emptyDocument(teacherId)) { current ->
                remote.replaceVotes(teacherId, userId, selection.votes(current.myVotes()), selection.drafts)
            }
        } catch (refused: TeacherTagRefusedException) {
            val refusal = refused.refusal
            if (refusal is TeacherTagRefusal.LimitReached || refusal == TeacherTagRefusal.TagNotFound) {
                bestEffort { section.refresh(userId) }
            }
            throw refused
        }
    }

    private suspend fun optimistic(
        userId: String,
        teacherId: Int,
        change: (TeacherTagsDocument) -> TeacherTagsDocument,
        push: suspend (TeacherTagsDocument) -> TeacherTagsDocument,
    ) {
        val section = section(teacherId)
        try {
            section.editConfirmed(userId, emptyDocument(teacherId), change, push)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            bestEffort { section.refresh(userId) }
            throw error
        }
    }

    private fun section(teacherId: Int): DocumentSection<TeacherTagsDocument, TeacherTagsSnapshot> =
        sections.getOrPut(teacherId) {
            DocumentSection(
                cache = cache,
                serializer = TeacherTagsDocument.serializer(),
                keyPrefix = "teacher_tags:$teacherId",
                freshness = TAGS_FRESHNESS,
                fetch = { key -> remote.snapshot(teacherId, viewer = key.takeUnless { it == ANONYMOUS_VIEWER }) },
                toDomain = TeacherTagsDocument::toDomain,
            )
        }

    private val sections = ConcurrentHashMap<Int, DocumentSection<TeacherTagsDocument, TeacherTagsSnapshot>>()

    private suspend fun bestEffort(block: suspend () -> Unit) {
        try {
            block()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
        }
    }

    private fun emptyDocument(teacherId: Int) = TeacherTagsDocument(
        teacherId = teacherId,
        limits = TeacherTagLimits.Standard.let { TeacherTagLimitsDto(it.maxAgree, it.maxDisagree, it.maxCustomTags) },
    )

    private fun keyOf(viewer: String?) = viewer ?: ANONYMOUS_VIEWER
}

@Module
@InstallIn(SingletonComponent::class)
object TeacherTagsDataModule {
    @Provides
    @Singleton
    fun provideTeacherTagsApi(@SessionClient retrofit: Retrofit): TeacherTagsApi =
        retrofit.create(TeacherTagsApi::class.java)

    @Provides
    @Singleton
    fun provideTeacherTagsRemoteDataSource(
        mock: dagger.Lazy<MockTeacherTagsRemoteDataSource>,
        real: dagger.Lazy<RetrofitTeacherTagsRemoteDataSource>,
    ): TeacherTagsRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}

private val TAGS_FRESHNESS = 5.minutes

private const val ANONYMOUS_VIEWER = "anonymous"

internal const val STATUS_PUBLIC = "public"
internal const val STATUS_PENDING = "pending"

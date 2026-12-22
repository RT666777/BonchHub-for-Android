package org.bonchhub.community.feature.dating.data

import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.dating.domain.DatingDeckPage
import org.bonchhub.community.feature.dating.domain.DatingFilters
import org.bonchhub.community.feature.dating.domain.DatingLikeResult
import org.bonchhub.community.feature.dating.domain.DatingLikeTarget
import org.bonchhub.community.feature.dating.domain.DatingLikesPage
import org.bonchhub.community.feature.dating.domain.DatingMatch
import org.bonchhub.community.feature.dating.domain.DatingMode
import org.bonchhub.community.feature.dating.domain.DatingOwnProfile
import org.bonchhub.community.feature.dating.domain.DatingPhoto
import org.bonchhub.community.feature.dating.domain.DatingProfile
import org.bonchhub.community.feature.dating.domain.DatingProfileDraft
import org.bonchhub.community.feature.dating.domain.DatingRules
import org.bonchhub.community.feature.dating.domain.DatingSentLike
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RetrofitDatingRemoteDataSource @Inject constructor(
    private val api: DatingApi,
    private val clock: AppClock,
) : DatingRemoteDataSource {
    override suspend fun me(): DatingOwnProfile? = call { api.me().profile?.toDomain() }

    override suspend fun save(draft: DatingProfileDraft): DatingOwnProfile = call {
        api.save(draft.toRequest()).profile?.toDomain() ?: throw DatingException.Unavailable()
    }

    override suspend fun uploadPhoto(jpeg: ByteArray): DatingPhoto = call {
        val part = MultipartBody.Part.createFormData(
            name = "file",
            filename = "photo.jpg",
            body = jpeg.toRequestBody(JPEG),
        )
        api.uploadPhoto(part).toDomain()
    }

    override suspend fun setPaused(paused: Boolean): DatingOwnProfile = call {
        api.setPaused(DatingPausedRequest(paused)).profile?.toDomain() ?: throw DatingException.ProfileRequired()
    }

    override suspend fun deleteProfile() = call { api.deleteProfile() }

    override suspend fun deck(filters: DatingFilters, cursor: String?): DatingDeckPage = call {
        val query = filters.toDeckQuery()
        api.deck(
            mode = query.mode,
            ageMin = query.ageMin,
            ageMax = query.ageMax,
            verifiedOnly = query.verifiedOnly,
            courses = query.courses,
            cursor = cursor,
        ).toDomain()
    }

    override suspend fun like(
        userId: String,
        target: DatingLikeTarget,
        comment: String?,
        mode: DatingMode?,
    ): DatingLikeResult = call {
        api.like(
            DatingLikeRequest(userId = userId, target = target.toDto(), comment = comment, mode = mode?.wireName),
        ).toDomain()
    }

    override suspend fun skip(userId: String) = call { api.skip(DatingSkipRequest(userId)) }

    override suspend fun undoSkip(userId: String) = call { api.undoSkip(userId) }

    override suspend fun resetSkipped() = call { api.resetSkipped() }

    override suspend fun incomingLikes(cursor: String?): DatingLikesPage =
        call { api.incomingLikes(cursor).toDomain() }

    override suspend fun markLikesSeen(ids: List<String>) {
        if (ids.isEmpty()) return
        call { api.markLikesSeen(DatingSeenRequest(ids)) }
    }

    override suspend fun dismissLike(id: String) = call { api.dismissLike(id) }

    override suspend fun matches(): List<DatingMatch> = call { api.matches().matches.map { it.toDomain() } }

    override suspend fun sentLikes(): List<DatingSentLike> = call { api.sentLikes().likes.map { it.toDomain() } }

    override suspend fun withdrawLike(userId: String) = call { api.withdrawLike(userId) }

    override suspend fun block(userId: String) = call { api.block(userId) }

    override suspend fun unblock(userId: String) = call { api.unblock(userId) }

    override suspend fun blocked(): List<DatingProfile> = call { api.blocked().profiles.map { it.toDomain() } }

    private suspend fun <T> call(block: suspend () -> T): T = try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        throw datingFailure(error, clock.instant())
    }

    private companion object {
        val JPEG = "image/jpeg".toMediaType()
    }
}

internal fun datingFailure(error: Exception, now: Instant): Exception = when {
    error is DatingException -> error
    error.isShownAsRateLimitAlert -> error
    error is ApiException -> {
        val code = error.code
        when {
            code == "profile_required" -> DatingException.ProfileRequired()
            code == "profile_not_found" -> DatingException.NotFound()
            code == "quota_exhausted" -> DatingException.QuotaExhausted(
                resetsAt = (error.detail?.get("resetsAt") as? JsonPrimitive)?.contentOrNull
                    ?.let(::parseWireInstant)
                    ?: DatingRules.nextReset(now),
            )
            code != null && !error.serverMessage.isNullOrBlank() ->
                DatingException.Refused(code, error.serverMessage)
            error.statusCode == 401 -> DatingException.SignInRequired()
            error.statusCode == 404 -> DatingException.NotFound()
            error.statusCode == 413 -> DatingException.PhotoTooLarge()
            error.statusCode in 400..499 && error.statusCode != 408 && error.statusCode != 429 ->
                DatingException.Refused("http_${error.statusCode}", null)
            else -> DatingException.Unavailable(error)
        }
    }
    error is IOException || error is SerializationException || error is IllegalArgumentException ->
        DatingException.Unavailable(error)
    else -> DatingException.Unavailable(error)
}

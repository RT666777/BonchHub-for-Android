package org.bonchhub.community.feature.dating.data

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
import org.bonchhub.community.feature.dating.domain.DatingSentLike
import java.time.Instant

interface DatingRemoteDataSource {
    suspend fun me(): DatingOwnProfile?

    suspend fun save(draft: DatingProfileDraft): DatingOwnProfile

    suspend fun uploadPhoto(jpeg: ByteArray): DatingPhoto
    suspend fun setPaused(paused: Boolean): DatingOwnProfile
    suspend fun deleteProfile()

    suspend fun deck(filters: DatingFilters, cursor: String?): DatingDeckPage
    suspend fun like(userId: String, target: DatingLikeTarget, comment: String?, mode: DatingMode?): DatingLikeResult
    suspend fun skip(userId: String)
    suspend fun undoSkip(userId: String)
    suspend fun resetSkipped()

    suspend fun incomingLikes(cursor: String?): DatingLikesPage
    suspend fun markLikesSeen(ids: List<String>)
    suspend fun dismissLike(id: String)

    suspend fun matches(): List<DatingMatch>

    suspend fun sentLikes(): List<DatingSentLike>

    suspend fun withdrawLike(userId: String)

    suspend fun block(userId: String)
    suspend fun unblock(userId: String)
    suspend fun blocked(): List<DatingProfile>
}

sealed class DatingException(message: String? = null, cause: Throwable? = null) : Exception(message, cause) {
    class SignInRequired : DatingException()

    class ProfileRequired : DatingException()

    class QuotaExhausted(val resetsAt: Instant) : DatingException()

    class NotFound : DatingException()

    class Refused(val code: String, val serverMessage: String?) : DatingException(serverMessage)

    class PhotoTooLarge : DatingException()
    class Unavailable(cause: Throwable? = null) : DatingException(cause = cause)
}

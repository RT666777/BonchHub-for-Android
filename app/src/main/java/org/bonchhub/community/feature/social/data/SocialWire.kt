package org.bonchhub.community.feature.social.data

import org.bonchhub.community.core.time.parseServerTimestamp
import org.bonchhub.community.feature.social.domain.SocialCounts
import org.bonchhub.community.feature.social.domain.SocialMe
import org.bonchhub.community.feature.social.domain.SocialPeoplePage
import org.bonchhub.community.feature.social.domain.SocialPerson
import org.bonchhub.community.feature.social.domain.SocialRelation
import org.bonchhub.community.feature.social.domain.SocialStatus
import org.bonchhub.community.feature.social.domain.SocialSummary
import org.bonchhub.community.feature.social.domain.socialStatusOf
import org.bonchhub.community.feature.wall.data.WallDenialDto
import org.bonchhub.community.feature.wall.domain.WallDenial
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface SocialApi {
    @GET("social/users/{userId}")
    suspend fun summary(@Path("userId") userId: String): SocialSummaryDto

    @PUT("social/follows/{userId}")
    suspend fun follow(@Path("userId") userId: String): FollowAnswerDto

    @DELETE("social/follows/{userId}")
    suspend fun unfollow(@Path("userId") userId: String): FollowAnswerDto

    @DELETE("social/followers/{userId}")
    suspend fun removeFollower(@Path("userId") userId: String): FollowAnswerDto

    @POST("social/requests/{userId}/dismiss")
    suspend fun dismissRequest(@Path("userId") userId: String): FollowAnswerDto

    @GET("social/users/{userId}/{kind}")
    suspend fun people(
        @Path("userId") userId: String,
        @Path("kind") kind: String,
        @Query("offset") offset: Int,
        @Query("limit") limit: Int,
    ): SocialPeoplePageDto

    @GET("social/me")
    suspend fun me(): SocialMeDto

    @GET("social/me/requests")
    suspend fun requests(
        @Query("direction") direction: String,
        @Query("offset") offset: Int,
        @Query("limit") limit: Int,
    ): SocialPeoplePageDto

    @POST("social/requests/seen")
    suspend fun markRequestsSeen(): SocialMeDto
}

@Serializable
data class SocialPersonDto(
    @SerialName("userId") val userId: String,
    @SerialName("name") val name: String? = null,
    @SerialName("username") val username: String? = null,
    @SerialName("avatarUrl") val avatarUrl: String? = null,
    @SerialName("since") val since: String? = null,
    @SerialName("isSelf") val isSelf: Boolean = false,
    @SerialName("relation") val relation: SocialRelationDto? = null,
    @SerialName("isNew") val isNew: Boolean = false,
    @SerialName("group") val group: String? = null,
    @SerialName("mutualFriends") val mutualFriends: Int? = null,
)

@Serializable
data class SocialPeoplePageDto(
    @SerialName("users") val users: List<SocialPersonDto> = emptyList(),
    @SerialName("nextOffset") val nextOffset: Int? = null,
    @SerialName("hasMore") val hasMore: Boolean = false,
)

@Serializable
data class SocialMeDto(
    @SerialName("friends") val friends: Int = 0,
    @SerialName("followers") val followers: Int = 0,
    @SerialName("following") val following: Int = 0,
    @SerialName("incomingRequests") val incomingRequests: Int = 0,
    @SerialName("unseenRequests") val unseenRequests: Int = 0,
)

@Serializable
data class SocialFrameDto(
    @SerialName("type") val type: String? = null,
    @SerialName("peerUserId") val peerUserId: String? = null,
    @SerialName("relation") val relation: SocialRelationDto? = null,
    @SerialName("counts") val counts: SocialMeDto? = null,
)

@Serializable
data class SocialRelationDto(
    @SerialName("status") val status: String? = null,
    @SerialName("following") val following: Boolean = false,
    @SerialName("followedBy") val followedBy: Boolean = false,
    @SerialName("hasIncomingRequest") val hasIncomingRequest: Boolean? = null,
    @SerialName("requestDismissed") val requestDismissed: Boolean = false,
)

@Serializable
data class SocialCountsDto(
    @SerialName("friends") val friends: Int = 0,
    @SerialName("followers") val followers: Int = 0,
    @SerialName("following") val following: Int = 0,
)

@Serializable
data class SocialSummaryDto(
    @SerialName("userId") val userId: String,
    @SerialName("isSelf") val isSelf: Boolean = false,
    @SerialName("relation") val relation: SocialRelationDto = SocialRelationDto(),
    @SerialName("canFollow") val canFollow: Boolean = false,
    @SerialName("followDenial") val followDenial: WallDenialDto? = null,
    @SerialName("counts") val counts: SocialCountsDto = SocialCountsDto(),
)

@Serializable
data class FollowAnswerDto(
    @SerialName("userId") val userId: String? = null,
    @SerialName("relation") val relation: SocialRelationDto,
    @SerialName("changed") val changed: Boolean = false,
)

fun SocialRelationDto.toDomain(): SocialRelation {
    val status = SocialStatus.entries.firstOrNull { it.wireName == status } ?: socialStatusOf(following, followedBy)
    return SocialRelation(
        status = status,
        following = following,
        followedBy = followedBy,
        requestDismissed = requestDismissed,
        hasIncomingRequest = hasIncomingRequest ?: (status == SocialStatus.FOLLOWER && !requestDismissed),
    )
}

fun SocialMeDto.toDomain(): SocialMe = SocialMe(
    friends = friends.coerceAtLeast(0),
    followers = followers.coerceAtLeast(0),
    following = following.coerceAtLeast(0),
    incomingRequests = incomingRequests.coerceAtLeast(0),
    unseenRequests = unseenRequests.coerceAtLeast(0),
)

fun SocialPersonDto.toDomain(): SocialPerson = SocialPerson(
    userId = userId,
    name = name?.trim()?.takeIf { it.isNotEmpty() } ?: UNNAMED_PERSON,
    username = username?.takeIf { it.isNotBlank() },
    avatarUrl = avatarUrl?.takeIf { it.isNotBlank() },
    since = parseServerTimestamp(since),
    isSelf = isSelf,
    relation = relation?.toDomain(),
    isNew = isNew,
    group = group?.trim()?.takeIf { it.isNotEmpty() },
    mutualFriends = mutualFriends?.takeIf { it > 0 },
)

fun SocialPeoplePageDto.toDomain(): SocialPeoplePage = SocialPeoplePage(
    people = users.filter { it.userId.isNotBlank() }.map { it.toDomain() },
    nextOffset = nextOffset,
    hasMore = hasMore && nextOffset != null,
)

private const val UNNAMED_PERSON = "Студент"

fun SocialSummaryDto.toDomain(): SocialSummary = SocialSummary(
    userId = userId,
    isSelf = isSelf,
    relation = relation.toDomain(),
    canFollow = canFollow,
    followDenial = followDenial?.let { WallDenial(it.code, it.message) },
    counts = SocialCounts(counts.friends, counts.followers, counts.following),
)

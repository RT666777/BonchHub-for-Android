package org.bonchhub.community.feature.social.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.feature.feed.domain.FeedPost
import org.bonchhub.community.feature.wall.domain.WallDenial

enum class SocialStatus(val wireName: String) {
    NONE("none"),
    FOLLOWING("following"),
    FOLLOWER("follower"),
    FRIENDS("friends"),
}

fun socialStatusOf(following: Boolean, followedBy: Boolean): SocialStatus = when {
    following && followedBy -> SocialStatus.FRIENDS
    following -> SocialStatus.FOLLOWING
    followedBy -> SocialStatus.FOLLOWER
    else -> SocialStatus.NONE
}

@Immutable
data class SocialRelation(
    val status: SocialStatus,
    val following: Boolean,
    val followedBy: Boolean,
    val requestDismissed: Boolean = false,
    val hasIncomingRequest: Boolean = status == SocialStatus.FOLLOWER && !requestDismissed,
) {
    val isFriend: Boolean get() = status == SocialStatus.FRIENDS
}

@Immutable
data class SocialCounts(val friends: Int, val followers: Int, val following: Int)

@Immutable
data class SocialSummary(
    val userId: String,
    val isSelf: Boolean,
    val relation: SocialRelation,
    val canFollow: Boolean,
    val followDenial: WallDenial?,
    val counts: SocialCounts,
)

@Immutable
data class FollowEntry(
    val following: Boolean,
    val summary: SocialSummary?,
    val inFlight: Boolean,
    val settledAt: Long,
)

enum class FollowCircleState { FOLLOW, ACCEPT, FOLLOW_BACK, FOLLOWING, FRIENDS }

@Immutable
data class FollowCircle(
    val state: FollowCircleState,
    val isProminent: Boolean,
    val enabled: Boolean,
    val isBusy: Boolean,
)

val FollowCircle.isFollowing: Boolean
    get() = state == FollowCircleState.FOLLOWING || state == FollowCircleState.FRIENDS

fun SocialRelation.toggledFollowing(): SocialRelation = withFollowing(!following)

fun SocialRelation.withFollowing(following: Boolean): SocialRelation = SocialRelation(
    status = socialStatusOf(following, followedBy),
    following = following,
    followedBy = followedBy,
    requestDismissed = requestDismissed,
)

fun SocialSummary.applyingRelation(relation: SocialRelation): SocialSummary {
    if (relation.following == this.relation.following) return copy(relation = relation)
    val delta = if (relation.following) 1 else -1
    val moved = if (relation.followedBy) {
        counts.copy(friends = maxOf(0, counts.friends + delta))
    } else {
        counts.copy(followers = maxOf(0, counts.followers + delta))
    }
    return copy(relation = relation, counts = moved)
}

val SocialSummary.followersTotal: Int get() = counts.friends + counts.followers

fun followCircle(entry: FollowEntry?): FollowCircle {
    val summary = entry?.summary
        ?: return FollowCircle(
            state = if (entry?.following == true) FollowCircleState.FOLLOWING else FollowCircleState.FOLLOW,
            isProminent = entry?.following != true,
            enabled = false,
            isBusy = entry?.inFlight == true,
        )
    val relation = summary.relation
    val state = when {
        relation.following && relation.followedBy -> FollowCircleState.FRIENDS
        relation.following -> FollowCircleState.FOLLOWING
        relation.hasIncomingRequest -> FollowCircleState.ACCEPT
        relation.followedBy -> FollowCircleState.FOLLOW_BACK
        else -> FollowCircleState.FOLLOW
    }
    return FollowCircle(
        state = state,
        isProminent = !relation.following,
        enabled = summary.canFollow || relation.following,
        isBusy = entry.inFlight,
    )
}

fun effectiveFollowing(entry: FollowEntry?, post: FeedPost): Boolean = when {
    entry == null -> post.capabilities.followsAuthor
    entry.inFlight -> entry.following
    post.readAt > entry.settledAt -> post.capabilities.followsAuthor
    else -> entry.following
}

fun admitsSummary(entry: FollowEntry?, stamp: Long): Boolean =
    entry == null || (!entry.inFlight && stamp >= entry.settledAt)

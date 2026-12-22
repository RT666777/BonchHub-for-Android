package org.bonchhub.community.feature.social.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.search.SearchQuery
import org.bonchhub.community.core.search.filterBySearch
import java.time.Instant

@Immutable
data class SocialMe(
    val friends: Int,
    val followers: Int,
    val following: Int,
    val incomingRequests: Int,
    val unseenRequests: Int,
)

@Immutable
data class SocialPerson(
    val userId: String,
    val name: String,
    val username: String? = null,
    val avatarUrl: String? = null,
    val since: Instant? = null,
    val isSelf: Boolean = false,
    val relation: SocialRelation? = null,
    val isNew: Boolean = false,
    val group: String? = null,
    val mutualFriends: Int? = null,
) {
    val firstName: String get() = name.trim().substringBefore(' ').ifEmpty { name }
}

@Immutable
data class SocialPeoplePage(val people: List<SocialPerson>, val nextOffset: Int?, val hasMore: Boolean)

enum class SocialListKind(val wireName: String) {
    FRIENDS("friends"),
    FOLLOWERS("followers"),
    FOLLOWING("following"),
}

enum class SocialRequestDirection(val wireName: String) { INCOMING("incoming"), OUTGOING("outgoing") }

enum class SocialAction {
    FOLLOW,

    UNFOLLOW,

    DISMISS_REQUEST,

    REMOVE_FOLLOWER,
}

const val SOCIAL_PAGE_SIZE = 30

const val SOCIAL_PAGE_LIMIT = 100

const val SOCIAL_SEARCH_CAP = 500

fun socialReloadLimit(shown: Int): Int = shown.coerceIn(SOCIAL_PAGE_SIZE, SOCIAL_PAGE_LIMIT)

fun mergeReloadedPeople(
    current: List<SocialPerson>,
    fresh: List<SocialPerson>,
    retained: Set<String>,
): List<SocialPerson> {
    val wasNew = current.filter { it.isNew }.mapTo(HashSet()) { it.userId }
    val merged = fresh.mapTo(ArrayList(fresh.size + retained.size)) {
        if (it.userId in wasNew && !it.isNew) it.copy(isNew = true) else it
    }
    if (retained.isNotEmpty()) {
        val listed = fresh.mapTo(HashSet()) { it.userId }
        current.forEachIndexed { index, person ->
            if (person.userId in retained && person.userId !in listed) {
                merged.add(index.coerceAtMost(merged.size), person)
            }
        }
    }
    return merged
}

fun appendPeoplePage(current: List<SocialPerson>, page: List<SocialPerson>): List<SocialPerson> {
    if (page.isEmpty()) return current
    val known = current.mapTo(HashSet()) { it.userId }
    return current + page.filter { known.add(it.userId) }
}

fun List<SocialPerson>.matching(query: SearchQuery): List<SocialPerson> =
    filterBySearch(query) { listOf(it.name, it.username) }

fun SocialRelation.afterAction(action: SocialAction): SocialRelation = when (action) {
    SocialAction.FOLLOW -> withFollowing(true)
    SocialAction.UNFOLLOW -> withFollowing(false)
    SocialAction.DISMISS_REQUEST, SocialAction.REMOVE_FOLLOWER -> this
}

sealed interface FriendsBandLabel {
    data object FindFriends : FriendsBandLabel

    data class Followers(val count: Int) : FriendsBandLabel

    data class Friends(val friends: Int, val followers: Int) : FriendsBandLabel
}

fun friendsBandLabel(friends: Int, followers: Int, isOwn: Boolean): FriendsBandLabel? = when {
    friends > 0 -> FriendsBandLabel.Friends(friends, followers)
    isOwn -> FriendsBandLabel.FindFriends
    followers > 0 -> FriendsBandLabel.Followers(followers)
    else -> null
}

fun friendsBandList(friends: Int): SocialListKind =
    if (friends > 0) SocialListKind.FRIENDS else SocialListKind.FOLLOWERS

@Immutable
data class RequestNames(val shown: List<String>, val rest: Int)

fun requestNames(preview: List<SocialPerson>, count: Int): RequestNames? {
    val shown = preview.take(REQUEST_NAMES_SHOWN).map { it.firstName }.filter { it.isNotBlank() }
    if (shown.isEmpty()) return null
    return RequestNames(shown, rest = (count - shown.size).coerceAtLeast(0))
}

const val REQUEST_PREVIEW_LIMIT = 3

private const val REQUEST_NAMES_SHOWN = 2

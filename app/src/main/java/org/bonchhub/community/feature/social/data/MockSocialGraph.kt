package org.bonchhub.community.feature.social.data

import org.bonchhub.community.feature.social.domain.SocialAction
import org.bonchhub.community.feature.social.domain.SocialListKind
import org.bonchhub.community.feature.social.domain.SocialRequestDirection
import org.bonchhub.community.feature.social.domain.socialStatusOf
import java.time.Duration
import java.time.Instant

internal data class MockSocialPerson(
    val userId: String,
    val name: String,
    val username: String?,
    val isStudent: Boolean = true,
)

internal class MockSocialGraph(
    private val viewerId: String?,
    private val viewerName: String,
    people: List<MockSocialPerson>,
    seeds: List<String>,
    private val viewerFollows: () -> Set<String>,
    private val setViewerFollows: (userId: String, following: Boolean) -> Boolean,
    private val now: () -> Instant,
) {
    private val people: Map<String, MockSocialPerson> =
        people.filter { it.userId != viewerId }.associateByTo(LinkedHashMap()) { it.userId }

    private val lock = Any()

    private val followers = HashMap<String, Instant>()

    private val followedAt = HashMap<String, Instant>()
    private val dismissed = HashSet<String>()
    private val seen = HashSet<String>()

    init {
        if (viewerId != null) {
            val start = now()
            val known = seeds.filter { it in this.people }
            fun ago(hours: Long) = start.minus(Duration.ofHours(hours))

            known.take(FRIENDS).forEachIndexed { index, id ->
                followers[id] = ago(30L + index * 26)
                followedAt[id] = ago(28L + index * 26)
                setViewerFollows(id, true)
            }
            known.drop(FRIENDS).take(REQUESTS).forEachIndexed { index, id ->
                followers[id] = if (index == 0) start.minus(Duration.ofMinutes(20)) else ago(2L + index)
            }
            known.drop(FRIENDS + REQUESTS).take(KEPT).forEachIndexed { index, id ->
                followers[id] = ago(200L + index * 50)
                dismissed += id
                seen += id
            }
            known.drop(FRIENDS + REQUESTS + KEPT).take(SENT).forEachIndexed { index, id ->
                followedAt[id] = ago(5L + index * 70)
                setViewerFollows(id, true)
            }
        }
    }

    fun summary(userId: String): SocialSummaryDto = synchronized(lock) {
        val isSelf = userId == viewerId
        SocialSummaryDto(
            userId = userId,
            isSelf = isSelf,
            relation = if (isSelf) SocialRelationDto() else relation(userId),
            canFollow = !isSelf && viewerId != null,
            followDenial = null,
            counts = SocialCountsDto(
                friends = members(SocialListKind.FRIENDS, userId).size,
                followers = members(SocialListKind.FOLLOWERS, userId).size,
                following = members(SocialListKind.FOLLOWING, userId).size,
            ),
        )
    }

    fun people(userId: String, kind: SocialListKind, offset: Int, limit: Int): SocialPeoplePageDto =
        synchronized(lock) { page(members(kind, userId), offset, limit) }

    fun requests(direction: SocialRequestDirection, offset: Int, limit: Int): SocialPeoplePageDto =
        synchronized(lock) {
            val viewer = viewerId ?: return@synchronized SocialPeoplePageDto()
            when (direction) {
                SocialRequestDirection.INCOMING -> page(incoming(), offset, limit).let { page ->
                    page.copy(users = page.users.map { it.copy(isNew = it.userId !in seen) })
                }
                SocialRequestDirection.OUTGOING -> page(members(SocialListKind.FOLLOWING, viewer), offset, limit)
            }
        }

    fun me(): SocialMeDto = synchronized(lock) {
        val viewer = viewerId ?: return@synchronized SocialMeDto()
        val incoming = incoming()
        SocialMeDto(
            friends = members(SocialListKind.FRIENDS, viewer).size,
            followers = members(SocialListKind.FOLLOWERS, viewer).size,
            following = members(SocialListKind.FOLLOWING, viewer).size,
            incomingRequests = incoming.size,
            unseenRequests = incoming.count { it.first !in seen },
        )
    }

    fun markRequestsSeen(): SocialMeDto = synchronized(lock) {
        incoming().forEach { seen += it.first }
        me()
    }

    fun perform(userId: String, action: SocialAction): FollowAnswerDto = synchronized(lock) {
        val before = relation(userId)
        when (action) {
            SocialAction.FOLLOW -> {
                if (setViewerFollows(userId, true)) followedAt[userId] = now()
                seen += userId
            }
            SocialAction.UNFOLLOW -> {
                setViewerFollows(userId, false)
                followedAt -= userId
            }
            SocialAction.DISMISS_REQUEST -> if (before.followedBy && !before.following) {
                dismissed += userId
                seen += userId
            }
            SocialAction.REMOVE_FOLLOWER -> {
                followers -= userId
                dismissed -= userId
                seen -= userId
            }
        }
        val after = relation(userId)
        FollowAnswerDto(userId = userId, relation = after, changed = after != before)
    }

    private fun follows(follower: String, followee: String): Boolean = when {
        follower == followee -> false
        follower == viewerId -> followee in viewerFollows()
        followee == viewerId -> follower in followers
        else -> {
            val a = people[follower]
            val b = people[followee]
            a != null && b != null && a.isStudent && b.isStudent &&
                demoSocialSeed("$follower>$followee") % OTHERS_FOLLOW_ONE_IN == 0
        }
    }

    private fun relation(other: String): SocialRelationDto {
        val viewer = viewerId ?: return SocialRelationDto(status = socialStatusOf(false, false).wireName)
        val following = follows(viewer, other)
        val followedBy = follows(other, viewer)
        val isDismissed = followedBy && other in dismissed
        return SocialRelationDto(
            status = socialStatusOf(following, followedBy).wireName,
            following = following,
            followedBy = followedBy,
            hasIncomingRequest = followedBy && !following && !isDismissed,
            requestDismissed = isDismissed,
        )
    }

    private fun members(kind: SocialListKind, userId: String): List<Pair<String, Instant>> {
        val everyone = people.keys + listOfNotNull(viewerId)
        return everyone.mapNotNull { other ->
            if (other == userId) return@mapNotNull null
            val out = follows(userId, other)
            val back = follows(other, userId)
            val listed = when (kind) {
                SocialListKind.FRIENDS -> out && back
                SocialListKind.FOLLOWERS -> back && !out
                SocialListKind.FOLLOWING -> out && !back
            }
            if (listed) other to since(userId, other, incoming = kind == SocialListKind.FOLLOWERS) else null
        }.sortedWith(compareByDescending<Pair<String, Instant>> { it.second }.thenBy { it.first })
    }

    private fun incoming(): List<Pair<String, Instant>> {
        val viewer = viewerId ?: return emptyList()
        return members(SocialListKind.FOLLOWERS, viewer).filter { it.first !in dismissed }
    }

    private fun since(userId: String, other: String, incoming: Boolean): Instant {
        val stored = when {
            userId == viewerId -> if (incoming) followers[other] else followedAt[other] ?: followers[other]
            other == viewerId -> if (incoming) followedAt[userId] else followers[userId]
            else -> null
        }
        return stored ?: EPOCH.plus(Duration.ofHours((demoSocialSeed("$userId~$other") % UNDATED_SPREAD_HOURS).toLong()))
    }

    private fun page(rows: List<Pair<String, Instant>>, offset: Int, limit: Int): SocialPeoplePageDto {
        val start = offset.coerceIn(0, rows.size)
        val end = (start + limit.coerceAtLeast(1)).coerceAtMost(rows.size)
        val hasMore = end < rows.size
        return SocialPeoplePageDto(
            users = rows.subList(start, end).mapNotNull { (id, since) -> person(id, since) },
            nextOffset = end.takeIf { hasMore },
            hasMore = hasMore,
        )
    }

    private fun person(userId: String, since: Instant): SocialPersonDto? {
        if (userId == viewerId) {
            return SocialPersonDto(userId = userId, name = viewerName, since = since.toString(), isSelf = true)
        }
        val person = people[userId] ?: return null
        return SocialPersonDto(
            userId = userId,
            name = person.name,
            username = person.username,
            since = since.toString(),
            relation = relation(userId),
        )
    }

    private companion object {
        const val FRIENDS = 5
        const val REQUESTS = 2
        const val KEPT = 2
        const val SENT = 2

        const val OTHERS_FOLLOW_ONE_IN = 5

        val EPOCH: Instant = Instant.parse("2026-01-01T00:00:00Z")
        const val UNDATED_SPREAD_HOURS = 4_000
    }
}

internal const val MOCK_SOCIAL_SEEDS = 11

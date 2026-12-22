package org.bonchhub.community.feature.social.domain

import org.bonchhub.community.feature.feed.domain.FeedCapabilities
import org.bonchhub.community.feature.feed.domain.feedPost
import org.bonchhub.community.feature.wall.domain.WallDenial
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialRulesTest {
    private fun relation(following: Boolean, followedBy: Boolean) =
        SocialRelation(socialStatusOf(following, followedBy), following, followedBy)

    private fun summary(
        following: Boolean = false,
        followedBy: Boolean = false,
        canFollow: Boolean = true,
        friends: Int = 10,
        followers: Int = 20,
        denial: WallDenial? = null,
    ) = SocialSummary(
        userId = "u2",
        isSelf = false,
        relation = relation(following, followedBy),
        canFollow = canFollow,
        followDenial = denial,
        counts = SocialCounts(friends = friends, followers = followers, following = 5),
    )

    private fun entry(
        summary: SocialSummary? = summary(),
        following: Boolean = summary?.relation?.following ?: false,
        inFlight: Boolean = false,
        settledAt: Long = 10,
    ) = FollowEntry(following, summary, inFlight, settledAt)

    @Test
    fun `flipping the following side keeps followedBy and recomputes the word`() {
        assertEquals(SocialStatus.FOLLOWING, relation(false, false).toggledFollowing().status)
        assertEquals(SocialStatus.FRIENDS, relation(false, true).toggledFollowing().status)
        assertEquals(SocialStatus.NONE, relation(true, false).toggledFollowing().status)
        assertEquals(SocialStatus.FOLLOWER, relation(true, true).toggledFollowing().status)
        assertTrue(relation(true, true).toggledFollowing().followedBy)
        assertTrue(relation(false, true).toggledFollowing().following)
    }

    @Test
    fun `setting the side asked for does not turn a stale follow into an unfollow`() {
        assertEquals(relation(true, false), relation(true, false).withFollowing(true))
        assertEquals(relation(false, true), relation(true, true).withFollowing(false))
    }

    @Test
    fun `following somebody who follows back moves a friend, anybody else a follower`() {
        val mutual = summary(followedBy = true).applyingRelation(relation(true, true))
        assertEquals(11, mutual.counts.friends)
        assertEquals(20, mutual.counts.followers)

        val stranger = summary(followedBy = false).applyingRelation(relation(true, false))
        assertEquals(10, stranger.counts.friends)
        assertEquals(21, stranger.counts.followers)
    }

    @Test
    fun `unfollowing takes the same bucket back and never goes below zero`() {
        val before = summary(following = true, followedBy = true, friends = 0, followers = 0)
        val after = before.applyingRelation(relation(false, true))
        assertEquals(0, after.counts.friends)
        assertEquals(0, after.counts.followers)

        val counted = summary(following = true, followedBy = false, followers = 7)
            .applyingRelation(relation(false, false))
        assertEquals(6, counted.counts.followers)
    }

    @Test
    fun `an answer that changes nothing replaces the relation and leaves the numbers alone`() {
        val before = summary(following = true, followedBy = false)
        val after = before.applyingRelation(relation(true, true))

        assertEquals(before.counts, after.counts)
        assertEquals(relation(true, true), after.relation)
    }

    @Test
    fun `the follower total does not count a friend twice`() {
        assertEquals(30, summary(friends = 10, followers = 20).followersTotal)
        assertEquals(0, summary(friends = 0, followers = 0).followersTotal)
    }

    @Test
    fun `the circle is in its place and dimmed until the summary arrives`() {
        val unknown = followCircle(null)
        assertEquals(FollowCircleState.FOLLOW, unknown.state)
        assertFalse(unknown.enabled)

        val followedElsewhere = followCircle(entry(summary = null, following = true))
        assertEquals(FollowCircleState.FOLLOWING, followedElsewhere.state)
        assertFalse(followedElsewhere.enabled)
        assertFalse(followedElsewhere.isProminent)
    }

    @Test
    fun `the circle's state follows the two flags and only a pair not yet followed is prominent`() {
        assertEquals(FollowCircleState.FOLLOW, followCircle(entry(summary(false, false))).state)
        assertEquals(FollowCircleState.ACCEPT, followCircle(entry(summary(false, true))).state)
        val kept = summary(false, true).let { it.copy(relation = it.relation.copy(requestDismissed = true, hasIncomingRequest = false)) }
        assertEquals(FollowCircleState.FOLLOW_BACK, followCircle(entry(kept)).state)
        assertEquals(FollowCircleState.FOLLOWING, followCircle(entry(summary(true, false))).state)
        assertEquals(FollowCircleState.FRIENDS, followCircle(entry(summary(true, true))).state)

        assertTrue(followCircle(entry(summary(false, true))).isProminent)
        assertFalse(followCircle(entry(summary(true, true))).isProminent)
    }

    @Test
    fun `a person who cannot be followed can still be left`() {
        val denied = summary(canFollow = false, denial = WallDenial("blocked", "Нельзя"))
        assertFalse(followCircle(entry(denied)).enabled)

        val leaving = summary(following = true, canFollow = false)
        assertTrue(followCircle(entry(leaving)).enabled)
    }

    @Test
    fun `the circle is busy exactly while a write is in flight`() {
        assertTrue(followCircle(entry(inFlight = true)).isBusy)
        assertFalse(followCircle(entry(inFlight = false)).isBusy)
    }

    @Test
    fun `a tap on a followed person unfollows`() {
        assertTrue(followCircle(entry(summary(true, false))).isFollowing)
        assertTrue(followCircle(entry(summary(true, true))).isFollowing)
        assertFalse(followCircle(entry(summary(false, true))).isFollowing)
    }

    private fun post(readAt: Long, followsAuthor: Boolean) = feedPost(
        id = 1,
        capabilities = FeedCapabilities.None.copy(followsAuthor = followsAuthor),
        readAt = readAt,
    )

    @Test
    fun `with nothing known the post says`() {
        assertTrue(effectiveFollowing(null, post(readAt = 1, followsAuthor = true)))
        assertFalse(effectiveFollowing(null, post(readAt = 1, followsAuthor = false)))
    }

    @Test
    fun `a post read after the write settled wins over the write`() {
        val settled = entry(following = false, settledAt = 10)
        assertTrue(effectiveFollowing(settled, post(readAt = 11, followsAuthor = true)))
    }

    @Test
    fun `a post read before the write settled loses to it`() {
        val settled = entry(following = true, settledAt = 10)
        assertTrue(effectiveFollowing(settled, post(readAt = 9, followsAuthor = false)))
        assertTrue(effectiveFollowing(settled, post(readAt = 10, followsAuthor = false)))
    }

    @Test
    fun `a write in flight wins over any read`() {
        val guess = entry(following = true, inFlight = true, settledAt = 0)
        assertTrue(effectiveFollowing(guess, post(readAt = 1_000, followsAuthor = false)))
    }

    @Test
    fun `a summary is admitted when nothing is known or nothing has happened since it began`() {
        assertTrue(admitsSummary(null, stamp = 1))
        assertTrue(admitsSummary(entry(settledAt = 10), stamp = 10))
        assertTrue(admitsSummary(entry(settledAt = 10), stamp = 11))
    }

    @Test
    fun `a summary begun before a write that has since settled is refused`() {
        assertFalse(admitsSummary(entry(settledAt = 10), stamp = 9))
    }

    @Test
    fun `a summary is refused while a tap is in flight`() {
        assertFalse(admitsSummary(entry(inFlight = true, settledAt = 0), stamp = 100))
    }
}

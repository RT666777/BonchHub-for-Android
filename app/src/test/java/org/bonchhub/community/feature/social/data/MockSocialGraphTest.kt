package org.bonchhub.community.feature.social.data

import org.bonchhub.community.feature.social.domain.SocialAction
import org.bonchhub.community.feature.social.domain.SocialListKind
import org.bonchhub.community.feature.social.domain.SocialRequestDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class MockSocialGraphTest {
    private val now = Instant.parse("2026-11-29T12:00:00Z")
    private val students = (1..14).map { MockSocialPerson("s$it", "Студент $it", "student$it") }
    private val community = MockSocialPerson("club", "IT-клуб", "itclub", isStudent = false)

    private val follows = LinkedHashSet<String>()

    private fun graph(viewer: String? = "me") = MockSocialGraph(
        viewerId = viewer,
        viewerName = "Демо Студент",
        people = students + community,
        seeds = students.map { it.userId },
        viewerFollows = { follows.toSet() },
        setViewerFollows = { id, on -> if (on) follows.add(id) else follows.remove(id) },
        now = { now },
    )

    private fun MockSocialGraph.ids(kind: SocialListKind, of: String = "me") =
        people(of, kind, offset = 0, limit = 100).users.map { it.userId }

    @Test
    fun `the seeds give every section of «Друзья» something to show`() {
        val graph = graph()

        assertEquals(setOf("s1", "s2", "s3", "s4", "s5"), graph.ids(SocialListKind.FRIENDS).toSet())
        assertEquals(setOf("s6", "s7", "s8", "s9"), graph.ids(SocialListKind.FOLLOWERS).toSet())
        assertEquals(setOf("s10", "s11"), graph.ids(SocialListKind.FOLLOWING).toSet())

        val me = graph.me()
        assertEquals(5, me.friends)
        assertEquals(4, me.followers)
        assertEquals(2, me.following)
        assertEquals(2, me.incomingRequests)
        assertEquals(2, me.unseenRequests)
    }

    @Test
    fun `incoming requests are the newest links and carry the mark until they are looked at`() {
        val graph = graph()

        val incoming = graph.requests(SocialRequestDirection.INCOMING, 0, 30).users
        assertEquals(listOf("s6", "s7"), incoming.map { it.userId })
        assertTrue(incoming.all { it.isNew })
        assertTrue(incoming.all { it.relation!!.hasIncomingRequest == true })

        assertEquals(0, graph.markRequestsSeen().unseenRequests)
        assertTrue(graph.requests(SocialRequestDirection.INCOMING, 0, 30).users.none { it.isNew })
        assertEquals(2, graph.me().incomingRequests)
    }

    @Test
    fun `accepting a request makes a friend and takes it out of the requests and the followers`() {
        val graph = graph()

        val answer = graph.perform("s6", SocialAction.FOLLOW)

        assertTrue(answer.changed)
        assertEquals("friends", answer.relation.status)
        assertTrue("s6" in graph.ids(SocialListKind.FRIENDS))
        assertFalse("s6" in graph.ids(SocialListKind.FOLLOWERS))
        assertEquals(1, graph.me().incomingRequests)
        assertEquals(1, graph.me().unseenRequests)
        assertFalse(graph.perform("s6", SocialAction.FOLLOW).changed)
    }

    @Test
    fun `a request left among the followers stays a follower and stops being a request`() {
        val graph = graph()

        val answer = graph.perform("s7", SocialAction.DISMISS_REQUEST)

        assertTrue(answer.relation.requestDismissed)
        assertEquals(false, answer.relation.hasIncomingRequest)
        assertEquals("follower", answer.relation.status)
        assertTrue("s7" in graph.ids(SocialListKind.FOLLOWERS))
        assertEquals(listOf("s6"), graph.requests(SocialRequestDirection.INCOMING, 0, 30).users.map { it.userId })
        assertFalse(graph.perform("s1", SocialAction.DISMISS_REQUEST).changed)
    }

    @Test
    fun `removing a friend leaves them a follower, and removing a follower leaves nothing`() {
        val graph = graph()

        val unfollowed = graph.perform("s1", SocialAction.UNFOLLOW)
        assertEquals("follower", unfollowed.relation.status)
        assertTrue("s1" in graph.ids(SocialListKind.FOLLOWERS))
        assertEquals(true, unfollowed.relation.hasIncomingRequest)

        val removed = graph.perform("s8", SocialAction.REMOVE_FOLLOWER)
        assertEquals("none", removed.relation.status)
        assertFalse("s8" in graph.ids(SocialListKind.FOLLOWERS))
    }

    @Test
    fun `outgoing requests are the follows not answered, and one taken back is gone`() {
        val graph = graph()
        assertEquals(setOf("s10", "s11"), graph.requests(SocialRequestDirection.OUTGOING, 0, 30).users.map { it.userId }.toSet())

        graph.perform("s10", SocialAction.UNFOLLOW)

        assertEquals(listOf("s11"), graph.requests(SocialRequestDirection.OUTGOING, 0, 30).users.map { it.userId })
        assertFalse("s10" in follows)
    }

    @Test
    fun `a follow made elsewhere — in the feed — is seen here`() {
        val graph = graph()

        follows += "club"
        follows += "s12"

        assertTrue("club" in graph.ids(SocialListKind.FOLLOWING))
        assertTrue(graph.summary("s12").relation.following)
        assertEquals(0, graph.summary("club").counts.following)
        assertEquals(1, graph.summary("club").counts.followers)
    }

    @Test
    fun `a person's counts are exactly the lengths of their lists, which do not overlap`() {
        val graph = graph()

        (students.map { it.userId } + "me").forEach { id ->
            val counts = graph.summary(id).counts
            val friends = graph.ids(SocialListKind.FRIENDS, id)
            val followers = graph.ids(SocialListKind.FOLLOWERS, id)
            val following = graph.ids(SocialListKind.FOLLOWING, id)
            assertEquals(id, counts.friends, friends.size)
            assertEquals(id, counts.followers, followers.size)
            assertEquals(id, counts.following, following.size)
            assertEquals(id, friends.size + followers.size + following.size, (friends + followers + following).toSet().size)
            assertFalse(id, id in friends + followers + following)
        }
    }

    @Test
    fun `friendship is mutual from both ends, and the viewer is in a friend's list as themselves`() {
        val graph = graph()

        val friendsOfS1 = graph.people("s1", SocialListKind.FRIENDS, 0, 100).users
        val me = friendsOfS1.single { it.userId == "me" }
        assertTrue(me.isSelf)
        assertEquals("Демо Студент", me.name)
        assertNull(me.relation)

        students.forEach { a ->
            graph.ids(SocialListKind.FRIENDS, a.userId).filter { it != "me" }.forEach { b ->
                assertTrue("${a.userId}-$b", a.userId in graph.ids(SocialListKind.FRIENDS, b))
            }
        }
    }

    @Test
    fun `a list is paged, and the page says where the next one starts`() {
        val graph = graph()

        val first = graph.people("me", SocialListKind.FRIENDS, offset = 0, limit = 2)
        assertEquals(2, first.users.size)
        assertTrue(first.hasMore)
        assertEquals(2, first.nextOffset)

        val rest = graph.people("me", SocialListKind.FRIENDS, offset = 2, limit = 30)
        assertEquals(3, rest.users.size)
        assertFalse(rest.hasMore)
        assertNull(rest.nextOffset)
        assertTrue((first.users + rest.users).map { it.userId }.toSet().size == 5)

        assertTrue(graph.people("me", SocialListKind.FRIENDS, offset = 99, limit = 30).users.isEmpty())
    }

    @Test
    fun `a guest has nothing of their own, follows nobody, and still sees people's lists`() {
        val graph = graph(viewer = null)

        assertTrue(follows.isEmpty())
        assertEquals(SocialMeDto(), graph.me())
        assertTrue(graph.requests(SocialRequestDirection.INCOMING, 0, 30).users.isEmpty())
        val summary = graph.summary("s1")
        assertFalse(summary.canFollow)
        assertEquals("none", summary.relation.status)
        assertEquals(summary.counts.followers, graph.people("s1", SocialListKind.FOLLOWERS, 0, 100).users.size)
    }
}

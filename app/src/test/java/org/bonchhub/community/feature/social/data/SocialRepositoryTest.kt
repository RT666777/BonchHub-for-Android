package org.bonchhub.community.feature.social.data

import org.bonchhub.community.testing.serverOnlyLkAccess
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.feature.feed.data.FakeTokenStore
import org.bonchhub.community.feature.feed.data.InMemoryPreferences
import org.bonchhub.community.feature.social.domain.FollowEntry
import org.bonchhub.community.feature.social.domain.SocialAction
import org.bonchhub.community.feature.social.domain.SocialListKind
import org.bonchhub.community.feature.social.domain.SocialRequestDirection
import org.bonchhub.community.feature.social.domain.SocialStatus
import org.bonchhub.community.feature.wall.domain.WallException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class SocialRepositoryTest {
    private class FakeSocialRemote : SocialRemoteDataSource {
        val log = ArrayList<String>()
        var onSummary: suspend (String) -> SocialSummaryDto = { summaryDto(it) }
        var onFollow: suspend (String, Boolean) -> FollowAnswerDto = { id, follow -> answerDto(id, following = follow) }
        var onOther: suspend (String, SocialAction) -> FollowAnswerDto = { id, _ -> answerDto(id, following = false, followedBy = true) }
        var onPeople: suspend (String, SocialListKind) -> SocialPeoplePageDto = { _, _ -> SocialPeoplePageDto() }

        override suspend fun summary(userId: String): SocialSummaryDto {
            log += "summary $userId"
            return onSummary(userId)
        }

        override suspend fun perform(userId: String, action: SocialAction): FollowAnswerDto = when (action) {
            SocialAction.FOLLOW, SocialAction.UNFOLLOW -> {
                log += "follow $userId ${action == SocialAction.FOLLOW}"
                onFollow(userId, action == SocialAction.FOLLOW)
            }
            else -> {
                log += "${action.name.lowercase()} $userId"
                onOther(userId, action)
            }
        }

        override suspend fun people(userId: String, kind: SocialListKind, offset: Int, limit: Int): SocialPeoplePageDto {
            log += "people $userId ${kind.wireName} $offset $limit"
            return onPeople(userId, kind)
        }

        override suspend fun requests(direction: SocialRequestDirection, offset: Int, limit: Int) = SocialPeoplePageDto()

        override suspend fun me() = SocialMeDto()

        override suspend fun markRequestsSeen() = SocialMeDto()
    }

    private class Rig(scope: TestScope, viewer: String? = "viewer-a") {
        val tokens = FakeTokenStore(viewer)
        val remote = FakeSocialRemote()
        val repository = SocialRepository(
            remote,
            AccountRepository(tokens, InMemoryPreferences(), unreachable(), serverOnlyLkAccess(tokens)),
            scope.backgroundScope,
        )

        suspend fun entry(userId: String = "u2"): FollowEntry? = repository.entry(userId).first()
    }

    @Test
    fun `a summary becomes the entry for that person`() = runTest {
        val rig = Rig(this)
        rig.remote.onSummary = { summaryDto(it, following = true, followedBy = true, friends = 4, followers = 9) }

        rig.repository.refreshSummary("u2")

        val entry = rig.entry()!!
        assertTrue(entry.following)
        assertFalse(entry.inFlight)
        assertEquals(4, entry.summary!!.counts.friends)
        assertTrue(entry.settledAt > 0)
    }

    @Test
    fun `a summary that could not be read leaves nothing behind`() = runTest {
        val rig = Rig(this)
        rig.remote.onSummary = { throw ApiException(statusCode = 503) }

        rig.repository.refreshSummary("u2")

        assertNull(rig.entry())
    }

    @Test
    fun `a signed out viewer reads summaries too`() = runTest {
        val rig = Rig(this, viewer = null)

        rig.repository.refreshSummary("u2")

        assertNotNull(rig.entry())
    }

    @Test
    fun `a follow is drawn at once with the counts moved, then replaced by the answer`() = runTest {
        val rig = Rig(this)
        rig.remote.onSummary = { summaryDto(it, following = false, followedBy = true, friends = 10, followers = 20) }
        rig.repository.refreshSummary("u2")
        val held = CompletableDeferred<FollowAnswerDto>()
        rig.remote.onFollow = { _, _ -> held.await() }

        val result = launch { rig.repository.setFollowing("u2", follow = true) }
        runCurrent()

        val guess = rig.entry()!!
        assertTrue(guess.following)
        assertTrue(guess.inFlight)
        assertEquals(11, guess.summary!!.counts.friends)
        assertEquals(SocialStatus.FRIENDS, guess.summary!!.relation.status)

        held.complete(answerDto("u2", following = true, followedBy = true))
        result.join()

        val settled = rig.entry()!!
        assertTrue(settled.following)
        assertFalse(settled.inFlight)
        assertEquals(11, settled.summary!!.counts.friends)
        assertTrue(settled.settledAt > 0)
    }

    @Test
    fun `the answer decides when it disagrees with the guess`() = runTest {
        val rig = Rig(this)
        rig.repository.refreshSummary("u2")
        rig.remote.onFollow = { id, _ -> answerDto(id, following = true, followedBy = true) }

        val relation = rig.repository.setFollowing("u2", follow = true)

        assertEquals(SocialStatus.FRIENDS, relation.status)
        assertEquals(SocialStatus.FRIENDS, rig.entry()!!.summary!!.relation.status)
    }

    @Test
    fun `a refusal puts back what was there and says the server's words`() = runTest {
        val rig = Rig(this)
        rig.remote.onSummary = { summaryDto(it, following = false, friends = 10, followers = 20) }
        rig.repository.refreshSummary("u2")
        val before = rig.entry()!!
        rig.remote.onFollow = { _, _ ->
            throw ApiException(statusCode = 403, code = "blocked", serverMessage = "Вы не можете добавить этого человека.")
        }

        try {
            rig.repository.setFollowing("u2", follow = true)
            fail("the refusal must reach the caller")
        } catch (refused: WallException.Refused) {
            assertEquals("blocked", refused.code)
            assertEquals("Вы не можете добавить этого человека.", refused.serverMessage)
        }

        assertEquals(before.copy(inFlight = false), rig.entry())
    }

    @Test
    fun `a refusal for a person nobody knew leaves no entry`() = runTest {
        val rig = Rig(this)
        rig.remote.onFollow = { _, _ -> throw ApiException(statusCode = 404, code = "user_not_found", serverMessage = "Профиля нет или он приватный.") }

        try {
            rig.repository.setFollowing("u2", follow = true)
            fail("the refusal must reach the caller")
        } catch (_: WallException) {
        }

        assertNull(rig.entry())
    }

    @Test
    fun `a lost connection is unavailable and rolls back all the same`() = runTest {
        val rig = Rig(this)
        rig.repository.refreshSummary("u2")
        rig.remote.onFollow = { _, _ -> throw java.io.IOException("offline") }

        try {
            rig.repository.setFollowing("u2", follow = true)
            fail("the failure must reach the caller")
        } catch (_: WallException.Unavailable) {
        }

        assertFalse(rig.entry()!!.following)
        assertFalse(rig.entry()!!.inFlight)
    }

    @Test
    fun `a second tap on the same person waits for the first and starts from what it left`() = runTest {
        val rig = Rig(this)
        rig.repository.refreshSummary("u2")
        val held = CompletableDeferred<FollowAnswerDto>()
        var first = true
        rig.remote.onFollow = { id, follow ->
            if (first) {
                first = false
                held.await()
            } else {
                answerDto(id, following = follow)
            }
        }

        val tapOne = launch { rig.repository.setFollowing("u2", follow = true) }
        val tapTwo = launch { rig.repository.setFollowing("u2", follow = false) }
        runCurrent()
        assertEquals(listOf("summary u2", "follow u2 true"), rig.remote.log)

        held.complete(answerDto("u2", following = true))
        tapOne.join()
        tapTwo.join()

        assertEquals(listOf("summary u2", "follow u2 true", "follow u2 false"), rig.remote.log)
        assertFalse(rig.entry()!!.following)
    }

    @Test
    fun `a summary arriving during a write is not applied`() = runTest {
        val rig = Rig(this)
        rig.repository.refreshSummary("u2")
        val held = CompletableDeferred<FollowAnswerDto>()
        rig.remote.onFollow = { _, _ -> held.await() }
        val write = launch { rig.repository.setFollowing("u2", follow = true) }
        runCurrent()

        rig.remote.onSummary = { summaryDto(it, following = false) }
        rig.repository.refreshSummary("u2")

        assertTrue(rig.entry()!!.following)
        assertTrue(rig.entry()!!.inFlight)

        held.complete(answerDto("u2", following = true))
        write.join()
        assertTrue(rig.entry()!!.following)
    }

    @Test
    fun `a summary begun before a write that has since settled is not applied`() = runTest {
        val rig = Rig(this)
        val heldSummary = CompletableDeferred<SocialSummaryDto>()
        rig.remote.onSummary = { heldSummary.await() }
        val read = launch { rig.repository.refreshSummary("u2") }
        runCurrent()

        rig.repository.setFollowing("u2", follow = true)
        assertTrue(rig.entry()!!.following)

        heldSummary.complete(summaryDto("u2", following = false))
        read.join()

        assertTrue(rig.entry()!!.following)
    }

    @Test
    fun `a summary begun after a write replaces what it knew`() = runTest {
        val rig = Rig(this)
        rig.repository.setFollowing("u2", follow = true)
        rig.remote.onSummary = { summaryDto(it, following = false, followers = 77) }

        rig.repository.refreshSummary("u2")

        val entry = rig.entry()!!
        assertFalse(entry.following)
        assertEquals(77, entry.summary!!.counts.followers)
    }

    @Test
    fun `another viewer starts with nothing`() = runTest {
        val rig = Rig(this)
        rig.repository.refreshSummary("u2")
        assertNotNull(rig.entry())

        rig.tokens.signIn("viewer-b")
        runCurrent()

        assertNull(rig.entry())
    }

    @Test
    fun `signing out clears what the last viewer knew`() = runTest {
        val rig = Rig(this)
        rig.repository.refreshSummary("u2")

        rig.tokens.signIn(null)
        runCurrent()

        assertNull(rig.entry())
    }

    @Test
    fun `a follow answered after a sign-out writes nothing into the next viewer's map`() = runTest {
        val rig = Rig(this)
        rig.repository.refreshSummary("u2")
        val held = CompletableDeferred<FollowAnswerDto>()
        rig.remote.onFollow = { _, _ -> held.await() }
        val write = launch { rig.repository.setFollowing("u2", follow = true) }
        runCurrent()

        rig.tokens.signIn("viewer-b")
        runCurrent()
        held.complete(answerDto("u2", following = true))
        write.join()

        assertNull(rig.entry())
    }

    @Test
    fun `a refusal after a sign-out does not restore the last viewer's entry either`() = runTest {
        val rig = Rig(this)
        rig.repository.refreshSummary("u2")
        val held = CompletableDeferred<FollowAnswerDto>()
        rig.remote.onFollow = { _, _ -> held.await() }
        val write = launch {
            try {
                rig.repository.setFollowing("u2", follow = true)
            } catch (_: WallException) {
            }
        }
        runCurrent()

        rig.tokens.signIn("viewer-b")
        runCurrent()
        held.completeExceptionally(ApiException(statusCode = 403, code = "blocked", serverMessage = "Нельзя"))
        write.join()

        assertNull(rig.entry())
    }

    @Test
    fun `leaving a request among the followers changes the pair and none of the person's counts`() = runTest {
        val rig = Rig(this)
        rig.remote.onSummary = { summaryDto(it, following = false, followedBy = true, friends = 10, followers = 20) }
        rig.repository.refreshSummary("u2")
        assertTrue(rig.entry()!!.summary!!.relation.hasIncomingRequest)
        rig.remote.onOther = { id, _ ->
            FollowAnswerDto(
                userId = id,
                relation = SocialRelationDto(
                    status = "follower", following = false, followedBy = true,
                    hasIncomingRequest = false, requestDismissed = true,
                ),
                changed = true,
            )
        }

        val relation = rig.repository.perform("u2", SocialAction.DISMISS_REQUEST)

        assertTrue(relation.requestDismissed)
        val summary = rig.entry()!!.summary!!
        assertFalse(summary.relation.hasIncomingRequest)
        assertFalse(rig.entry()!!.inFlight)
        assertEquals(10, summary.counts.friends)
        assertEquals(20, summary.counts.followers)
        assertEquals(listOf("summary u2", "dismiss_request u2"), rig.remote.log)
    }

    @Test
    fun `an action on somebody nobody looked at leaves no entry behind`() = runTest {
        val rig = Rig(this)

        rig.repository.perform("u9", SocialAction.REMOVE_FOLLOWER)

        assertNull(rig.entry("u9"))
    }

    @Test
    fun `every write that went through is announced as the viewer's own and a refusal is not`() = runTest {
        val rig = Rig(this)
        val heard = ArrayList<SocialChange>()
        backgroundScope.launch { rig.repository.changes.collect { heard += it } }
        runCurrent()

        rig.repository.setFollowing("u2", follow = true)
        rig.remote.onFollow = { _, _ -> throw ApiException(statusCode = 403, code = "blocked", serverMessage = "Нельзя") }
        try {
            rig.repository.setFollowing("u3", follow = true)
            fail("a refusal is thrown")
        } catch (_: WallException) {
        }
        runCurrent()

        assertEquals(listOf(SocialChange("u2", isOwnAction = true)), heard)
    }

    @Test
    fun `a frame re-reads a known person only when it disagrees with what is held`() = runTest {
        val rig = Rig(this)
        rig.remote.onSummary = { summaryDto(it, following = true, followedBy = false) }
        rig.repository.refreshSummary("u2")
        val held = rig.entry()!!.summary!!.relation

        rig.repository.onRemoteChange("u2", held)
        runCurrent()
        assertEquals(listOf("summary u2"), rig.remote.log)

        rig.remote.onSummary = { summaryDto(it, following = true, followedBy = true, friends = 11) }
        rig.repository.onRemoteChange("u2", held.copy(status = SocialStatus.FRIENDS, followedBy = true))
        runCurrent()

        assertEquals(listOf("summary u2", "summary u2"), rig.remote.log)
        assertEquals(11, rig.entry()!!.summary!!.counts.friends)
    }

    @Test
    fun `a frame about a stranger asks nothing and still tells open lists to read again`() = runTest {
        val rig = Rig(this)
        val heard = ArrayList<SocialChange>()
        backgroundScope.launch { rig.repository.changes.collect { heard += it } }
        runCurrent()

        rig.repository.onRemoteChange("u7", null)
        rig.repository.onRemoteChange(null, null)
        runCurrent()

        assertTrue(rig.remote.log.isEmpty())
        assertEquals(listOf(SocialChange("u7", isOwnAction = false), SocialChange(null, isOwnAction = false)), heard)
    }

    @Test
    fun `a list is asked for by its kind and a failure is sorted like a write's`() = runTest {
        val rig = Rig(this)
        rig.remote.onPeople = { _, _ ->
            SocialPeoplePageDto(users = listOf(SocialPersonDto(userId = "u5", name = "Анна Иванова")), nextOffset = 30, hasMore = true)
        }

        val page = rig.repository.people("u2", SocialListKind.FOLLOWERS, offset = 0, limit = 30)

        assertEquals(listOf("people u2 followers 0 30"), rig.remote.log)
        assertEquals("Анна Иванова", page.people.single().name)
        assertEquals(30, page.nextOffset)

        rig.remote.onPeople = { _, _ -> throw ApiException(statusCode = 404, code = "user_not_found", serverMessage = "Профиля нет.") }
        try {
            rig.repository.people("u2", SocialListKind.FRIENDS, offset = 0, limit = 30)
            fail("a refusal is thrown")
        } catch (error: WallException.Refused) {
            assertEquals("Профиля нет.", error.serverMessage)
        }
    }

    @Test
    fun `a summary read for the last viewer is not kept for the next one`() = runTest {
        val rig = Rig(this)
        val heldSummary = CompletableDeferred<SocialSummaryDto>()
        rig.remote.onSummary = { heldSummary.await() }
        val read = launch { rig.repository.refreshSummary("u2") }
        runCurrent()

        rig.tokens.signIn("viewer-b")
        runCurrent()
        heldSummary.complete(summaryDto("u2", following = true))
        read.join()

        assertNull(rig.entry())
    }
}

private fun summaryDto(
    userId: String,
    following: Boolean = false,
    followedBy: Boolean = false,
    friends: Int = 10,
    followers: Int = 20,
    canFollow: Boolean = true,
) = SocialSummaryDto(
    userId = userId,
    relation = SocialRelationDto(following = following, followedBy = followedBy),
    canFollow = canFollow,
    counts = SocialCountsDto(friends = friends, followers = followers, following = 5),
)

private fun answerDto(userId: String, following: Boolean, followedBy: Boolean = false) = FollowAnswerDto(
    userId = userId,
    relation = SocialRelationDto(following = following, followedBy = followedBy),
    changed = true,
)

private inline fun <reified T : Any> unreachable(): T = Proxy.newProxyInstance(
    T::class.java.classLoader,
    arrayOf(T::class.java),
) { _, method, _ -> throw AssertionError("unexpected call of ${method.name}") } as T

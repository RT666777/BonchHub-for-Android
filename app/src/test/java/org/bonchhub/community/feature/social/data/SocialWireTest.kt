package org.bonchhub.community.feature.social.data

import org.bonchhub.community.feature.social.domain.SocialAction
import org.bonchhub.community.feature.social.domain.SocialListKind
import org.bonchhub.community.feature.social.domain.SocialRequestDirection
import org.bonchhub.community.feature.social.domain.SocialStatus
import org.bonchhub.community.testing.wireJson
import org.bonchhub.community.testing.wirePayload
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialWireTest {
    @Test
    fun `a summary maps the relation, the counts and the permission`() {
        val summary = wirePayload(SocialSummaryDto.serializer(), "social_summary.json").toDomain()

        assertEquals("u2", summary.userId)
        assertFalse(summary.isSelf)
        assertEquals(SocialStatus.FOLLOWING, summary.relation.status)
        assertTrue(summary.relation.following)
        assertFalse(summary.relation.followedBy)
        assertTrue(summary.canFollow)
        assertNull(summary.followDenial)
        assertEquals(12, summary.counts.friends)
        assertEquals(3, summary.counts.followers)
        assertEquals(5, summary.counts.following)
    }

    @Test
    fun `a denial keeps its code and the server's sentence`() {
        val summary = wireJson.decodeFromString(
            SocialSummaryDto.serializer(),
            """{"userId":"u3","relation":{"status":"none","following":false,"followedBy":false},"canFollow":false,
               "followDenial":{"code":"blocked","message":"Вы не можете добавить этого человека."},
               "counts":{"friends":0,"followers":0,"following":0}}""",
        ).toDomain()

        assertFalse(summary.canFollow)
        assertEquals("blocked", summary.followDenial?.code)
        assertEquals("Вы не можете добавить этого человека.", summary.followDenial?.message)
    }

    @Test
    fun `a status from a newer server is derived from the two flags`() {
        fun status(word: String, following: Boolean, followedBy: Boolean) = wireJson.decodeFromString(
            SocialRelationDto.serializer(),
            """{"status":"$word","following":$following,"followedBy":$followedBy}""",
        ).toDomain().status

        assertEquals(SocialStatus.FRIENDS, status("sworn", following = true, followedBy = true))
        assertEquals(SocialStatus.FOLLOWING, status("pending", following = true, followedBy = false))
        assertEquals(SocialStatus.FOLLOWER, status("pending", following = false, followedBy = true))
        assertEquals(SocialStatus.NONE, status("pending", following = false, followedBy = false))
    }

    @Test
    fun `a relation without a status word still has one`() {
        val relation = wireJson.decodeFromString(
            SocialRelationDto.serializer(),
            """{"following":true,"followedBy":true}""",
        ).toDomain()

        assertEquals(SocialStatus.FRIENDS, relation.status)
    }

    @Test
    fun `an answer says whether anything changed and what the pair is now`() {
        val answer = wirePayload(FollowAnswerDto.serializer(), "social_follow_answer.json")

        assertTrue(answer.changed)
        assertEquals("u2", answer.userId)
        val relation = answer.relation.toDomain()
        assertEquals(SocialStatus.FRIENDS, relation.status)
        assertTrue(relation.following)
        assertTrue(relation.followedBy)
    }

    @Test
    fun `a summary with nothing but an id is a person nobody can follow yet`() {
        val summary = wireJson.decodeFromString(SocialSummaryDto.serializer(), """{"userId":"u9"}""").toDomain()

        assertEquals(SocialStatus.NONE, summary.relation.status)
        assertFalse(summary.canFollow)
        assertEquals(0, summary.counts.friends)
    }

    @Test
    fun `each of the four writes goes to its own method and path`() = runTest {
        val calls = ArrayList<String>()
        fun answer(call: String): FollowAnswerDto {
            calls += call
            return FollowAnswerDto(relation = SocialRelationDto())
        }
        val api = object : SocialApi {
            override suspend fun summary(userId: String): SocialSummaryDto = error("not here")
            override suspend fun follow(userId: String) = answer("PUT follows/$userId")
            override suspend fun unfollow(userId: String) = answer("DELETE follows/$userId")
            override suspend fun removeFollower(userId: String) = answer("DELETE followers/$userId")
            override suspend fun dismissRequest(userId: String) = answer("POST requests/$userId/dismiss")
            override suspend fun people(userId: String, kind: String, offset: Int, limit: Int): SocialPeoplePageDto {
                calls += "GET users/$userId/$kind?offset=$offset&limit=$limit"
                return SocialPeoplePageDto()
            }
            override suspend fun me(): SocialMeDto = error("not here")
            override suspend fun requests(direction: String, offset: Int, limit: Int): SocialPeoplePageDto {
                calls += "GET me/requests?direction=$direction&offset=$offset&limit=$limit"
                return SocialPeoplePageDto()
            }
            override suspend fun markRequestsSeen(): SocialMeDto = error("not here")
        }
        val remote = RetrofitSocialRemoteDataSource(api)

        SocialAction.entries.forEach { remote.perform("u2", it) }
        remote.people("u2", SocialListKind.FOLLOWING, offset = 30, limit = 30)
        remote.requests(SocialRequestDirection.OUTGOING, offset = 0, limit = 3)

        assertEquals(
            listOf(
                "PUT follows/u2",
                "DELETE follows/u2",
                "POST requests/u2/dismiss",
                "DELETE followers/u2",
                "GET users/u2/following?offset=30&limit=30",
                "GET me/requests?direction=outgoing&offset=0&limit=3",
            ),
            calls,
        )
    }

    @Test
    fun `whether a request waits is the server's word and falls back to the flags without it`() {
        fun relation(json: String) = wireJson.decodeFromString(SocialRelationDto.serializer(), json).toDomain()

        val said = relation("""{"status":"follower","following":false,"followedBy":true,"hasIncomingRequest":false}""")
        assertFalse(said.hasIncomingRequest)

        val kept = relation("""{"status":"follower","following":false,"followedBy":true,"requestDismissed":true}""")
        assertTrue(kept.requestDismissed)
        assertFalse(kept.hasIncomingRequest)

        assertTrue(relation("""{"following":false,"followedBy":true}""").hasIncomingRequest)
        assertFalse(relation("""{"following":true,"followedBy":true}""").hasIncomingRequest)
        assertTrue(relation("""{"following":true,"followedBy":true}""").isFriend)
    }

    @Test
    fun `a page of people keeps the pair, the mark of a new request and the moment`() {
        val page = wirePayload(SocialPeoplePageDto.serializer(), "social_people_page.json").toDomain()

        assertEquals(30, page.nextOffset)
        assertTrue(page.hasMore)
        assertEquals(listOf("u5", "u6", "me"), page.people.map { it.userId })

        val anna = page.people[0]
        assertEquals("Анна Иванова", anna.name)
        assertEquals("Анна", anna.firstName)
        assertEquals("anna", anna.username)
        assertTrue(anna.isNew)
        assertTrue(anna.relation!!.hasIncomingRequest)
        assertEquals(java.time.Instant.parse("2026-10-27T09:00:00Z"), anna.since)

        val nameless = page.people[1]
        assertEquals("Студент", nameless.name)
        assertNull(nameless.username)
        assertNull(nameless.avatarUrl)
        assertNull(nameless.since)
        assertNull(nameless.relation)

        assertTrue(page.people[2].isSelf)
    }

    @Test
    fun `a page that says there is more without saying where from has no more`() {
        val page = wireJson.decodeFromString(
            SocialPeoplePageDto.serializer(),
            """{"users":[{"userId":"u5"},{"userId":""}],"hasMore":true}""",
        ).toDomain()

        assertFalse(page.hasMore)
        assertEquals(listOf("u5"), page.people.map { it.userId })
    }

    @Test
    fun `one's own counts are read, and a frame carries the same shape with the peer`() {
        val me = wireJson.decodeFromString(
            SocialMeDto.serializer(),
            """{"friends":12,"followers":3,"following":5,"incomingRequests":2,"unseenRequests":1}""",
        ).toDomain()
        assertEquals(12, me.friends)
        assertEquals(2, me.incomingRequests)
        assertEquals(1, me.unseenRequests)

        val frame = wireJson.decodeFromString(
            SocialFrameDto.serializer(),
            """{"type":"social_changed","peerUserId":"u2",
               "relation":{"status":"friends","following":true,"followedBy":true,"isFriend":true},
               "counts":{"friends":13,"followers":2,"following":5,"incomingRequests":1,"unseenRequests":0}}""",
        )
        assertEquals("social_changed", frame.type)
        assertEquals("u2", frame.peerUserId)
        assertTrue(frame.relation!!.toDomain().isFriend)
        assertEquals(13, frame.counts!!.toDomain().friends)

        assertEquals(0, SocialMeDto(unseenRequests = -1).toDomain().unseenRequests)
    }

    @Test
    fun `the demo's seed is iOS's fold over the id's characters`() {
        assertEquals(3676, demoSocialSeed("u1"))
        assertEquals(0, demoSocialSeed(""))
        assertTrue(demoSocialSeed("a-very-long-user-identifier-from-the-catalogue") in 0..0xFFFF)
    }
}

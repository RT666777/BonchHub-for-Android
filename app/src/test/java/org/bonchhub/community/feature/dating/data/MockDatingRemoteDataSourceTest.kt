package org.bonchhub.community.feature.dating.data

import org.bonchhub.community.core.mock.MockUniversity
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.feature.dating.domain.DatingFilters
import org.bonchhub.community.feature.dating.domain.DatingLikeResult
import org.bonchhub.community.feature.dating.domain.DatingLikeTarget
import org.bonchhub.community.feature.dating.domain.DatingMode
import org.bonchhub.community.feature.dating.domain.DatingPhoto
import org.bonchhub.community.feature.dating.domain.DatingProfileDraft
import org.bonchhub.community.feature.dating.domain.DatingProfileStatus
import org.bonchhub.community.feature.dating.domain.DatingPromptAnswer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime

class MockDatingRemoteDataSourceTest {
    private val now = ZonedDateTime.of(2026, 11, 15, 14, 0, 0, 0, UniversityZone).toInstant()
    private val clock = object : AppClock {
        override fun instant(): Instant = now
    }
    private val peers = listOf(
        DatingDemoPeer("student-1", "Владислав"),
        DatingDemoPeer("student-2", "Роман"),
        DatingDemoPeer("student-3", "Валерия"),
        DatingDemoPeer("student-4", "Полина"),
        DatingDemoPeer("student-5", "Ольга"),
    )
    private val viewer = DatingDemoViewer(
        userId = "student-demo",
        firstName = "Саша",
        academic = null,
        isVerifiedStudent = true,
        groupId = "ИКПИ-31",
    )

    private fun server(dailyLimit: Int = 30, pageSize: Int = 50) =
        DatingDemoServer(viewer, datingDemoSeeds(peers), clock, dailyLimit = dailyLimit, pageSize = pageSize)

    private val draft = DatingProfileDraft(
        modes = listOf(DatingMode.FRIENDSHIP, DatingMode.STUDY),
        birthDate = LocalDate.of(2005, 3, 10),
        photos = listOf(DatingPhoto("own-1", "file:///1.jpg"), DatingPhoto("own-2", "file:///2.jpg")),
        answers = listOf(DatingPromptAnswer("spb_place", "Новая Голландия"), DatingPromptAnswer("song", "Кино")),
    )

    private fun signedUp(dailyLimit: Int = 30, pageSize: Int = 50) =
        server(dailyLimit, pageSize).also { it.save(draft) }

    private fun DatingDemoServer.deckIds(filters: DatingFilters = DatingFilters()) =
        deck(filters, cursor = null).profiles.map { it.id }

    private inline fun <reified T : Throwable> failure(block: () -> Unit): T {
        try {
            block()
        } catch (error: Throwable) {
            if (error is T) return error
            throw AssertionError("expected ${T::class.simpleName}, got $error", error)
        }
        fail("expected ${T::class.simpleName}")
        error("unreachable")
    }

    @Test
    fun `the demo starts with no profile, so the wizard is reachable, and the deck asks for one`() {
        val server = server()
        assertNull(server.me())
        failure<DatingException.ProfileRequired> { server.deck(DatingFilters(), null) }
        failure<DatingException.ProfileRequired> { server.incomingLikes() }
    }

    @Test
    fun `a saved profile is the viewer's, normalised and active`() {
        val own = server().save(draft.copy(about = "  привет  "))
        assertEquals("student-demo", own.userId)
        assertEquals("Саша", own.firstName)
        assertEquals("привет", own.content.about)
        assertTrue(own.isVerifiedStudent)
    }

    @Test
    fun `a profile under eighteen is refused as the server refuses it`() {
        val error = failure<DatingException.Refused> { server().save(draft.copy(birthDate = LocalDate.of(2010, 1, 1))) }
        assertEquals("too_young", error.code)
    }

    @Test
    fun `someone who already liked me matches at once`() {
        val server = signedUp()
        val daniil = peers[0].userId
        assertTrue(daniil in server.deckIds())

        val result = server.like(daniil, DatingLikeTarget.Photo("$daniil-0"), "  Привет!  ", null)

        val match = (result as DatingLikeResult.Matched).match
        assertTrue(match.startedByMe)
        assertEquals(daniil, match.peerUserId)
        assertEquals("Владислав", match.profile.firstName)
        assertEquals("Привет!", match.comment)
        assertEquals(29, result.quota.remaining)
        assertEquals(listOf(daniil), server.matches().map { it.peerUserId })
        assertFalse(daniil in server.deckIds())
    }

    @Test
    fun `the prepared likes wait in the likes, on my photos and answers, newest first`() {
        val likes = signedUp().incomingLikes().likes

        assertEquals(listOf(peers[2], peers[3], peers[1], peers[4]).map { it.userId }, likes.map { it.profile.id })
        assertEquals(DatingLikeTarget.Photo("own-1"), likes[0].target)
        assertEquals(DatingLikeTarget.Prompt("spb_place"), likes[1].target)
        assertEquals(DatingLikeTarget.Prompt("song"), likes[2].target)
        assertEquals(DatingLikeTarget.Photo("own-2"), likes[3].target)
        assertEquals("Какой классный свет на фото! Это где?", likes[0].comment)
        assertEquals(now.minusSeconds(2 * 3600), likes[0].createdAt)
        assertTrue(likes.all { it.isNew })
        assertTrue(likes.none { it.profile.id in signedUp().deckIds() })
    }

    @Test
    fun `the allowance goes down with each like and refuses at zero, answering a like does not spend it`() {
        val server = signedUp(dailyLimit = 2)

        val first = server.like("dating-demo-vika", DatingLikeTarget.Photo("dating-demo-vika-0"), null, null)
        val second = server.like("dating-demo-maksim", DatingLikeTarget.Photo("dating-demo-maksim-0"), null, null)
        assertEquals(1, first.quota.remaining)
        assertEquals(0, second.quota.remaining)
        assertTrue(server.like("dating-demo-vika", DatingLikeTarget.Photo("dating-demo-vika-0"), null, null) is DatingLikeResult.Sent)

        val refused = failure<DatingException.QuotaExhausted> {
            server.like("dating-demo-sasha", DatingLikeTarget.Photo("dating-demo-sasha-0"), null, null)
        }
        assertEquals(ZonedDateTime.of(2026, 11, 16, 0, 0, 0, 0, UniversityZone).toInstant(), refused.resetsAt)

        val sofia = peers[3].userId
        val answer = server.like(sofia, DatingLikeTarget.Photo("$sofia-0"), null, null) as DatingLikeResult.Matched
        assertFalse(answer.match.startedByMe)
        assertEquals(DatingLikeTarget.Prompt("spb_place"), answer.match.target)
        assertEquals(0, answer.quota.remaining)
    }

    @Test
    fun `a sent like is listed, and withdrawn it does not bring the person back`() {
        val server = signedUp()
        server.like("dating-demo-vika", DatingLikeTarget.Prompt("together"), "Я в команде!", DatingMode.STUDY)

        val sent = server.sentLikes().single()
        assertEquals("dating-demo-vika", sent.id)
        assertEquals(DatingMode.STUDY, sent.mode)

        server.withdrawLike("dating-demo-vika")
        assertTrue(server.sentLikes().isEmpty())
        assertEquals(29, server.quota().remaining)
        assertFalse("dating-demo-vika" in server.deckIds())
    }

    @Test
    fun `a skipped profile leaves the deck and «Вернуть» brings it back`() {
        val server = signedUp()

        server.skip("dating-demo-vika")
        assertFalse("dating-demo-vika" in server.deckIds())
        assertTrue(server.deck(DatingFilters(), null).hasSkipped)

        server.undoSkip("dating-demo-vika")
        assertTrue("dating-demo-vika" in server.deckIds())
        assertFalse(server.deck(DatingFilters(), null).hasSkipped)
    }

    @Test
    fun `showing the skipped again returns all of them`() {
        val server = signedUp()
        server.skip("dating-demo-vika")
        server.skip("dating-demo-egor")

        server.resetSkipped()

        assertTrue(server.deckIds().containsAll(listOf("dating-demo-vika", "dating-demo-egor")))
    }

    @Test
    fun `a declined like leaves the likes and the deck, but liking the person later is still a match`() {
        val server = signedUp()
        val igor = peers[1].userId

        server.dismissLike("like-$igor")
        assertFalse(igor in server.incomingLikes().likes.map { it.profile.id })
        assertFalse(igor in server.deckIds())

        server.resetSkipped()
        assertTrue(server.like(igor, DatingLikeTarget.Photo("$igor-0"), null, null) is DatingLikeResult.Matched)
    }

    @Test
    fun `a blocked person leaves the deck, the likes and the matches, and returns to the deck when unblocked`() {
        val server = signedUp()
        val maria = peers[2].userId
        val daniil = peers[0].userId
        server.like(daniil, DatingLikeTarget.Photo("$daniil-0"), null, null)

        server.block(maria)
        server.block(daniil)
        server.block("dating-demo-vika")

        assertFalse(maria in server.incomingLikes().likes.map { it.profile.id })
        assertTrue(server.matches().isEmpty())
        assertFalse("dating-demo-vika" in server.deckIds())
        assertEquals(setOf(maria, daniil, "dating-demo-vika"), server.blocked().map { it.id }.toSet())
        failure<DatingException.NotFound> { server.like("dating-demo-vika", DatingLikeTarget.Photo("dating-demo-vika-0"), null, null) }

        server.unblock("dating-demo-vika")
        assertTrue("dating-demo-vika" in server.deckIds())
    }

    @Test
    fun `the deck pages by cursor without repeating anyone`() {
        val server = signedUp(pageSize = 3)
        val seen = mutableListOf<String>()
        var cursor: String? = null
        do {
            val page = server.deck(DatingFilters(), cursor)
            seen += page.profiles.map { it.id }
            cursor = page.nextCursor
        } while (cursor != null)

        assertEquals(signedUp(pageSize = 100).deckIds(), seen)
        assertEquals(seen.toSet().size, seen.size)
        assertTrue(seen.size > 3)
    }

    @Test
    fun `a paused profile stays paused until resumed, and the demo can delete it`() {
        val server = signedUp()
        assertEquals(DatingProfileStatus.Paused, server.setPaused(true).status)
        assertEquals(DatingProfileStatus.Active, server.setPaused(false).status)

        server.deleteProfile()
        assertNull(server.me())
        failure<DatingException.ProfileRequired> { server.setPaused(true) }
    }

    @Test
    fun `the matchable seeds are the demo messenger's people, picked by the messenger's own rule`() {
        val catalog = MockUniversity(
            faculties = emptyList(),
            campusAddress = "",
            rooms = emptyList(),
            subjects = emptyList(),
            students = listOf("Саша Невский", "Владислав Кириллов", "Роман Кудрявцев", "Валерия Титова",
                "Полина Астахова", "Ольга Веретенникова", "Игорь Наумов", "Марк Ефремов"),
            demoStudent = "Саша Невский",
        )

        val messengerPeers = messengerPeersOf(catalog)

        val expected = catalog.students.filter { it != catalog.demoStudent }.sortedBy { catalog.studentIdOf(it) }.take(5)
        assertEquals(expected.map { catalog.studentIdOf(it) }, messengerPeers.map { it.userId })
        assertEquals(expected.map { it.substringBefore(' ') }, messengerPeers.map { it.firstName })
        val seedIds = datingDemoSeeds(messengerPeers).take(5).map { it.profile.id }.toSet()
        assertEquals(messengerPeers.map { it.userId }.toSet(), seedIds)
    }

    @Test
    fun `every seed's photos are drawn addresses, the main one with the initial and the rest with an emoji`() {
        for (seed in datingDemoSeeds(peers)) {
            val arts = seed.profile.photos.map { parseDatingDemoArt(it.url)!! }
            assertEquals(seed.profile.firstName.take(1), arts.first().initial)
            assertNull(arts.first().emoji)
            assertTrue(arts.drop(1).all { it.emoji != null && it.initial == null && it.hue in 0..359 })
        }
    }

    @Test
    fun `a drawn address reads back what it was made of and nothing else is one`() {
        val art = parseDatingDemoArt(datingDemoArtUrl("seed-1", 397, emoji = "☕️"))!!
        assertEquals(DatingDemoArt(key = "seed-1", hue = 37, initial = null, emoji = "☕️"), art)
        assertEquals("М", parseDatingDemoArt(datingDemoArtUrl("seed-0", 330, initial = "М"))!!.initial)
        assertTrue(datingDemoArtUrl("seed-0", 330, initial = "М").startsWith("$DATING_DEMO_SCHEME://art/seed-0?h=330&t=%D0%9C"))
        assertNull(parseDatingDemoArt("https://api.example/dating/photos/17/preview"))
        assertNull(parseDatingDemoArt("file:///data/cache/dating_demo/1.jpg"))
    }
}

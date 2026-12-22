package org.bonchhub.community.feature.feed.data

import org.bonchhub.community.core.mock.MockFaculty
import org.bonchhub.community.core.mock.MockGroup
import org.bonchhub.community.core.mock.MockUniversity
import org.bonchhub.community.feature.feed.domain.FeedReplyPolicy
import org.bonchhub.community.feature.feed.domain.FeedReplyPreviewReason
import org.bonchhub.community.feature.feed.domain.FeedReplySort
import org.bonchhub.community.feature.wall.data.WallReactionDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MockFeedRulesTest {
    @Test
    fun `a plus, a short cheer and a row of emoji say nothing`() {
        assertFalse(isSubstantial("+"))
        assertFalse(isSubstantial("жду!"))
        assertFalse(isSubstantial("🔥🔥🔥"))
        assertFalse(isSubstantial("  "))
        assertFalse(isSubstantial("ок"))
    }

    @Test
    fun `a question, two words or a long word do`() {
        assertTrue(isSubstantial("где?"))
        assertTrue(isSubstantial("Где это"))
        assertTrue(isSubstantial("Достопримечательность"))
        assertTrue(isSubstantial("  Видел на вахте, спроси там  "))
    }

    @Test
    fun `no trials is no share, and a share is below what was seen`() {
        assertEquals(0.0, wilsonLower(0, 0), 0.0)
        assertEquals(0.0, wilsonLower(5, 0), 0.0)
        assertEquals(0.0, wilsonLower(0, 10), 1e-9)
        assertEquals(0.1272, wilsonLower(3, 10), 0.001)
        assertTrue(wilsonLower(3, 10) < 0.3)
    }

    @Test
    fun `more successes than trials count as all of them`() {
        assertEquals(wilsonLower(3, 3), wilsonLower(5, 3), 1e-12)
    }

    private fun reply(
        id: Long,
        author: String,
        body: String = "Хороший вопрос про это",
        reactors: Int = 0,
        under: List<String> = emptyList(),
    ) = PreviewReply(id, author, body, reactors, under)

    private fun picks(
        vararg roots: PreviewReply,
        viewer: String? = "me",
        postAuthor: String = "author",
        views: Int = 100,
        postReactors: Int = 10,
        followed: Set<String> = emptySet(),
    ) = previewOptions(viewer, postAuthor, views, postReactors, followed, roots.toList())

    @Test
    fun `the post's author answering a question under a reply makes it answered`() {
        val pick = picks(reply(1, "asker", "А когда следующий набор?", under = listOf("author"))).single()

        assertEquals(FeedReplyPreviewReason.ANSWERED, pick.reason)
    }

    @Test
    fun `an answer needs a question, and is not the author's own reply`() {
        assertTrue(picks(reply(1, "asker", "Спасибо за пост", under = listOf("author"))).isEmpty())
        assertEquals(
            FeedReplyPreviewReason.AUTHOR,
            picks(reply(1, "author", "А когда следующий набор?", under = listOf("author"))).single().reason,
        )
    }

    @Test
    fun `somebody the viewer follows, or the author themselves, earn a place with no reactions`() {
        assertEquals(
            FeedReplyPreviewReason.FOLLOWING,
            picks(reply(1, "friend"), followed = setOf("friend")).single().reason,
        )
        assertEquals(FeedReplyPreviewReason.AUTHOR, picks(reply(1, "author")).single().reason)
    }

    @Test
    fun `popular wants three reactions, a quarter of the post's, and a share or a discussion`() {
        val popular = reply(1, "x", reactors = 3)
        assertEquals(FeedReplyPreviewReason.POPULAR, picks(popular, views = 10, postReactors = 12).single().reason)
        assertTrue(picks(reply(1, "x", reactors = 2), views = 2, postReactors = 2).isEmpty())
        assertTrue(picks(popular, views = 10, postReactors = 40).isEmpty())
        assertTrue(picks(popular, views = 300, postReactors = 12).isEmpty())
        val talked = reply(1, "x", reactors = 3, under = listOf("a", "b", "c"))
        assertEquals(FeedReplyPreviewReason.POPULAR, picks(talked, views = 300, postReactors = 12).single().reason)
    }

    @Test
    fun `the viewer's own reply and an empty one are never previewed`() {
        assertTrue(picks(reply(1, "me", "Мой ответ про это"), followed = setOf("me")).isEmpty())
        assertTrue(picks(reply(1, "author", "+")).isEmpty())
    }

    @Test
    fun `seniority of the reason beats the score, then the score, then the lower id`() {
        val popular = reply(1, "p", reactors = 9)
        val following = reply(2, "f")
        val answered = reply(3, "a", "А как это сделать?", under = listOf("author"))
        val author = reply(4, "author")

        assertEquals(
            listOf(3L, 2L, 4L, 1L),
            picks(popular, following, answered, author, followed = setOf("f"), views = 20, postReactors = 20).map { it.replyId },
        )

        val low = reply(5, "author", reactors = 1)
        val high = reply(6, "author", reactors = 8)
        val tied = reply(7, "author", reactors = 8)
        assertEquals(listOf(6L, 7L, 5L), picks(low, high, tied, views = 50).map { it.replyId })
    }

    private fun postWith(id: Long, reason: String?) = FeedPostDto(
        id = id,
        author = FeedAuthorDto("u"),
        topReply = reason?.let { FeedReplyDto(id = id * 10, author = FeedAuthorDto("v"), reason = it, childCount = 1) },
    )

    private fun shown(vararg reasons: String?) =
        spacingPreviews(reasons.mapIndexed { index, reason -> postWith(index + 1L, reason) }).map { it.topReply?.reason }

    @Test
    fun `an impersonal preview needs three posts without one before it`() {
        assertEquals(listOf("popular", null, null, null, "author"), shown("popular", "popular", "author", "popular", "author"))
        assertEquals("author", shown("author").single())
        assertEquals(listOf("popular", null, null), shown("popular", "popular", "author"))
    }

    @Test
    fun `a personal preview goes anywhere and still counts as a preview`() {
        assertEquals(
            listOf("popular", "answered", "following", null),
            shown("popular", "answered", "following", "author"),
        )
        assertEquals(listOf("popular", "friend"), shown("popular", "friend"))
    }

    @Test
    fun `signed out nothing is allowed and the reason is to sign in`() {
        val capabilities = preparedCapabilities(null, "a", FeedReplyPolicy.EVERYONE, follows = false)

        assertFalse(capabilities.canReply)
        assertFalse(capabilities.canReact)
        assertEquals("sign_in", capabilities.replyDenial?.code)
        assertEquals("Войдите в профиль, чтобы отвечать.", capabilities.replyDenial?.message)
    }

    @Test
    fun `everyone's policy lets anyone signed in reply`() {
        val capabilities = preparedCapabilities("me", "a", FeedReplyPolicy.EVERYONE, follows = false)

        assertTrue(capabilities.canReply)
        assertNull(capabilities.replyDenial)
        assertTrue(capabilities.canReact)
        assertFalse(capabilities.canDelete)
        assertFalse(capabilities.isMine)
    }

    @Test
    fun `a followers-only post is answered by followers, with the server's sentence for the rest`() {
        val stranger = preparedCapabilities("me", "a", FeedReplyPolicy.FOLLOWERS, follows = false)
        assertFalse(stranger.canReply)
        assertEquals("followers_only", stranger.replyDenial?.code)
        assertEquals("Отвечать могут только подписчики автора.", stranger.replyDenial?.message)

        val follower = preparedCapabilities("me", "a", FeedReplyPolicy.FOLLOWERS, follows = true)
        assertTrue(follower.canReply)
        assertTrue(follower.followsAuthor)
    }

    @Test
    fun `a post with replies off says so to everyone but its author`() {
        val other = preparedCapabilities("me", "a", FeedReplyPolicy.NOBODY, follows = true)
        assertFalse(other.canReply)
        assertEquals("replies_off", other.replyDenial?.code)
        assertEquals("Автор выключил ответы.", other.replyDenial?.message)

        val author = preparedCapabilities("a", "a", FeedReplyPolicy.NOBODY, follows = false)
        assertTrue(author.canReply)
        assertTrue(author.isMine)
        assertTrue(author.canDelete)
        assertFalse(author.followsAuthor)
    }

    private data class Root(val id: Long, val reactions: Int)

    private val roots = listOf(Root(1, 2), Root(2, 9), Root(3, 2), Root(4, 0))

    @Test
    fun `top replies are by reactions, the earlier one first on a tie, and recent ones newest first`() {
        assertEquals(listOf(2L, 1L, 3L, 4L), sortedRoots(roots, FeedReplySort.TOP, { it.id }, { it.reactions }).map { it.id })
        assertEquals(listOf(4L, 3L, 2L, 1L), sortedRoots(roots, FeedReplySort.RECENT, { it.id }, { it.reactions }).map { it.id })
    }

    @Test
    fun `a page by offset says where the next one starts, and nowhere when it was the last`() {
        val ids = (1L..7L).toList()

        assertEquals(listOf(1L, 2L, 3L) to 3, pageByOffset(ids, 0, 3))
        assertEquals(listOf(4L, 5L, 6L) to 6, pageByOffset(ids, 3, 3))
        assertEquals(listOf(7L) to null, pageByOffset(ids, 6, 3))
        assertEquals(emptyList<Long>() to null, pageByOffset(ids, 9, 3))
        assertEquals(ids to null, pageByOffset(ids, 0, 30))
    }

    @Test
    fun `a new reply with no target is a root, and one to a root goes under it with nobody to address`() {
        val threads = mapOf(10L to listOf(11L, 12L), 20L to emptyList())

        assertEquals(ReplyPlacement.NewRoot, placeReply(null, threads))
        assertEquals(ReplyPlacement.InThread(rootId = 20, replyToId = null), placeReply(20, threads))
    }

    @Test
    fun `a reply to a reply goes to the end of its root's branch and names who it answers`() {
        val threads = mapOf(10L to listOf(11L, 12L), 20L to listOf(21L))

        assertEquals(ReplyPlacement.InThread(rootId = 10, replyToId = 12), placeReply(12, threads))
        assertEquals(ReplyPlacement.InThread(rootId = 20, replyToId = 21), placeReply(21, threads))
    }

    @Test
    fun `a target that is not in the post is missing`() {
        assertEquals(ReplyPlacement.TargetMissing, placeReply(99, mapOf(10L to listOf(11L))))
    }

    @Test
    fun `one reaction per person, a new choice replaces it, and the version moves only on a change`() {
        val book = MockReactionBook(listOf("👍" to 2), initialVersion = 1)

        assertTrue(book.react("me", "🔥"))
        assertEquals(2L, book.version)
        assertFalse(book.react("me", "🔥"))
        assertEquals(2L, book.version)

        assertTrue(book.react("me", "👍"))
        assertEquals(3L, book.version)
        assertEquals(listOf(WallReactionDto("👍", 3)), book.counts())
        assertEquals("👍", book.mineOf("me"))

        assertTrue(book.react("me", null))
        assertEquals(listOf(WallReactionDto("👍", 2)), book.counts())
        assertNull(book.mineOf("me"))
        assertFalse(book.react("me", null))
    }

    @Test
    fun `reactions come by count, then in the order they first appeared, in the server's form`() {
        val book = MockReactionBook(listOf("❤️" to 5, "🔥" to 5, "🙏" to 7))

        assertEquals(listOf("🙏", "❤", "🔥"), book.counts().map { it.emoji })
        assertEquals(17, book.total)
    }

    @Test
    fun `only the closed set may be chosen, with or without the variation selector`() {
        assertTrue(isKnownReaction("🔥"))
        assertTrue(isKnownReaction("❤"))
        assertTrue(isKnownReaction("❤️"))
        assertFalse(isKnownReaction("🦄"))
        assertFalse(isKnownReaction(""))
    }

    private fun university(groups: List<List<String>>, students: Int, demo: String = "Демо Студент") = MockUniversity(
        faculties = groups.mapIndexed { index, names ->
            MockFaculty("Факультет $index", names.map { MockGroup("g-$it", it) })
        },
        campusAddress = "",
        rooms = emptyList(),
        subjects = emptyList(),
        students = listOf(demo) + (1..students).map { "Студент$it Фамилия$it" },
        demoStudent = demo,
        reviewTexts = listOf("Хорошо"),
        statusLines = listOf("На паре"),
    )

    @Test
    fun `the five slots are five different students, none of them the demo's own`() {
        val people = mockFeedPeople(university(listOf(listOf("ИКБ-31")), students = 8))
        val slots = listOf(MockFeedSlot.ALEXEY, MockFeedSlot.MARIA, MockFeedSlot.DANIIL, MockFeedSlot.IGOR, MockFeedSlot.SOFIA)
            .map { people.of(it).userId }

        assertEquals(5, slots.toSet().size)
        assertFalse(people.you.userId in slots)
    }

    @Test
    fun `classmates fill the first three slots when there are enough of them`() {
        val catalog = university(listOf(listOf("ИКБ-31", "ИКТ-22", "РТ-21"), listOf("ИСТ-11", "ИСТ-12")), students = 40)
        val people = mockFeedPeople(catalog)
        val group = catalog.studentAcademicValues(catalog.demoStudent)["group"]
        val classmates = catalog.students.filter { it != catalog.demoStudent && catalog.studentAcademicValues(it)["group"] == group }
        check(classmates.size >= 3) { "the fixture must have classmates" }

        listOf(MockFeedSlot.ALEXEY, MockFeedSlot.MARIA, MockFeedSlot.DANIIL).forEach {
            assertEquals(group, people.of(it).academicGroup)
        }
    }

    @Test
    fun `a catalogue too small for five repeats a person instead of leaving a slot empty`() {
        val people = mockFeedPeople(university(listOf(listOf("ИКБ-31")), students = 2))

        assertNotNull(people.of(MockFeedSlot.SOFIA))
        assertNotNull(people.of(MockFeedSlot.IGOR))
    }

    @Test
    fun `the communities are official, ungrouped and have no profile to open`() {
        val council = mockFeedPeople(university(listOf(listOf("ИКБ-31")), students = 8)).of(MockFeedSlot.COUNCIL)

        assertEquals("feed-council", council.userId)
        assertEquals("Студсовет", council.name)
        assertTrue(council.isOfficial)
        assertNull(council.shownGroup)
        assertFalse(council.profileVisible)
        assertEquals("studsovet", council.author().username)
    }

    @Test
    fun `the demo starts out following the two communities and one classmate`() {
        val people = mockFeedPeople(university(listOf(listOf("ИКБ-31")), students = 8))

        assertEquals(
            setOf("feed-council", "feed-itclub", people.of(MockFeedSlot.MARIA).userId),
            people.initiallyFollowed,
        )
    }

    @Test
    fun `a reply's author is only a name, a handle and a picture`() {
        val author = mockFeedPeople(university(listOf(listOf("ИКБ-31")), students = 8)).of(MockFeedSlot.COUNCIL).replyAuthor()

        assertNull(author.group)
        assertNull(author.isOfficial)
        assertNull(author.profileVisible)
    }

    @Test
    fun `the seeds are six posts whose ids grow with how new they are`() {
        val seeds = mockFeedSeeds("ivan")

        assertEquals(6, seeds.size)
        assertEquals(seeds.map { it.id }.sortedDescending(), seeds.map { it.id })
        assertEquals(seeds.map { it.minutesAgo!! }.sorted(), seeds.map { it.minutesAgo!! })
        assertEquals(seeds.size, seeds.map { it.id }.toSet().size)
    }

    @Test
    fun `reply ids are unique across the whole feed and every addressee is in the same post`() {
        val seeds = mockFeedSeeds("ivan")
        fun flat(reply: SeedReply): List<SeedReply> = listOf(reply) + reply.children.flatMap(::flat)
        val all = seeds.flatMap { it.replies.flatMap(::flat) }

        assertEquals(all.size, all.map { it.id }.toSet().size)
        seeds.forEach { post ->
            val ids = post.replies.flatMap(::flat).map { it.id }.toSet()
            post.replies.flatMap(::flat).mapNotNull { it.replyTo }.forEach { assertTrue("$it in post ${post.id}", it in ids) }
        }
    }

    @Test
    fun `the mention in the umbrella post names the alexey slot, or is left out with its sentence`() {
        fun umbrella(handle: String?) = mockFeedSeeds(handle).single { it.body.startsWith("Кто нашёл") }.body

        assertTrue(umbrella("ivan").contains("@ivan, ты вроде последним выходил"))
        assertEquals("Кто нашёл чёрный зонт после матана? Оставил на подоконнике у окна.", umbrella(null))
    }

    @Test
    fun `the incoming posts carry no time or id of their own, they are made when they arrive`() {
        val incoming = mockFeedIncoming()

        assertEquals(2, incoming.size)
        assertTrue(incoming.all { it.minutesAgo == null && it.id == 0L })
    }

    @Test
    fun `the poll in the seeds closes in three days and the lessons are the four iOS has`() {
        val poll = mockFeedSeeds(null).mapNotNull { it.poll }.single()

        assertEquals(3 * 24 * 60L, poll.closesInMinutes)
        assertEquals(listOf(33, 21, 9), poll.options.map { it.second })
        assertEquals(4, MockFeedLessons.size)
        assertEquals("Физика", MockFeedLessons[2].subject)
    }
}

package org.bonchhub.community.feature.social.ui

import org.bonchhub.community.core.ui.LoadError
import org.bonchhub.community.feature.social.domain.SocialPeoplePage
import org.bonchhub.community.feature.social.domain.SocialPerson
import org.bonchhub.community.feature.social.domain.SocialRelation
import org.bonchhub.community.feature.social.domain.SocialStatus
import org.bonchhub.community.feature.wall.domain.WallException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class SocialPeopleListTest {
    private class Server(var total: Int) {
        val asked = ArrayList<Pair<Int, Int>>()
        var failing: Exception? = null
        var hold: CompletableDeferred<Unit>? = null

        suspend fun fetch(offset: Int, limit: Int): SocialPeoplePage {
            asked += offset to limit
            hold?.await()
            failing?.let { throw it }
            val end = minOf(total, offset + limit)
            return SocialPeoplePage(
                people = (offset until end).map { SocialPerson(userId = "u$it", name = "Человек $it") },
                nextOffset = end.takeIf { it < total },
                hasMore = end < total,
            )
        }
    }

    private fun TestScope.list(server: Server) = SocialPeopleList(backgroundScope, server::fetch)

    private fun ids(list: SocialPeopleList) = list.state.value.people.map { it.userId }

    @Test
    fun `the first read shows a page and says there is more`() = runTest {
        val server = Server(total = 70)
        val list = list(server)
        assertEquals(PeoplePhase.IDLE, list.state.value.phase)

        list.loadIfNeeded()
        assertEquals(PeoplePhase.LOADING, list.state.value.phase)
        runCurrent()

        assertEquals(PeoplePhase.LOADED, list.state.value.phase)
        assertEquals(30, ids(list).size)
        assertTrue(list.state.value.hasMore)
        assertEquals(listOf(0 to 30), server.asked)

        list.loadIfNeeded()
        runCurrent()
        assertEquals(1, server.asked.size)
    }

    @Test
    fun `pages follow one another and the last one ends the list`() = runTest {
        val server = Server(total = 70)
        val list = list(server)
        list.reload()
        runCurrent()

        list.loadMore()
        list.loadMore()
        runCurrent()
        list.loadMore()
        runCurrent()
        list.loadMore()
        runCurrent()

        assertEquals(70, ids(list).size)
        assertFalse(list.state.value.hasMore)
        assertEquals(listOf(0 to 30, 30 to 30, 60 to 30), server.asked)
    }

    @Test
    fun `a re-read keeps the depth the list was paged to and shows no loading state`() = runTest {
        val server = Server(total = 70)
        val list = list(server)
        list.reload()
        runCurrent()
        list.loadMore()
        runCurrent()
        server.total = 69

        list.reload()
        assertEquals(PeoplePhase.LOADED, list.state.value.phase)
        assertEquals(60, ids(list).size)
        runCurrent()

        assertEquals(0 to 60, server.asked.last())
        assertEquals(60, ids(list).size)
        assertTrue(list.state.value.hasMore)
    }

    @Test
    fun `a search reads the list to its end in the server's largest pages`() = runTest {
        val server = Server(total = 260)
        val list = list(server)
        list.reload()
        runCurrent()

        list.loadAll()
        runCurrent()

        assertEquals(260, ids(list).size)
        assertEquals(listOf(0 to 30, 30 to 100, 130 to 100, 230 to 100), server.asked)
    }

    @Test
    fun `a search stops asking at its cap`() = runTest {
        val server = Server(total = 2_000)
        val list = list(server)
        list.reload()
        runCurrent()

        list.loadAll(cap = 200)
        runCurrent()

        assertEquals(230, ids(list).size)
        assertTrue(list.state.value.hasMore)
    }

    @Test
    fun `a first read that failed is a failure with its reason, and can be asked again`() = runTest {
        val server = Server(total = 5).apply { failing = WallException.Unavailable(IOException("offline")) }
        val list = list(server)

        list.loadIfNeeded()
        runCurrent()

        assertEquals(PeoplePhase.FAILED, list.state.value.phase)
        assertEquals(LoadError.NETWORK, list.state.value.error)

        server.failing = null
        list.loadIfNeeded()
        runCurrent()

        assertEquals(PeoplePhase.LOADED, list.state.value.phase)
        assertNull(list.state.value.error)
        assertEquals(5, ids(list).size)
    }

    @Test
    fun `a re-read that failed leaves the rows on screen and says nothing`() = runTest {
        val server = Server(total = 5)
        val list = list(server)
        list.reload()
        runCurrent()
        server.failing = IOException("offline")

        list.reload()
        runCurrent()

        assertEquals(PeoplePhase.LOADED, list.state.value.phase)
        assertEquals(5, ids(list).size)
        assertNull(list.state.value.error)
    }

    @Test
    fun `a page that did not come is asked for again the next time the end is near`() = runTest {
        val server = Server(total = 40)
        val list = list(server)
        list.reload()
        runCurrent()
        server.failing = IOException("offline")

        list.loadMore()
        runCurrent()
        assertEquals(30, ids(list).size)
        assertTrue(list.state.value.hasMore)

        server.failing = null
        list.loadMore()
        runCurrent()
        assertEquals(40, ids(list).size)
    }

    @Test
    fun `a page asked for before a re-read does not land on the re-read list`() = runTest {
        val server = Server(total = 70)
        val list = list(server)
        list.reload()
        runCurrent()
        val held = CompletableDeferred<Unit>()
        server.hold = held
        list.loadMore()
        runCurrent()

        server.hold = null
        server.total = 3
        list.reload()
        runCurrent()
        held.complete(Unit)
        runCurrent()

        assertEquals(listOf("u0", "u1", "u2"), ids(list))
        assertFalse(list.state.value.hasMore)
    }

    @Test
    fun `a row taken out by an action comes back where it stood when the action fails`() = runTest {
        val server = Server(total = 4)
        val list = list(server)
        list.reload()
        runCurrent()

        val (removed, index) = list.remove("u1")!!
        assertEquals(listOf("u0", "u2", "u3"), ids(list))
        assertFalse("u1" in list)
        assertNull(list.remove("nobody"))

        list.restore(removed, index)
        list.restore(removed, index)
        assertEquals(listOf("u0", "u1", "u2", "u3"), ids(list))
    }

    @Test
    fun `an answered request stays through a re-read until it is let go`() = runTest {
        val server = Server(total = 3)
        val list = list(server)
        list.reload()
        runCurrent()
        list.retained = setOf("u2")
        server.total = 2

        list.reload()
        runCurrent()
        assertEquals(listOf("u0", "u1", "u2"), ids(list))

        list.retained = emptySet()
        list.reload()
        runCurrent()
        assertEquals(listOf("u0", "u1"), ids(list))
    }

    @Test
    fun `the pair of a row is replaced in place and nobody else's is touched`() = runTest {
        val server = Server(total = 3)
        val list = list(server)
        list.reload()
        runCurrent()
        val friends = SocialRelation(SocialStatus.FRIENDS, following = true, followedBy = true)

        list.update("u1", friends)
        list.update("stranger", friends)

        assertEquals(listOf(null, friends, null), list.state.value.people.map { it.relation })
    }

    @Test
    fun `a page waits for the first read of every list it holds before it draws rows`() {
        val people = listOf(SocialPerson(userId = "u1", name = "Аня"))
        val loaded = PeopleListState(people = people, phase = PeoplePhase.LOADED)
        val reading = PeopleListState(phase = PeoplePhase.LOADING)

        assertEquals(PeoplePagePhase.SKELETON, peoplePagePhase(true, reading, loaded))
        assertEquals(PeoplePagePhase.SKELETON, peoplePagePhase(false, PeopleListState()))
        assertEquals(PeoplePagePhase.CONTENT, peoplePagePhase(true, loaded, PeopleListState(phase = PeoplePhase.LOADED)))
    }

    @Test
    fun `rows win over a failure, a failure over emptiness`() {
        val people = listOf(SocialPerson(userId = "u1", name = "Аня"))
        val loaded = PeopleListState(people = people, phase = PeoplePhase.LOADED)
        val failed = PeopleListState(phase = PeoplePhase.FAILED, error = LoadError.NETWORK)
        val empty = PeopleListState(phase = PeoplePhase.LOADED)

        assertEquals(PeoplePagePhase.CONTENT, peoplePagePhase(true, loaded, failed))
        assertEquals(PeoplePagePhase.ERROR, peoplePagePhase(false, empty, failed))
        assertEquals(PeoplePagePhase.EMPTY, peoplePagePhase(false, empty, empty))
    }
}

package org.bonchhub.community.feature.social.domain

import org.bonchhub.community.core.search.SearchQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialPeopleRulesTest {
    private fun person(id: String, name: String = id, username: String? = null, isNew: Boolean = false) =
        SocialPerson(userId = id, name = name, username = username, isNew = isNew)

    private fun ids(people: List<SocialPerson>) = people.map { it.userId }

    @Test
    fun `a re-read asks for what is on screen, between one page and the server's ceiling`() {
        assertEquals(30, socialReloadLimit(0))
        assertEquals(30, socialReloadLimit(12))
        assertEquals(90, socialReloadLimit(90))
        assertEquals(100, socialReloadLimit(240))
    }

    @Test
    fun `a re-read replaces the list with the server's, in the server's order`() {
        val merged = mergeReloadedPeople(
            current = listOf(person("a"), person("b"), person("c")),
            fresh = listOf(person("d"), person("a")),
            retained = emptySet(),
        )

        assertEquals(listOf("d", "a"), ids(merged))
    }

    @Test
    fun `a request that was new when the page opened stays marked after «просмотрено»`() {
        val merged = mergeReloadedPeople(
            current = listOf(person("a", isNew = true), person("b")),
            fresh = listOf(person("a"), person("b"), person("c")),
            retained = emptySet(),
        )

        assertEquals(listOf(true, false, false), merged.map { it.isNew })
    }

    @Test
    fun `an answered request keeps its place though the server no longer lists it`() {
        val merged = mergeReloadedPeople(
            current = listOf(person("a"), person("b"), person("c")),
            fresh = listOf(person("a"), person("c")),
            retained = setOf("b"),
        )

        assertEquals(listOf("a", "b", "c"), ids(merged))
    }

    @Test
    fun `a retained row past the end of a shorter list goes to its end, and is never listed twice`() {
        val shorter = mergeReloadedPeople(
            current = listOf(person("a"), person("b"), person("c")),
            fresh = emptyList(),
            retained = setOf("c"),
        )
        assertEquals(listOf("c"), ids(shorter))

        val stillListed = mergeReloadedPeople(
            current = listOf(person("a"), person("b")),
            fresh = listOf(person("b"), person("a")),
            retained = setOf("a"),
        )
        assertEquals(listOf("b", "a"), ids(stillListed))
    }

    @Test
    fun `the next page goes under what is shown and skips whoever is already there`() {
        val current = listOf(person("a"), person("b"))

        assertEquals(listOf("a", "b", "c"), ids(appendPeoplePage(current, listOf(person("b"), person("c"), person("c")))))
        assertSame(current, appendPeoplePage(current, emptyList()))
    }

    @Test
    fun `a search is by the name and by the handle, and keeps the list's own order`() {
        val people = listOf(
            person("1", "Мария Орлова", "masha"),
            person("2", "Пётр Иванов", null),
            person("3", "Анна Маринина", "anna_m"),
        )

        assertEquals(listOf("1", "3"), ids(people.matching(SearchQuery.of("мари"))))
        assertEquals(listOf("1"), ids(people.matching(SearchQuery.of("masha"))))
        assertEquals(listOf("2"), ids(people.matching(SearchQuery.of("петр"))))
        assertSame(people, people.matching(SearchQuery.of("  ")))
    }

    @Test
    fun `only a follow and an unfollow are drawn before the answer`() {
        val request = SocialRelation(SocialStatus.FOLLOWER, following = false, followedBy = true)

        val accepted = request.afterAction(SocialAction.FOLLOW)
        assertEquals(SocialStatus.FRIENDS, accepted.status)
        assertFalse(accepted.hasIncomingRequest)

        assertEquals(SocialStatus.FOLLOWER, accepted.afterAction(SocialAction.UNFOLLOW).status)
        assertSame(request, request.afterAction(SocialAction.DISMISS_REQUEST))
        assertSame(request, request.afterAction(SocialAction.REMOVE_FOLLOWER))
    }

    @Test
    fun `a request left among the followers is still not a request after an unfollow`() {
        val kept = SocialRelation(
            SocialStatus.FRIENDS, following = true, followedBy = true, requestDismissed = true,
        )

        val unfollowed = kept.withFollowing(false)

        assertEquals(SocialStatus.FOLLOWER, unfollowed.status)
        assertTrue(unfollowed.requestDismissed)
        assertFalse(unfollowed.hasIncomingRequest)
    }

    @Test
    fun `with friends the footer names them and gives the followers as a number`() {
        assertEquals(FriendsBandLabel.Friends(48, 270), friendsBandLabel(48, 270, isOwn = false))
        assertEquals(FriendsBandLabel.Friends(1, 0), friendsBandLabel(1, 0, isOwn = true))
    }

    @Test
    fun `without friends one's own card invites and somebody else's shows followers or nothing`() {
        assertEquals(FriendsBandLabel.FindFriends, friendsBandLabel(0, 12, isOwn = true))
        assertEquals(FriendsBandLabel.FindFriends, friendsBandLabel(0, 0, isOwn = true))
        assertEquals(FriendsBandLabel.Followers(12), friendsBandLabel(0, 12, isOwn = false))
        assertNull(friendsBandLabel(0, 0, isOwn = false))
    }

    @Test
    fun `a band without friends leads to the followers it shows`() {
        assertEquals(SocialListKind.FRIENDS, friendsBandList(friends = 3))
        assertEquals(SocialListKind.FOLLOWERS, friendsBandList(friends = 0))
    }

    @Test
    fun `the banner names the first two and counts the rest`() {
        val preview = listOf(person("1", "Аня Иванова"), person("2", "Миша Петров"), person("3", "Олег Сидоров"))

        assertEquals(RequestNames(listOf("Аня", "Миша"), rest = 3), requestNames(preview, count = 5))
        assertEquals(RequestNames(listOf("Аня", "Миша"), rest = 0), requestNames(preview.take(2), count = 2))
        assertEquals(RequestNames(listOf("Аня"), rest = 0), requestNames(preview.take(1), count = 1))
    }

    @Test
    fun `with nobody to name the banner is its count alone, and the rest is never negative`() {
        assertNull(requestNames(emptyList(), count = 4))
        assertEquals(0, requestNames(listOf(person("1", "Аня"), person("2", "Миша")), count = 1)!!.rest)
    }

    @Test
    fun `a first name is the first word, and a single word is itself`() {
        assertEquals("Аня", person("1", "  Аня Иванова ").firstName)
        assertEquals("Студсовет", person("2", "Студсовет").firstName)
    }
}

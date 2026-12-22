package org.bonchhub.community.feature.search

import org.bonchhub.community.feature.search.domain.SearchItem
import org.bonchhub.community.feature.search.domain.SearchKind
import org.bonchhub.community.feature.search.domain.SearchResponse
import org.bonchhub.community.feature.search.domain.SearchSection
import org.bonchhub.community.feature.search.domain.SearchSectionId
import org.bonchhub.community.feature.search.domain.fittedToThisBuild
import org.bonchhub.community.feature.search.ui.SearchTarget
import org.bonchhub.community.feature.search.ui.searchReachability
import org.bonchhub.community.feature.search.ui.searchTargetOf
import org.bonchhub.community.navigation.AppLink
import org.bonchhub.community.navigation.AppLinkTab
import org.bonchhub.community.navigation.ProfileEditDestination
import org.bonchhub.community.navigation.ProfileFriendsDestination
import org.bonchhub.community.navigation.ProfileNotificationsDestination
import org.bonchhub.community.navigation.PublicProfileDestination
import org.bonchhub.community.navigation.RecordBookDestination
import org.bonchhub.community.navigation.TaskEditorDestination
import org.bonchhub.community.navigation.TasksDestination
import org.bonchhub.community.navigation.TeacherDetailDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchTargetsTest {
    private fun row(kind: String, link: String? = null, action: String? = null, locked: String? = null, userId: String? = null, teacherId: Int? = null) =
        SearchItem(id = "$kind:$link", kind = kind, title = "Строка", link = link, action = action, locked = locked, userId = userId, teacherId = teacherId)

    @Test
    fun `a section of the menu is pushed over the search, the menu itself closes it`() {
        assertEquals(SearchTarget.InMenu(listOf(RecordBookDestination)), searchTargetOf(row(SearchKind.SECTION, "bonchhub://menu/zachetka"), true))
        assertEquals(SearchTarget.MenuRoot, searchTargetOf(row(SearchKind.SECTION, "bonchhub://menu"), true))
    }

    @Test
    fun `another tab is followed like a notification's link`() {
        assertEquals(
            SearchTarget.Elsewhere(AppLink.InTab(AppLinkTab.PROFILE, listOf(ProfileNotificationsDestination))),
            searchTargetOf(row(SearchKind.SETTING, "bonchhub://profile/notifications?highlight=notifications-diary"), true),
        )
    }

    @Test
    fun `a teacher opens the card by number and a person without a name the profile by id`() {
        assertEquals(
            SearchTarget.InMenu(listOf(TeacherDetailDestination(301))),
            searchTargetOf(row(SearchKind.TEACHER, "bonchhub://menu/teachers", teacherId = 301), true),
        )
        assertEquals(
            SearchTarget.InMenu(listOf(PublicProfileDestination(userId = "u-1"))),
            searchTargetOf(row(SearchKind.PERSON, userId = "u-1"), true),
        )
        assertEquals(
            SearchTarget.InMenu(listOf(PublicProfileDestination(username = "anna_m"))),
            searchTargetOf(row(SearchKind.PERSON, "bonchhub://user/anna_m", userId = "u-2"), true),
        )
    }

    @Test
    fun `actions this build knows replace the link, others fall back to it`() {
        assertEquals(
            SearchTarget.InMenu(listOf(TasksDestination, TaskEditorDestination())),
            searchTargetOf(row(SearchKind.ACTION, "bonchhub://menu/tasks", action = "task.create"), true),
        )
        assertEquals(
            SearchTarget.Elsewhere(AppLink.InTab(AppLinkTab.PROFILE, listOf(ProfileEditDestination))),
            searchTargetOf(row(SearchKind.ACTION, "bonchhub://profile", action = "profile.edit"), true),
        )
        assertEquals(
            SearchTarget.Elsewhere(AppLink.InTab(AppLinkTab.SCHEDULE)),
            searchTargetOf(row(SearchKind.ACTION, "bonchhub://schedule", action = "schedule.change_group"), true),
        )
    }

    @Test
    fun `signed out a personal page asks for an account, a public one opens`() {
        assertEquals(SearchTarget.NeedsAccount, searchTargetOf(row(SearchKind.SECTION, "bonchhub://menu/zachetka"), false))
        assertEquals(SearchTarget.NeedsAccount, searchTargetOf(row(SearchKind.ACTION, "bonchhub://profile", action = "profile.edit"), false))
        assertEquals(SearchTarget.InMenu(listOf(TeacherDetailDestination(5))), searchTargetOf(row(SearchKind.TEACHER, teacherId = 5), false))
        assertEquals("the server's lock is believed", SearchTarget.NeedsAccount, searchTargetOf(row(SearchKind.SECTION, "bonchhub://menu/diary", locked = "university_account"), true))
    }

    @Test
    fun `friends and the requests open over the profile, and ask for an account signed out`() {
        val friends = row(SearchKind.SECTION, "bonchhub://profile/friends")
        val requests = row(SearchKind.SECTION, "bonchhub://profile/friends/requests")

        assertEquals(
            SearchTarget.Elsewhere(AppLink.InTab(AppLinkTab.PROFILE, listOf(ProfileFriendsDestination()))),
            searchTargetOf(friends, true),
        )
        assertEquals(
            SearchTarget.Elsewhere(AppLink.InTab(AppLinkTab.PROFILE, listOf(ProfileFriendsDestination(requests = true)))),
            searchTargetOf(requests, true),
        )
        assertEquals(SearchTarget.NeedsAccount, searchTargetOf(friends, false))
    }

    @Test
    fun `what this build lacks leads nowhere`() {
        assertNull(searchTargetOf(row(SearchKind.SECTION, "bonchhub://menu/nowhere"), true))
        assertNull(searchTargetOf(row(SearchKind.SETTING, "bonchhub://profile/app?highlight=app-animations"), true))
        assertNull(searchTargetOf(row(SearchKind.SECTION, "bonchhub://profile/roles"), true))
        assertNull("locked does not make a missing screen appear", searchTargetOf(row(SearchKind.SECTION, "bonchhub://menu/nowhere", locked = "university_account"), true))
    }

    @Test
    fun `the server's answer loses what cannot open, its counts shrink and an empty section goes`() {
        val missing = row(SearchKind.SECTION, "bonchhub://menu/nowhere")
        val diary = row(SearchKind.SECTION, "bonchhub://menu/diary")
        val roles = row(SearchKind.SECTION, "bonchhub://profile/roles")
        val answer = SearchResponse(
            query = "q",
            topHit = missing,
            sections = listOf(
                SearchSection(SearchSectionId.SETTINGS, "Настройки и разделы", listOf(diary, missing), total = 7, hasMore = true),
                SearchSection(SearchSectionId.ACTIONS, "Действия", listOf(roles), total = 1, hasMore = false),
            ),
        ).fittedToThisBuild(searchReachability(isSignedIn = true))
        assertNull(answer.topHit)
        assertEquals(listOf(SearchSectionId.SETTINGS), answer.sections.map { it.id })
        assertEquals(listOf(diary), answer.sections.single().items)
        assertEquals(6, answer.sections.single().total)
    }
}

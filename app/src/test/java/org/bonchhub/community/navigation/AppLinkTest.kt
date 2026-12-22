package org.bonchhub.community.navigation

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.notifications.PushLinks
import org.bonchhub.community.feature.messages.ui.MessagesSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AppLinkTest {
    @Test
    fun `every link the server sends by type opens a screen this app has`() {
        assertEquals(
            AppLink.InTab(AppLinkTab.SCHEDULE, listOf(ScheduleChangesDestination)),
            appLinkOf(PushLinks.SCHEDULE_CHANGES),
        )
        assertEquals(AppLink.InTab(AppLinkTab.SCHEDULE), appLinkOf(PushLinks.SCHEDULE))
        assertEquals(
            AppLink.InTab(AppLinkTab.MENU, listOf(RecordBookDestination)),
            appLinkOf(PushLinks.MENU_RECORD_BOOK),
        )
        assertEquals(
            AppLink.InTab(AppLinkTab.MENU, listOf(AttestationDestination)),
            appLinkOf(PushLinks.MENU_ATTESTATION),
        )
        assertEquals(
            AppLink.InTab(AppLinkTab.MENU, listOf(TeachersDestination)),
            appLinkOf(PushLinks.MENU_TEACHERS),
        )
        assertEquals(
            AppLink.InTab(AppLinkTab.PROFILE, listOf(ProfileMySuggestionsDestination)),
            appLinkOf(PushLinks.PROFILE_MY_SUGGESTIONS),
        )
        assertEquals(AppLink.InTab(AppLinkTab.PROFILE), appLinkOf(PushLinks.PROFILE))
    }

    @Test
    fun `the cabinet's sections open over the menu, and only signed in`() {
        mapOf(
            "electives" to ElectivesDestination,
            "teacher-survey" to TeacherSurveyDestination,
            "certificates" to CertificatesDestination,
            "wifi" to ServiceAccessDestination,
        ).forEach { (slug, page) ->
            val link = appLinkOf("bonchhub://menu/$slug")
            assertEquals(AppLink.InTab(AppLinkTab.MENU, listOf(page)), link)
            assertTrue((link as AppLink.InTab).requiresAccount)
        }
    }

    @Test
    fun `the notification feed has an address of its own, and it is the account's`() {
        val link = appLinkOf("bonchhub://menu/notifications") as AppLink.InTab

        assertEquals(AppLink.InTab(AppLinkTab.MENU, listOf(NotificationFeedDestination)), link)
        assertTrue(link.requiresAccount)
        assertEquals(AppLink.InTab(AppLinkTab.MENU), link.withoutAccountPages())
    }

    @Test
    fun `a letter from the cabinet opens the teachers' half of messages`() {
        assertEquals(
            AppLink.InTab(AppLinkTab.MESSAGES, messagesSection = MessagesSection.TEACHERS),
            appLinkOf(PushLinks.MESSAGES_TEACHERS),
        )
        assertEquals(
            AppLink.InTab(AppLinkTab.MESSAGES, messagesSection = MessagesSection.USERS),
            appLinkOf(PushLinks.MESSAGES_USERS),
        )
    }

    @Test
    fun `the group's files open over the half their button is on`() {
        assertEquals(
            AppLink.InTab(
                AppLinkTab.MESSAGES,
                pages = listOf(GroupFilesDestination()),
                messagesSection = MessagesSection.TEACHERS,
            ),
            appLinkOf(PushLinks.MESSAGES_GROUP_FILES),
        )
    }

    @Test
    fun `a conversation opens over the list of conversations`() {
        assertEquals(
            AppLink.InTab(
                AppLinkTab.MESSAGES,
                pages = listOf(ChatDestination(chatId = 11)),
                messagesSection = MessagesSection.USERS,
            ),
            appLinkOf("bonchhub://messages/chat/11?peer=user-7"),
        )
        assertNull(appLinkOf("bonchhub://messages/chat/zero"))
        assertNull(appLinkOf("bonchhub://messages/chat/0"))
    }

    @Test
    fun `a review's thread opens the teacher's page over the directory`() {
        assertEquals(
            AppLink.InTab(
                AppLinkTab.MENU,
                listOf(TeachersDestination, TeacherDetailDestination(13)),
            ),
            appLinkOf("bonchhub://review/7?teacher=13"),
        )
        assertNull(appLinkOf("bonchhub://review/7"))
    }

    @Test
    fun `a profile link opens the person by a name that could exist`() {
        assertEquals(AppLink.User("Artem_1"), appLinkOf("bonchhub://user/Artem_1"))
        assertNull(appLinkOf("bonchhub://user/не-имя"))
        assertNull(appLinkOf("bonchhub://user"))
    }

    @Test
    fun `the term's progress and automatic attendance open over the menu`() {
        assertEquals(
            AppLink.InTab(AppLinkTab.MENU, listOf(SemesterProgressDestination)),
            appLinkOf("bonchhub://menu/semester-progress"),
        )
        assertEquals(
            AppLink.InTab(AppLinkTab.MENU, listOf(AutoAttendanceDestination)),
            appLinkOf("bonchhub://menu/auto-attendance"),
        )
    }

    @Test
    fun `the roadmap opens over the profile, signed out as well`() {
        val link = appLinkOf("bonchhub://profile/roadmap")

        assertEquals(AppLink.InTab(AppLinkTab.PROFILE, listOf(ProfileRoadmapDestination)), link)
        assertEquals(false, (link as AppLink.InTab).requiresAccount)
    }

    @Test
    fun `friends open over the profile, and the requests are that page on its other tab`() {
        assertEquals(
            AppLink.InTab(AppLinkTab.PROFILE, listOf(ProfileFriendsDestination())),
            appLinkOf(PushLinks.PROFILE_FRIENDS),
        )
        assertEquals(
            AppLink.InTab(AppLinkTab.PROFILE, listOf(ProfileFriendsDestination(requests = true))),
            appLinkOf(PushLinks.PROFILE_FRIEND_REQUESTS),
        )
        assertEquals(appLinkOf(PushLinks.PROFILE_FRIENDS), appLinkOf("bonchhub://Profile/Friends"))
        val requests = appLinkOf(PushLinks.PROFILE_FRIEND_REQUESTS) as AppLink.InTab
        assertTrue(requests.requiresAccount)
        assertEquals(emptyList<Any>(), requests.withoutAccountPages().pages)
        assertNull(appLinkOf("bonchhub://profile/friends/suggested"))
        assertNull(appLinkOf("bonchhub://profile/notifications/requests"))
    }

    @Test
    fun `the profile's old university page leads to where automatic attendance went`() {
        assertEquals(
            AppLink.InTab(AppLinkTab.MENU, listOf(AutoAttendanceDestination)),
            appLinkOf("bonchhub://profile/university"),
        )
    }

    @Test
    fun `screens are named in any case, as an administrator may type them`() {
        assertEquals(
            AppLink.InTab(AppLinkTab.PROFILE, listOf(ProfileAppDestination)),
            appLinkOf("bonchhub://Profile/App"),
        )
    }

    @Test
    fun `what is not ours or not here is refused`() {
        assertNull(appLinkOf("https://schedule/changes"))
        assertNull(appLinkOf("bonchhub://menu/nowhere"))
        assertNull(appLinkOf("bonchhub://schedule/changes/extra"))
        assertNull(appLinkOf("bonchhub://wall/post/0"))
        assertNull(appLinkOf("bonchhub://wall/post/five"))
        assertNull(appLinkOf("bonchhub://wall/5"))
        assertNull(appLinkOf("bonchhub://"))
        assertNull(appLinkOf("   "))
        assertNull(appLinkOf(null))
    }

    @Test
    fun `an unreadable link gives way to the push's type before its tab`() {
        assertEquals(
            AppLink.InTab(AppLinkTab.MENU, listOf(RecordBookDestination)),
            resolveAppLink(listOf("bonchhub://menu/nowhere", PushLinks.MENU_RECORD_BOOK)),
        )
    }

    @Test
    fun `when no screen can be read, the tab the link points into is still somewhere`() {
        assertEquals(
            AppLink.InTab(AppLinkTab.MENU),
            resolveAppLink(listOf("bonchhub://menu/nowhere")),
        )
        assertEquals(
            AppLink.InTab(AppLinkTab.PROFILE),
            resolveAppLink(listOf("bonchhub://profile/unknown")),
        )
        assertNull(resolveAppLink(listOf("bonchhub://review/5")))
        assertNull(resolveAppLink(emptyList()))
    }

    @Test
    fun `a wall post opens its thread over the profile tab`() {
        assertEquals(
            AppLink.InTab(AppLinkTab.PROFILE, listOf(WallPostDestination(5))),
            resolveAppLink(listOf("bonchhub://wall/post/5", PushLinks.PROFILE)),
        )
        assertEquals(
            AppLink.InTab(AppLinkTab.PROFILE, listOf(WallPostDestination(42))),
            appLinkOf("bonchhub://Wall/Post/42"),
        )
    }

    @Test
    fun `a wall post anybody can read is not a personal page`() {
        val link = appLinkOf("bonchhub://wall/post/5") as AppLink.InTab
        assertFalse(link.requiresAccount)
    }

    @Test
    fun `a reminder's day turns the timetable to it, and a day that does not parse is ignored`() {
        assertEquals(
            AppLink.InTab(AppLinkTab.SCHEDULE, scheduleDate = LocalDate.of(2026, 3, 9)),
            appLinkOf(PushLinks.scheduleDay(LocalDate.of(2026, 3, 9))),
        )
        assertEquals(AppLink.InTab(AppLinkTab.SCHEDULE), appLinkOf("bonchhub://schedule?date=понедельник"))
    }

    @Test
    fun `a page with the student's own data needs an account, the tab under it does not`() {
        val chat = appLinkOf("bonchhub://messages/chat/11") as AppLink.InTab
        assertTrue(chat.requiresAccount)
        assertEquals(emptyList<Any>(), chat.withoutAccountPages().pages)
        assertEquals(MessagesSection.USERS, chat.withoutAccountPages().messagesSection)

        assertTrue((appLinkOf(PushLinks.MENU_RECORD_BOOK) as AppLink.InTab).requiresAccount)
        assertTrue((appLinkOf(PushLinks.PROFILE_MY_SUGGESTIONS) as AppLink.InTab).requiresAccount)
        assertTrue((appLinkOf(PushLinks.MESSAGES_GROUP_FILES) as AppLink.InTab).requiresAccount)

        assertFalse((appLinkOf(PushLinks.MESSAGES_TEACHERS) as AppLink.InTab).requiresAccount)
        assertFalse((appLinkOf(PushLinks.SCHEDULE_CHANGES) as AppLink.InTab).requiresAccount)
        assertFalse((appLinkOf(PushLinks.reviewComments(5, 7)) as AppLink.InTab).requiresAccount)
        assertFalse((appLinkOf("bonchhub://menu/semester-progress") as AppLink.InTab).requiresAccount)
    }

    @Test
    fun `a task link opens the list with the task's form on top`() {
        assertEquals(
            AppLink.InTab(AppLinkTab.MENU, listOf(TasksDestination, TaskEditorDestination(reference = "3a1f742a-0e0c-4252"))),
            appLinkOf("bonchhub://tasks/3a1f742a-0e0c-4252"),
        )
        assertNull(appLinkOf("bonchhub://tasks/../menu"))
    }

    @Test
    fun `a followed task link is read in the build's own scheme and rewritten to the server's`() {
        assertEquals("bonchhub://tasks/42", followedAppLinkOf("bonchhub.demo://tasks/42", "bonchhub.demo"))
        assertEquals("bonchhub://tasks/42", followedAppLinkOf("bonchhub://tasks/42", "bonchhub"))
        assertNull(followedAppLinkOf("bonchhub://tasks/42", "bonchhub.demo"))
    }

    @Test
    fun `feed links open over the feed and only a reply push focuses the composer`() {
        assertEquals(AppLink.InTab(AppLinkTab.MENU, listOf(FeedDestination)), appLinkOf("bonchhub://menu/feed"))
        assertEquals(
            AppLink.InTab(AppLinkTab.MENU, listOf(FeedDestination, FeedPostDestination(17))),
            appLinkOf("bonchhub://feed/post/17"),
        )
        assertEquals(
            AppLink.InTab(AppLinkTab.MENU, listOf(FeedDestination, FeedPostDestination(17, startReply = true))),
            appLinkOf(PushLinks.feedPost(17)),
        )
        assertNull(appLinkOf("bonchhub://feed/post/zero"))
    }

    @Test
    fun `a followed feed link is read in the build's own scheme`() {
        assertEquals("bonchhub://feed/post/42", followedAppLinkOf("bonchhub.demo://feed/post/42", "bonchhub.demo"))
        assertNull(followedAppLinkOf("bonchhub://feed/post/42", "bonchhub.demo"))
    }

    @Test
    fun `nothing but a task or a feed post is let in from outside`() {
        assertNull(followedAppLinkOf("bonchhub://profile", "bonchhub"))
        assertNull(followedAppLinkOf("bonchhub://wall/post/7", "bonchhub"))
        assertNull(followedAppLinkOf("bonchhub://tasks/a b", "bonchhub"))
        assertNull(followedAppLinkOf(null, "bonchhub"))
    }

    @Test
    fun `the group's section and one of its posts open over the menu`() {
        assertEquals(AppLink.InTab(AppLinkTab.MENU, listOf(GroupBoardDestination())), appLinkOf("bonchhub://menu/group"))
        assertEquals(
            AppLink.InTab(AppLinkTab.MENU, listOf(GroupBoardDestination(postId = 7))),
            appLinkOf(PushLinks.groupPost(7)),
        )
        assertEquals(null, appLinkOf("bonchhub://group/post/0"))
        assertEquals(null, appLinkOf("bonchhub://group/7"))
    }

    @Test
    fun `a post of the group is a personal page`() {
        assertTrue((appLinkOf(PushLinks.groupPost(7)) as AppLink.InTab).requiresAccount)
    }

    @Test
    fun `a like or a mutual like opens «Знакомства» over the menu, and only signed in`() {
        val link = appLinkOf(PushLinks.MENU_DATING)
        if (BuildConfig.DATING_ENABLED) {
            assertEquals(AppLink.InTab(AppLinkTab.MENU, listOf(DatingDestination)), link)
            assertTrue((link as AppLink.InTab).requiresAccount)
        } else {
            assertNull(link)
        }
        listOf(
            DatingWizardDestination,
            DatingEditorDestination,
            DatingSettingsDestination,
            DatingBlockedDestination,
            DatingSentLikesDestination,
            DatingLikeDestination(likeId = "l-1"),
            DatingProfileDestination(userId = "u-1"),
        ).forEach { assertTrue(it.toString(), requiresAccount(it)) }
    }
}

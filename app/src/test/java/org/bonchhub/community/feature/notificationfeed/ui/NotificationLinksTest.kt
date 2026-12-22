package org.bonchhub.community.feature.notificationfeed.ui

import org.bonchhub.community.feature.messages.ui.MessagesSection
import org.bonchhub.community.feature.messenger.domain.ChatPeer
import org.bonchhub.community.feature.messenger.domain.ChatSummary
import org.bonchhub.community.feature.notificationfeed.domain.FeedEvent
import org.bonchhub.community.feature.notificationfeed.domain.NotificationKind
import org.bonchhub.community.navigation.AppLink
import org.bonchhub.community.navigation.AppLinkTab
import org.bonchhub.community.navigation.ChatDestination
import org.bonchhub.community.navigation.RecordBookDestination
import org.bonchhub.community.navigation.ScheduleChangesDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class NotificationLinksTest {
    @Test
    fun `an event's own link opens its screen`() {
        assertEquals(
            AppLink.InTab(AppLinkTab.MENU, listOf(RecordBookDestination)),
            feedEventLink(event(NotificationKind.LK_ZACHETKA, "bonchhub://menu/zachetka")),
        )
    }

    @Test
    fun `an event without a link goes where its kind implies, as a push tap would`() {
        assertEquals(
            AppLink.InTab(AppLinkTab.SCHEDULE, listOf(ScheduleChangesDestination)),
            feedEventLink(event(NotificationKind.SCHEDULE_CHANGE, link = null)),
        )
    }

    @Test
    fun `a link to a screen this build lacks leads nowhere, not to the tab it points into`() {
        assertNull(feedEventLink(event("нечто новое", "bonchhub://menu/чего-то-чего-нет")))
        assertNull(feedEventLink(event(NotificationKind.AWARD, link = null)))
    }

    @Test
    fun `a conversation's row opens the conversation over the list`() {
        val chat = ChatSummary(
            chatId = 42,
            peer = ChatPeer("u-1", "Саша", null, null, null, false),
            preview = null,
            unreadCount = 3,
            updatedAt = Instant.EPOCH,
        )

        assertEquals(
            AppLink.InTab(AppLinkTab.MESSAGES, listOf(ChatDestination(chatId = 42)), MessagesSection.USERS),
            feedChatLink(chat),
        )
    }

    private fun event(kind: String, link: String?) = FeedEvent(
        id = 1,
        kind = kind,
        title = "т",
        body = "",
        link = link,
        occurrences = 1,
        createdAt = Instant.EPOCH,
        readAt = null,
    )
}

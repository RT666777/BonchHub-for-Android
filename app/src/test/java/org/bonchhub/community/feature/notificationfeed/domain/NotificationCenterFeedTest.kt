package org.bonchhub.community.feature.notificationfeed.domain

import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.feature.announcements.domain.Announcement
import org.bonchhub.community.feature.announcements.domain.AnnouncementRichText
import org.bonchhub.community.feature.messenger.domain.ChatPeer
import org.bonchhub.community.feature.messenger.domain.ChatPreview
import org.bonchhub.community.feature.messenger.domain.ChatSummary
import org.bonchhub.community.feature.messenger.domain.DeliveryState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

class NotificationCenterFeedTest {
    @Test
    fun `three sources make one chronology, newest first, and a read chat is not in it`() {
        val rows = rows(
            events = listOf(event(1, NotificationKind.SCHEDULE_CHANGE, hoursAgo = 2.0), event(2, NotificationKind.AWARD, hoursAgo = 30.0)),
            announcements = listOf(announcement(500, minutesAgo = 30)),
            chats = listOf(chat(42, unread = 3, minutesAgo = 10), chat(43, unread = 0, minutesAgo = 5)),
        )

        assertEquals(listOf("chat-42", "announcement-500", "event-1", "event-2"), rows.map { it.key })
    }

    @Test
    fun `without the messages tab a conversation has no row to lead from`() {
        val rows = NotificationCenterFeed.rows(
            events = listOf(event(1, NotificationKind.SCHEDULE_CHANGE, hoursAgo = 2.0)),
            announcements = emptyList(),
            readAnnouncements = emptyList(),
            chats = listOf(chat(42, unread = 3, minutesAgo = 10)),
            includeChats = false,
            now = NOW,
        )

        assertEquals(listOf("event-1"), rows.map { it.key })
    }

    @Test
    fun `a conversation counts its messages and wears no dot, and a repeat is not a count of new`() {
        val chatRow = rows(chats = listOf(chat(42, unread = 3, minutesAgo = 10))).single()
        assertEquals(3, chatRow.chatUnreadCount)
        assertFalse(chatRow.isUnread)
        assertNull(chatRow.repeatCount)
        assertFalse("a chat with something unread is not faded", chatRow.isRead)

        val repeated = rows(events = listOf(event(9, NotificationKind.LK_ZACHETKA, hoursAgo = 0.0, occurrences = 4))).single()
        assertEquals(4, repeated.repeatCount)
        assertTrue(repeated.isUnread)
        assertNull(rows(events = listOf(event(1, NotificationKind.AWARD, hoursAgo = 1.0))).single().repeatCount)
    }

    @Test
    fun `read rows stay in place by time, faded`() {
        val rows = rows(
            events = listOf(
                event(10, NotificationKind.SCHEDULE_CHANGE, hoursAgo = 0.75),
                event(11, NotificationKind.AWARD, hoursAgo = 1.5, read = true),
            ),
            announcements = listOf(announcement(500, minutesAgo = 30)),
            readAnnouncements = listOf(announcement(501, minutesAgo = 60)),
        )

        assertEquals(listOf("announcement-500", "event-10", "announcement-501", "event-11"), rows.map { it.key })
        assertEquals(listOf(true, true, false, false), rows.map { it.isUnread })
        assertTrue(rows.last().isRead)
    }

    @Test
    fun `an announcement both unread and remembered as read is one row, unread`() {
        val rows = rows(
            announcements = listOf(announcement(500, minutesAgo = 30)),
            readAnnouncements = listOf(announcement(500, minutesAgo = 30)),
        )

        assertEquals(listOf("announcement-500"), rows.map { it.key })
        assertTrue(rows.single().isUnread)
    }

    @Test
    fun `an announcement with no date stands at the top, where the banner had it`() {
        val rows = rows(
            events = listOf(event(1, NotificationKind.AWARD, hoursAgo = 0.1)),
            announcements = listOf(announcement(7, minutesAgo = null)),
        )

        assertEquals("announcement-7", rows.first().key)
    }

    @Test
    fun `kinds fall under their categories, the unknown under the app`() {
        assertEquals(NotificationCategory.SCHEDULE, NotificationKind.categoryOf(NotificationKind.SCHEDULE_CHANGE))
        assertEquals(NotificationCategory.STUDY, NotificationKind.categoryOf(NotificationKind.LK_DIARY))
        assertEquals(NotificationCategory.STUDY, NotificationKind.categoryOf(NotificationKind.LK_ELECTIVES))
        assertEquals(NotificationCategory.STUDY, NotificationKind.categoryOf(NotificationKind.LK_TEACHER_SURVEY))
        assertEquals(NotificationCategory.STUDY, NotificationKind.categoryOf(NotificationKind.GROUP_HOMEWORK))
        assertEquals(NotificationCategory.MESSAGES, NotificationKind.categoryOf(NotificationKind.WALL_COMMENT))
        assertEquals(NotificationCategory.APP, NotificationKind.categoryOf("нечто, чего эта сборка не знает"))
    }

    @Test
    fun `only categories with rows are offered, in the filter's order`() {
        val rows = rows(
            events = listOf(event(1, NotificationKind.AWARD, hoursAgo = 1.0), event(2, NotificationKind.SCHEDULE_CHANGE, hoursAgo = 2.0)),
        )

        assertEquals(listOf(NotificationCategory.SCHEDULE, NotificationCategory.APP), NotificationCenterFeed.availableCategories(rows))
    }

    @Test
    fun `a chip counts unread rows, never a conversation`() {
        val rows = rows(
            events = listOf(
                event(1, NotificationKind.LK_MESSAGE, hoursAgo = 1.0),
                event(2, NotificationKind.LK_MESSAGE, hoursAgo = 2.0, read = true),
            ),
            chats = listOf(chat(42, unread = 5, minutesAgo = 1)),
        )

        assertEquals(mapOf(NotificationCategory.MESSAGES to 1), NotificationCenterFeed.unreadByCategory(rows))
    }

    @Test
    fun `days are the university's, newest first, rows inside newest first`() {
        val late = Instant.parse("2026-11-22T20:30:00Z")
        val days = NotificationCenterFeed.days(
            rows(
                events = listOf(
                    event(1, NotificationKind.AWARD, at = NOW.minus(Duration.ofHours(1))),
                    event(2, NotificationKind.AWARD, at = NOW.minus(Duration.ofHours(2))),
                    event(3, NotificationKind.AWARD, at = late),
                ),
            ),
            UniversityZone,
        )

        assertEquals(listOf(LocalDate.of(2026, 11, 23), LocalDate.of(2026, 11, 22)), days.map { it.date })
        assertEquals(listOf("event-1", "event-2"), days.first().rows.map { it.key })
    }

    @Test
    fun `a day is named by a word, then by its date, with the year only when it is not this one`() {
        val today = LocalDate.of(2026, 11, 23)

        assertEquals(NotificationDayLabel.Today, notificationDayLabel(today, today))
        assertEquals(NotificationDayLabel.Yesterday, notificationDayLabel(today.minusDays(1), today))
        assertEquals(NotificationDayLabel.Date(LocalDate.of(2026, 10, 12), withYear = false), notificationDayLabel(LocalDate.of(2026, 10, 12), today))
        assertEquals(NotificationDayLabel.Date(LocalDate.of(2025, 12, 30), withYear = true), notificationDayLabel(LocalDate.of(2025, 12, 30), today))
    }

    private fun rows(
        events: List<FeedEvent> = emptyList(),
        announcements: List<Announcement> = emptyList(),
        readAnnouncements: List<Announcement> = emptyList(),
        chats: List<ChatSummary> = emptyList(),
    ) = NotificationCenterFeed.rows(events, announcements, readAnnouncements, chats, includeChats = true, now = NOW)

    private companion object {
        val NOW: Instant = Instant.parse("2026-11-23T11:00:00Z")

        fun event(
            id: Long,
            kind: String,
            hoursAgo: Double = 0.0,
            read: Boolean = false,
            occurrences: Int = 1,
            at: Instant = NOW.minusSeconds((hoursAgo * 3600).toLong()),
        ) = FeedEvent(
            id = id,
            kind = kind,
            title = "Событие $id",
            body = "Текст",
            link = null,
            occurrences = occurrences,
            createdAt = at,
            readAt = if (read) NOW else null,
        )

        fun announcement(id: Int, minutesAgo: Long?) = Announcement(
            id = id,
            title = "Оповещение $id",
            description = "Текст",
            details = AnnouncementRichText.parse(null),
            link = null,
            createdAt = minutesAgo?.let { NOW.minus(Duration.ofMinutes(it)) },
        )

        fun chat(id: Long, unread: Int, minutesAgo: Long) = ChatSummary(
            chatId = id,
            peer = ChatPeer(userId = "u-$id", displayName = "Саша", avatarUrl = null, status = null, emoji = null, isDeleted = false),
            preview = ChatPreview(
                text = "Привет",
                isOwn = false,
                isDeleted = false,
                deliveryState = DeliveryState.READ,
                sentAt = NOW.minus(Duration.ofMinutes(minutesAgo)),
            ),
            unreadCount = unread,
            updatedAt = NOW.minus(Duration.ofDays(1)),
        )
    }
}

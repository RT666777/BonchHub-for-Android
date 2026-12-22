package org.bonchhub.community.feature.notificationfeed.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.feature.announcements.domain.Announcement
import org.bonchhub.community.feature.messenger.domain.ChatSummary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

sealed interface NotificationSource {
    data class Event(val event: FeedEvent) : NotificationSource
    data class Notice(val announcement: Announcement) : NotificationSource
    data class Chat(val chat: ChatSummary) : NotificationSource
}

@Immutable
data class NotificationRow(
    val key: String,
    val source: NotificationSource,
    val date: Instant,
    val category: NotificationCategory,
    val isUnread: Boolean,
    val chatUnreadCount: Int?,
    val repeatCount: Int?,
) {
    val isRead: Boolean get() = !isUnread && chatUnreadCount == null
}

@Immutable
data class NotificationDay(
    val date: LocalDate,
    val rows: List<NotificationRow>,
)

object NotificationCenterFeed {
    fun rows(
        events: List<FeedEvent>,
        announcements: List<Announcement>,
        readAnnouncements: List<Announcement>,
        chats: List<ChatSummary>,
        includeChats: Boolean,
        now: Instant,
    ): List<NotificationRow> {
        val rows = ArrayList<NotificationRow>(events.size + announcements.size + readAnnouncements.size)
        events.mapTo(rows) { event ->
            NotificationRow(
                key = "event-${event.id}",
                source = NotificationSource.Event(event),
                date = event.createdAt,
                category = NotificationKind.categoryOf(event.kind),
                isUnread = event.isUnread,
                chatUnreadCount = null,
                repeatCount = event.occurrences.takeIf { it > 1 },
            )
        }
        val unreadIds = announcements.mapTo(HashSet()) { it.id }
        fun announcementRow(announcement: Announcement, isUnread: Boolean) = NotificationRow(
            key = "announcement-${announcement.id}",
            source = NotificationSource.Notice(announcement),
            date = announcement.createdAt ?: now,
            category = NotificationCategory.APP,
            isUnread = isUnread,
            chatUnreadCount = null,
            repeatCount = null,
        )
        announcements.mapTo(rows) { announcementRow(it, isUnread = true) }
        readAnnouncements.filter { it.id !in unreadIds }.mapTo(rows) { announcementRow(it, isUnread = false) }

        if (includeChats) {
            chats.filter { it.unreadCount > 0 && !it.isDraft }.mapTo(rows) { chat ->
                NotificationRow(
                    key = "chat-${chat.chatId}",
                    source = NotificationSource.Chat(chat),
                    date = chat.preview?.sentAt ?: chat.updatedAt,
                    category = NotificationCategory.MESSAGES,
                    isUnread = false,
                    chatUnreadCount = chat.unreadCount,
                    repeatCount = null,
                )
            }
        }
        return rows.sortedWith(compareByDescending<NotificationRow> { it.date }.thenBy { it.key })
    }

    fun days(rows: List<NotificationRow>, zone: ZoneId): List<NotificationDay> =
        rows.groupBy { it.date.atZone(zone).toLocalDate() }
            .toSortedMap(compareByDescending { it })
            .map { (date, dayRows) -> NotificationDay(date, dayRows) }

    fun availableCategories(rows: List<NotificationRow>): List<NotificationCategory> {
        val present = rows.mapTo(HashSet()) { it.category }
        return NotificationCategory.entries.filter { it in present }
    }

    fun unreadByCategory(rows: List<NotificationRow>): Map<NotificationCategory, Int> =
        rows.filter { it.isUnread }.groupingBy { it.category }.eachCount()
}

sealed interface NotificationDayLabel {
    data object Today : NotificationDayLabel
    data object Yesterday : NotificationDayLabel
    data class Date(val date: LocalDate, val withYear: Boolean) : NotificationDayLabel
}

fun notificationDayLabel(date: LocalDate, today: LocalDate): NotificationDayLabel = when (date) {
    today -> NotificationDayLabel.Today
    today.minusDays(1) -> NotificationDayLabel.Yesterday
    else -> NotificationDayLabel.Date(date, withYear = date.year != today.year)
}

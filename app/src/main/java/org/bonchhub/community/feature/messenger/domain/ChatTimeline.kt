package org.bonchhub.community.feature.messenger.domain

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.designsystem.component.BubblePosition
import org.bonchhub.community.core.time.UniversityZone
import java.time.Duration
import java.time.LocalDate

sealed interface ChatTimelineItem {
    val key: String

    @Immutable
    data class DayHeader(val date: LocalDate) : ChatTimelineItem {
        override val key: String get() = "day-$date"
    }

    @Immutable
    data class Bubble(
        val message: ChatMessage,
        val position: BubblePosition,
        val showsMeta: Boolean,
        val showsSender: Boolean = false,
        val showsAvatar: Boolean = false,
        val inGroup: Boolean = false,
    ) : ChatTimelineItem {
        override val key: String get() = message.localId
    }

    @Immutable
    data class Service(val message: ChatMessage, val service: MessageService) : ChatTimelineItem {
        override val key: String get() = message.localId
    }
}

private val GroupingWindow: Duration = Duration.ofMinutes(5)

fun buildChatTimeline(loaded: List<ChatMessage>, isGroup: Boolean = false): List<ChatTimelineItem> {
    if (loaded.isEmpty()) return emptyList()
    val messages = resolveQuotes(loaded)

    val items = ArrayList<ChatTimelineItem>(messages.size + 4)
    var previousDate: LocalDate? = null

    messages.forEachIndexed { index, message ->
        val date = message.sentAt.atZone(UniversityZone).toLocalDate()
        if (date != previousDate) {
            items += ChatTimelineItem.DayHeader(date)
            previousDate = date
        }

        val service = message.service
        if (service != null) {
            items += ChatTimelineItem.Service(message, service)
            return@forEachIndexed
        }

        val continuesPrevious = messages.getOrNull(index - 1)?.let { groupsWith(it, message) } == true
        val continuedByNext = messages.getOrNull(index + 1)?.let { groupsWith(message, it) } == true
        val namesAuthor = isGroup && !message.isOutgoing

        items += ChatTimelineItem.Bubble(
            message = message,
            position = when {
                !continuesPrevious && !continuedByNext -> BubblePosition.SINGLE
                !continuesPrevious -> BubblePosition.FIRST
                !continuedByNext -> BubblePosition.LAST
                else -> BubblePosition.MIDDLE
            },
            showsMeta = !continuedByNext,
            showsSender = namesAuthor && !continuesPrevious,
            showsAvatar = namesAuthor && !continuedByNext,
            inGroup = isGroup,
        )
    }

    return items
}

private fun groupsWith(previous: ChatMessage, next: ChatMessage): Boolean {
    if (previous.service != null || next.service != null) return false
    if (previous.senderUserId != next.senderUserId) return false
    val previousDate = previous.sentAt.atZone(UniversityZone).toLocalDate()
    val nextDate = next.sentAt.atZone(UniversityZone).toLocalDate()
    if (previousDate != nextDate) return false
    return Duration.between(previous.sentAt, next.sentAt).abs() <= GroupingWindow
}

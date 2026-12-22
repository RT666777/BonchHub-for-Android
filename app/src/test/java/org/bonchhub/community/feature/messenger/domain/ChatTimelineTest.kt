package org.bonchhub.community.feature.messenger.domain

import org.bonchhub.community.core.designsystem.component.BubblePosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ChatTimelineTest {
    private var nextId = 1L

    private fun message(
        at: String,
        from: String = "u-peer",
    ) = ChatMessage(
        localId = "m${nextId++}",
        messageId = nextId,
        chatId = 1,
        senderUserId = from,
        isOutgoing = from == "u-self",
        body = "…",
        sentAt = Instant.parse(at),
        isEdited = false,
        isDeleted = false,
        deliveryState = DeliveryState.READ,
    )

    private fun bubbles(timeline: List<ChatTimelineItem>) =
        timeline.filterIsInstance<ChatTimelineItem.Bubble>()

    @Test
    fun `a single message stands alone`() {
        val timeline = buildChatTimeline(listOf(message("2026-08-17T09:00:00Z")))
        assertEquals(BubblePosition.SINGLE, bubbles(timeline).single().position)
        assertTrue(bubbles(timeline).single().showsMeta)
    }

    @Test
    fun `messages from one person minutes apart are one run`() {
        val timeline = buildChatTimeline(
            listOf(
                message("2026-08-17T09:00:00Z"),
                message("2026-08-17T09:01:00Z"),
                message("2026-08-17T09:02:00Z"),
            ),
        )
        assertEquals(
            listOf(BubblePosition.FIRST, BubblePosition.MIDDLE, BubblePosition.LAST),
            bubbles(timeline).map { it.position },
        )
    }

    @Test
    fun `only the last bubble of a run carries the time`() {
        val timeline = buildChatTimeline(
            listOf(message("2026-08-17T09:00:00Z"), message("2026-08-17T09:01:00Z")),
        )
        assertEquals(listOf(false, true), bubbles(timeline).map { it.showsMeta })
    }

    @Test
    fun `a reply breaks the run`() {
        val timeline = buildChatTimeline(
            listOf(
                message("2026-08-17T09:00:00Z"),
                message("2026-08-17T09:01:00Z", from = "u-self"),
            ),
        )
        assertEquals(
            listOf(BubblePosition.SINGLE, BubblePosition.SINGLE),
            bubbles(timeline).map { it.position },
        )
    }

    @Test
    fun `a pause longer than five minutes is a new run`() {
        val timeline = buildChatTimeline(
            listOf(message("2026-08-17T09:00:00Z"), message("2026-08-17T09:06:00Z")),
        )
        assertEquals(
            listOf(BubblePosition.SINGLE, BubblePosition.SINGLE),
            bubbles(timeline).map { it.position },
        )
    }

    @Test
    fun `a run does not cross midnight even four minutes apart`() {
        val timeline = buildChatTimeline(
            listOf(message("2026-08-17T20:58:00Z"), message("2026-08-17T21:02:00Z")),
        )
        assertEquals(
            listOf(BubblePosition.SINGLE, BubblePosition.SINGLE),
            bubbles(timeline).map { it.position },
        )
        assertEquals(2, timeline.filterIsInstance<ChatTimelineItem.DayHeader>().size)
    }

    @Test
    fun `a day heading opens each day and nothing else`() {
        val timeline = buildChatTimeline(
            listOf(
                message("2026-08-16T09:00:00Z"),
                message("2026-08-16T09:01:00Z"),
                message("2026-08-17T09:00:00Z"),
            ),
        )
        assertEquals(2, timeline.filterIsInstance<ChatTimelineItem.DayHeader>().size)
        assertTrue(timeline.first() is ChatTimelineItem.DayHeader)
    }

    @Test
    fun `an empty conversation has no headings either`() {
        assertTrue(buildChatTimeline(emptyList()).isEmpty())
    }

    @Test
    fun `every item is keyed by something that survives a refresh`() {
        val timeline = buildChatTimeline(
            listOf(message("2026-08-16T09:00:00Z"), message("2026-08-17T09:00:00Z")),
        )
        assertEquals(timeline.size, timeline.map { it.key }.distinct().size)
    }
}

class GroupTimelineTest {
    private var nextId = 1L

    private fun message(at: String, from: String, service: MessageService? = null) = ChatMessage(
        localId = "g${nextId++}",
        messageId = nextId,
        chatId = 1,
        senderUserId = from,
        isOutgoing = from == "u-self",
        body = if (service == null) "…" else null,
        sentAt = Instant.parse(at),
        isEdited = false,
        isDeleted = false,
        deliveryState = DeliveryState.READ,
        service = service,
    )

    @Test
    fun `a run from someone else is named at its first bubble and faced at its last`() {
        val timeline = buildChatTimeline(
            listOf(
                message("2026-08-17T09:00:00Z", "ivan"),
                message("2026-08-17T09:01:00Z", "ivan"),
                message("2026-08-17T09:02:00Z", "ivan"),
            ),
            isGroup = true,
        ).filterIsInstance<ChatTimelineItem.Bubble>()
        assertEquals(listOf(true, false, false), timeline.map { it.showsSender })
        assertEquals(listOf(false, false, true), timeline.map { it.showsAvatar })
        assertTrue(timeline.all { it.inGroup })
    }

    @Test
    fun `the student's own bubbles carry neither name nor face, and a pair never does`() {
        val group = buildChatTimeline(listOf(message("2026-08-17T09:00:00Z", "u-self")), isGroup = true)
            .filterIsInstance<ChatTimelineItem.Bubble>().single()
        assertEquals(false, group.showsSender || group.showsAvatar)
        val pair = buildChatTimeline(listOf(message("2026-08-17T09:00:00Z", "ivan")))
            .filterIsInstance<ChatTimelineItem.Bubble>().single()
        assertEquals(false, pair.showsSender || pair.showsAvatar)
    }

    @Test
    fun `a line about the group stands between runs and breaks them`() {
        val timeline = buildChatTimeline(
            listOf(
                message("2026-08-17T09:00:00Z", "ivan"),
                message("2026-08-17T09:01:00Z", "ivan", MessageService(ServiceAction.MEMBERS_ADDED, listOf("maria"))),
                message("2026-08-17T09:02:00Z", "ivan"),
            ),
            isGroup = true,
        )
        assertTrue(timeline[2] is ChatTimelineItem.Service)
        val bubbles = timeline.filterIsInstance<ChatTimelineItem.Bubble>()
        assertEquals(listOf(BubblePosition.SINGLE, BubblePosition.SINGLE), bubbles.map { it.position })
        assertEquals(listOf(true, true), bubbles.map { it.showsSender })
    }
}

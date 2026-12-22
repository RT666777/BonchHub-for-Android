package org.bonchhub.community.feature.groupboard.domain

import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.feature.tasks.domain.TaskDue
import org.bonchhub.community.feature.tasks.domain.TaskItem
import org.bonchhub.community.feature.tasks.domain.TaskLessonLink
import org.bonchhub.community.feature.tasks.domain.TaskReminder
import org.bonchhub.community.feature.tasks.domain.TaskShared
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

class GroupBoardRulesTest {
    private val now = Instant.parse("2026-10-17T12:00:00Z")
    private val today = now.atZone(UniversityZone).toLocalDate()

    @Test
    fun `the banner shows the important first, then oldest to newest`() {
        val posts = listOf(
            announcement(1, createdHoursAgo = 1),
            announcement(2, createdHoursAgo = 5),
            announcement(3, createdHoursAgo = 2, important = true),
            announcement(4, createdHoursAgo = 9, important = true),
        )
        assertEquals(listOf(4L, 3L, 2L, 1L), GroupBoardRules.bannerAnnouncements(posts, now).map { it.id })
    }

    @Test
    fun `the banner skips what is read, one's own, expired, proposed and homework`() {
        val posts = listOf(
            announcement(1, read = true),
            announcement(2, mine = true),
            announcement(3, expiresAt = now.minusSeconds(60)),
            announcement(4).copy(status = GroupPostStatus.PROPOSED),
            announcement(5).copy(kind = GroupPostKind.HOMEWORK),
            announcement(6, expiresAt = now.plusSeconds(60)),
        )
        assertEquals(listOf(6L), GroupBoardRules.bannerAnnouncements(posts, now).map { it.id })
    }

    @Test
    fun `the head of the queue says where it stands`() {
        val queue = GroupBoardRules.bannerAnnouncements(listOf(announcement(1), announcement(2, createdHoursAgo = 3)), now)
        val head = groupBannerHead(queue)!!
        assertEquals(2L, head.post.id)
        assertEquals(1, head.position)
        assertEquals(2, head.total)
        assertNull(groupBannerHead(emptyList()))
    }

    @Test
    fun `the menu counts unread announcements, and proposals only for the staff, apart`() {
        val posts = listOf(announcement(1), announcement(2, read = true), announcement(3).copy(status = GroupPostStatus.PROPOSED))
        assertEquals(GroupMenuBadge(unread = 1, proposals = 0), GroupBoardRules.menuBadge(posts, isStaff = false, now = now))
        assertEquals(GroupMenuBadge(unread = 1, proposals = 1), GroupBoardRules.menuBadge(posts, isStaff = true, now = now))
    }

    @Test
    fun `an announcement with no pair stays to the end of the day a week on, with a pair to the end of its day`() {
        assertEquals(today.plusDays(7).atTime(23, 59).atZone(UniversityZone).toInstant(), GroupBoardRules.defaultExpiry(null, now))
        val tomorrow = lesson(today.plusDays(1))
        assertEquals(today.plusDays(1).atTime(23, 59).atZone(UniversityZone).toInstant(), GroupBoardRules.defaultExpiry(tomorrow, now))
    }

    @Test
    fun `the default deadline is a whole minute, never the moment the form was opened`() {
        val ragged = now.plusSeconds(37).plusMillis(250)
        val yesterday = lesson(today.minusDays(1))
        assertEquals(ragged.plus(Duration.ofHours(1)).truncatedTo(java.time.temporal.ChronoUnit.MINUTES), GroupBoardRules.defaultExpiry(yesterday, ragged))
    }

    @Test
    fun `an announcement for a pair already over is still seen for an hour`() {
        val yesterday = lesson(today.minusDays(1))
        assertEquals(now.plus(Duration.ofHours(1)), GroupBoardRules.defaultExpiry(yesterday, now))
    }

    @Test
    fun `the homework tab lays out days ahead, the past newest first, and the hidden apart`() {
        val posts = listOf(
            homework(1, today.plusDays(2)),
            homework(2, today),
            homework(3, today.minusDays(1)),
            homework(4, today.minusDays(3)),
            homework(5, today.plusDays(1)).copy(isHidden = true),
            homework(6, today.plusDays(2)).copy(status = GroupPostStatus.PROPOSED),
        )
        val layout = GroupBoardRules.homework(posts, today)
        assertEquals(listOf(today, today.plusDays(2)), layout.days.map { it.day })
        assertEquals(listOf(2L), layout.days[0].posts.map { it.id })
        assertEquals(listOf(3L, 4L), layout.past.map { it.id })
        assertEquals(listOf(5L), layout.hidden.map { it.id })
    }

    @Test
    fun `the history is published announcements, newest first`() {
        val posts = listOf(announcement(1, createdHoursAgo = 5), announcement(2, createdHoursAgo = 1), homework(3, today))
        assertEquals(listOf(2L, 1L), GroupBoardRules.announcementHistory(posts).map { it.id })
    }

    @Test
    fun `a member is shown their own rejected proposals, the staff is not`() {
        val posts = listOf(homework(1, today.plusDays(1)).copy(status = GroupPostStatus.REJECTED))
        assertEquals(1, GroupBoardRules.rejected(posts, isStaff = false, today = today).size)
        assertTrue(GroupBoardRules.rejected(posts, isStaff = true, today = today).isEmpty())
    }

    @Test
    fun `a refusal leaves the list once its pair is past`() {
        val posts = listOf(
            homework(1, today).copy(status = GroupPostStatus.REJECTED),
            homework(2, today.minusDays(1)).copy(status = GroupPostStatus.REJECTED),
        )
        assertEquals(listOf(1L), GroupBoardRules.rejected(posts, isStaff = false, today = today).map { it.id })
    }

    @Test
    fun `on a shared copy only the tick and the reminder change`() {
        val copy = TaskItem(
            clientId = "gp-7", serverId = 70, title = "Задачи 4–9", notes = "Стр. 40", due = TaskDue.OnLesson(lesson(today)),
            reminder = TaskReminder.None, completedAt = null, createdAt = now, version = 1,
            shared = TaskShared(7, 55021, "Мария", GroupRole.STAROSTA, null, emptyList(), canEdit = false),
        )
        val edited = copy.personalEditOf(copy.copy(title = "Другое", notes = null, reminder = TaskReminder.Morning, completedAt = now))
        assertEquals("Задачи 4–9", edited.title)
        assertEquals("Стр. 40", edited.notes)
        assertEquals(TaskReminder.Morning, edited.reminder)
        assertTrue(edited.isCompleted)
    }

    @Test
    fun `a personal task changes whole, and a shared one never carries over`() {
        val own = TaskItem("a", 1, "Своё", null, TaskDue.None, TaskReminder.None, null, now, 1)
        assertEquals("Новое", own.personalEditOf(own.copy(title = "Новое")).title)
        val shared = own.copy(due = TaskDue.OnLesson(lesson(today)), carryOver = true, shared = TaskShared(1, 1, null, null, null, emptyList(), false))
        assertFalse(shared.withCarryRule().carryOver)
    }

    private fun announcement(
        id: Long,
        createdHoursAgo: Long = 0,
        important: Boolean = false,
        read: Boolean = false,
        mine: Boolean = false,
        expiresAt: Instant? = null,
    ) = post(id, GroupPostKind.ANNOUNCEMENT, null).copy(
        isImportant = important,
        isRead = read,
        isMine = mine,
        expiresAt = expiresAt,
        createdAt = now.minus(Duration.ofHours(createdHoursAgo)),
    )

    private fun homework(id: Long, day: LocalDate) = post(id, GroupPostKind.HOMEWORK, lesson(day))

    private fun post(id: Long, kind: GroupPostKind, lesson: TaskLessonLink?) = GroupPost(
        id = id, clientId = "c-$id", groupId = 55021, kind = kind, status = GroupPostStatus.PUBLISHED, title = "Пост $id",
        body = null, subgroup = null, lesson = lesson, isImportant = false, expiresAt = null, author = null, proposedBy = null,
        attachments = emptyList(), isRead = false, isHidden = false, canEdit = false, canDelete = false, isMine = false,
        readCount = null, audienceCount = null, createdAt = now, version = 1, seq = id,
    )

    private fun lesson(day: LocalDate) = TaskLessonLink(
        groupId = 55021, groupName = "ИКПИ-31", day = day, pairNumber = "2", subject = "Матан", type = "Лекция",
        timeStart = "10:45", timeEnd = "12:20", room = null, teacher = null,
        startsAt = day.atTime(10, 45).atZone(UniversityZone).toInstant(), state = TaskLessonLink.State.OK, movedFrom = null,
    )
}

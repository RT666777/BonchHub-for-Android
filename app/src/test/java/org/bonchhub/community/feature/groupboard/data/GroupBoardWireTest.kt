package org.bonchhub.community.feature.groupboard.data

import org.bonchhub.community.feature.groupboard.domain.GroupPostKind
import org.bonchhub.community.feature.groupboard.domain.GroupPostStatus
import org.bonchhub.community.feature.groupboard.domain.GroupRole
import org.bonchhub.community.feature.tasks.data.TaskDto
import org.bonchhub.community.feature.tasks.data.TaskLessonDto
import org.bonchhub.community.feature.tasks.data.toDomain
import org.bonchhub.community.feature.tasks.data.TaskSharedDto
import org.bonchhub.community.feature.tasks.domain.TaskLessonLink
import org.bonchhub.community.testing.wirePayload
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class GroupBoardWireTest {
    private val snapshot = wirePayload(GroupPostsSnapshotDto.serializer(), "group_posts_snapshot.json")
    private val overview = wirePayload(GroupOverviewDto.serializer(), "group_overview.json").toDomain()

    @Test
    fun `the overview names the group, the role and who publishes`() {
        assertEquals(55021L, overview.group?.id)
        assertEquals("ИКПИ-31", overview.group?.name)
        assertTrue(overview.isStaff)
        assertEquals("Мария Иванова", overview.starosta?.name)
        assertEquals(listOf("Вера Смирнова"), overview.assistants.map { it.name })
        assertEquals(2, overview.subgroup)
    }

    @Test
    fun `no cabinet is no group, and the section is closed`() {
        val none = wirePayload(GroupOverviewDto.serializer(), "group_overview.json").copy(group = null).toDomain()
        assertNull(none.group)
    }

    @Test
    fun `a homework is read with its pair started at the server's moment`() {
        val post = snapshot.posts[0].toDomain()!!
        assertEquals(GroupPostKind.HOMEWORK, post.kind)
        assertEquals(GroupPostStatus.PUBLISHED, post.status)
        val lesson = post.lesson!!
        assertEquals(LocalDate.of(2026, 10, 19), lesson.day)
        assertEquals(Instant.parse("2026-10-19T07:45:00Z"), lesson.startsAt)
        assertEquals(TaskLessonLink.State.OK, lesson.state)
        assertEquals(18, post.readCount)
        assertEquals(25, post.audienceCount)
        assertEquals(Instant.parse("2026-10-17T15:02:11.123456Z"), post.createdAt)
    }

    @Test
    fun `attachments keep their kind, their order and their private addresses`() {
        val attachments = snapshot.posts[0].toDomain()!!.attachments
        assertEquals(listOf(3L, 4L), attachments.map { it.id })
        assertTrue(attachments[0].isPhoto)
        assertFalse(attachments[1].isPhoto)
        assertEquals("https://api.example/group/uploads/3/preview", attachments[0].previewUrl)
        assertEquals("Методичка.pdf", attachments[1].fileName)
    }

    @Test
    fun `an announcement keeps its subgroup, its deadline and its author's role`() {
        val post = snapshot.posts[1].toDomain()!!
        assertTrue(post.isAnnouncement && post.isImportant)
        assertEquals(2, post.subgroup)
        assertEquals(Instant.parse("2026-10-24T21:00:00Z"), post.expiresAt)
        assertEquals(GroupRole.ASSISTANT, post.author?.role)
        assertEquals("Вера", post.author?.firstName)
        assertEquals("513 на ремонте. Методички с собой.", post.bannerPreview)
    }

    @Test
    fun `a tombstone and an unknown kind are not posts`() {
        assertNull(snapshot.posts[3].toDomain())
        assertNull(snapshot.posts[4].toDomain())
    }

    @Test
    fun `the personal marks of the snapshot are laid over the posts`() {
        val marked = applyPersonalMarks(
            posts = mergePosts(emptyList(), snapshot.posts, full = true),
            readIds = snapshot.readIds!!.toSet(),
            hiddenIds = snapshot.hiddenIds!!.toSet(),
            pendingReads = emptySet(),
        ).associateBy { it.id }
        assertEquals(true, marked[5]?.isRead)
        assertEquals(true, marked[3]?.isHidden)
        assertEquals(false, marked[7]?.isHidden)
    }

    @Test
    fun `a full snapshot keeps only what it carries and skips what it cannot read`() {
        val known = listOf(snapshot.posts[0].copy(id = 100))
        val merged = mergePosts(known, snapshot.posts, full = true).map { it.id }
        assertEquals(listOf(7L, 5L, 3L), merged)
    }

    @Test
    fun `a delta replaces by version, removes by tombstone and keeps what it cannot read`() {
        val known = mergePosts(emptyList(), snapshot.posts, full = true)
        val older = snapshot.posts[0].copy(title = "старое", version = 2)
        val newer = snapshot.posts[1].copy(title = "Новое", version = 2)
        val tombstone = GroupPostDto(id = 3, deleted = true, version = 3, seq = 50)
        val unreadable = snapshot.posts[1].copy(kind = "poll", version = 9)
        val merged = mergePosts(known, listOf(older, newer, tombstone, unreadable), full = false).associateBy { it.id }
        assertEquals("Задачи 4–9", merged[7]?.title)
        assertEquals("Новое", merged[5]?.title)
        assertNull(merged[3])
    }

    @Test
    fun `a read still on its way survives a snapshot composed before it landed`() {
        val marked = applyPersonalMarks(
            posts = listOf(snapshot.posts[1].copy(isRead = false)),
            readIds = emptySet(),
            hiddenIds = emptySet(),
            pendingReads = setOf(5L),
        )
        assertEquals(true, marked.single().isRead)
    }

    @Test
    fun `a post's body says null where a text, a pair or a deadline was cleared`() {
        val body = groupPostBody(
            GroupPostDraft(
                kind = GroupPostKind.ANNOUNCEMENT,
                title = "Сбор",
                body = null,
                subgroup = 0,
                lesson = null,
                isImportant = true,
                expiresAt = null,
                attachmentIds = listOf(4, 3),
            ),
            clientId = "c-1",
        )
        assertEquals("c-1", body["clientId"]!!.jsonPrimitive.content)
        assertEquals("announcement", body["kind"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, body["body"])
        assertEquals(JsonNull, body["lesson"])
        assertEquals(JsonNull, body["expiresAt"])
        assertEquals("true", body["isImportant"]!!.jsonPrimitive.content)
        assertEquals(listOf("4", "3"), (body["attachmentIds"] as JsonArray).map { it.jsonPrimitive.content })
    }

    @Test
    fun `an edit sends no kind and no client id, and homework sends no importance`() {
        val lesson = snapshot.posts[0].toDomain()!!.lesson
        val body = groupPostBody(
            GroupPostDraft(GroupPostKind.HOMEWORK, "Задачи", "Стр. 40", 1, lesson, isImportant = true, expiresAt = null, attachmentIds = emptyList()),
        )
        assertFalse("clientId" in body)
        assertFalse("kind" in body)
        assertFalse("isImportant" in body)
        assertFalse("expiresAt" in body)
        assertEquals("2026-10-19", (body["lesson"] as JsonObject)["date"]!!.jsonPrimitive.content)
    }

    @Test
    fun `a rejection says only that`() {
        assertEquals(setOf("approve"), resolveOnlyBody(approve = false).keys)
    }

    @Test
    fun `a copy of the group's homework is read with who set it`() {
        val dto = TaskDto(
            id = 70,
            clientId = "gp-7",
            title = "Задачи 4–9",
            dueKind = "lesson",
            dueAt = "2026-10-19T07:45:00Z",
            lesson = TaskLessonDto(groupId = 55021, date = "2026-10-19", pairNumber = "2", subject = "Матан", timeStart = "10:45"),
            carryOver = true,
            version = 1,
            shared = TaskSharedDto(postId = 7, groupId = 55021, authorName = "Мария", authorRole = "starosta", subgroup = 2, canEdit = false),
        )
        val task = dto.toDomain()!!
        assertEquals(7L, task.shared?.postId)
        assertEquals(2, task.shared?.subgroup)
        assertFalse(task.carryOver)
    }

    @Test
    fun `a personal task stays personal on a server before the group board`() {
        val dto = TaskDto(id = 1, clientId = "a", title = "Своё", version = 1)
        assertNull(dto.toDomain()!!.shared)
    }
}

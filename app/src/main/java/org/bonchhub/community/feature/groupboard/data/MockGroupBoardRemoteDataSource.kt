package org.bonchhub.community.feature.groupboard.data

import org.bonchhub.community.core.datastore.UserPreferencesRepository
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.groupboard.domain.GroupAttachment
import org.bonchhub.community.feature.groupboard.domain.GroupPostKind
import org.bonchhub.community.feature.groupboard.domain.GroupPostStatus
import org.bonchhub.community.feature.groupboard.domain.GroupRole
import org.bonchhub.community.feature.tasks.data.MockTasksRemoteDataSource
import org.bonchhub.community.feature.tasks.data.TaskLessonDto
import org.bonchhub.community.feature.tasks.data.TaskSharedDto
import org.bonchhub.community.feature.tasks.data.formatMoment
import org.bonchhub.community.feature.tasks.data.parseMoment
import org.bonchhub.community.feature.tasks.data.toWire
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MockGroupBoardRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val groups: UserPreferencesRepository,
    private val tasks: MockTasksRemoteDataSource,
    private val clock: AppClock,
) : GroupBoardRemoteDataSource {
    override val isLive: Boolean = false

    private class Row(var post: GroupPostDto, var deleted: Boolean = false)

    private val mutex = Mutex()
    private val rows = LinkedHashMap<Long, Row>()
    private val read = mutableSetOf<Long>()
    private val hidden = mutableSetOf<Long>()
    private val assistants = linkedMapOf<String, String>()
    private var subgroup: Int? = null
    private var seq = 0L
    private var nextId = 100L
    private var nextUpload = 500L
    private var seeded = false
    private val uploads = mutableMapOf<Long, GroupAttachmentDto>()

    private lateinit var me: GroupPersonDto
    private var groupId = 0L
    private var groupName: String? = null
    private var classmates: List<GroupMemberDto> = emptyList()

    override suspend fun overview(): GroupOverviewDto {
        university.simulateNetworkLatency()
        return mutex.withLock {
            seedIfNeeded()
            overviewLocked()
        }
    }

    override suspend fun posts(since: Long?, groupId: Long?): GroupPostsSnapshotDto {
        university.simulateNetworkLatency()
        return mutex.withLock {
            seedIfNeeded()
            val from = since?.takeIf { it <= seq }
            val selected = rows.values
                .filter { if (from != null) it.post.seq > from else !it.deleted }
                .sortedBy { it.post.seq }
                .map(::dto)
            GroupPostsSnapshotDto(
                groupId = this.groupId,
                posts = selected,
                cursor = seq,
                full = from == null,
                readIds = read.toList(),
                hiddenIds = hidden.toList(),
            )
        }
    }

    override suspend fun lessonHomework(date: String, pairNumber: String): List<GroupPostDto> = mutex.withLock {
        rows.values.filter {
            !it.deleted && it.post.kind == GroupPostKind.HOMEWORK.wireName &&
                it.post.status == GroupPostStatus.PUBLISHED.wireName &&
                it.post.lesson?.date == date && it.post.lesson?.pairNumber == pairNumber
        }.map(::dto)
    }

    override suspend fun create(body: JsonObject): GroupPostDto {
        university.simulateNetworkLatency()
        return mutex.withLock {
            seedIfNeeded()
            val clientId = body.string("clientId") ?: throw GroupBoardException.Refused("client_id_required", null)
            rows.values.firstOrNull { it.post.clientId == clientId }?.let { return@withLock dto(it) }
            val kind = body.string("kind")
            val title = body.string("title")?.trim().orEmpty()
            if (title.isEmpty()) throw GroupBoardException.Refused("title_required", "Напишите заголовок.")
            if (kind == GroupPostKind.HOMEWORK.wireName && body["lesson"] !is JsonObject) {
                throw GroupBoardException.Refused("lesson_required", "Выберите пару — задание всегда к паре.")
            }
            val post = GroupPostDto(
                id = nextId++,
                clientId = clientId,
                groupId = groupId,
                kind = kind,
                status = GroupPostStatus.PUBLISHED.wireName,
                title = "",
                author = me,
                isMine = true,
                isRead = true,
                canEdit = true,
                canDelete = true,
                createdAt = formatMoment(clock.instant()),
                version = 1,
            ).applying(body)
            val row = Row(post.copy(seq = ++seq))
            rows[post.id] = row
            layOut(row)
            body["sourceTaskId"]?.jsonPrimitive?.longOrNull?.let { tasks.deleteForSharing(it) }
            dto(row)
        }
    }

    override suspend fun update(postId: Long, body: JsonObject): GroupPostDto {
        university.simulateNetworkLatency()
        return mutex.withLock {
            val row = rows[postId]?.takeUnless { it.deleted } ?: throw GroupBoardException.NotFound()
            row.post = row.post.applying(body).copy(version = row.post.version + 1, seq = ++seq)
            layOut(row)
            dto(row)
        }
    }

    override suspend fun delete(postId: Long) {
        university.simulateNetworkLatency()
        mutex.withLock {
            val row = rows[postId]?.takeUnless { it.deleted } ?: throw GroupBoardException.NotFound()
            row.deleted = true
            row.post = row.post.copy(version = row.post.version + 1, seq = ++seq)
            tasks.removeSharedCopy(postId)
        }
    }

    override suspend fun resolve(postId: Long, body: JsonObject): GroupPostDto {
        university.simulateNetworkLatency()
        return mutex.withLock {
            val row = rows[postId]?.takeUnless { it.deleted } ?: throw GroupBoardException.NotFound()
            if (row.post.status != GroupPostStatus.PROPOSED.wireName) {
                throw GroupBoardException.Refused("already_resolved", "Предложение уже рассмотрено.")
            }
            val approve = body["approve"]?.jsonPrimitive?.booleanOrNull == true
            var post = if ("title" in body) row.post.applying(body) else row.post
            post = post.copy(
                status = if (approve) GroupPostStatus.PUBLISHED.wireName else GroupPostStatus.REJECTED.wireName,
                author = if (approve) me else post.author,
                isMine = if (approve) true else post.isMine,
                version = post.version + 1,
                seq = ++seq,
            )
            row.post = post
            if (approve) layOut(row) else row.deleted = true
            dto(row)
        }
    }

    override suspend fun markRead(ids: List<Long>) {
        university.simulateNetworkLatency()
        mutex.withLock { read += ids }
    }

    override suspend fun restore(postId: Long): GroupPostDto {
        university.simulateNetworkLatency()
        return mutex.withLock {
            val row = rows[postId]?.takeUnless { it.deleted } ?: throw GroupBoardException.NotFound()
            hidden -= postId
            layOut(row)
            dto(row)
        }
    }

    override suspend fun setSubgroup(subgroup: Int?): GroupOverviewDto {
        university.simulateNetworkLatency()
        return mutex.withLock {
            this.subgroup = subgroup?.takeIf { it in 1..4 }
            overviewLocked()
        }
    }

    override suspend fun members(): List<GroupMemberDto> {
        university.simulateNetworkLatency()
        return mutex.withLock {
            classmates.map { member -> member.copy(role = if (member.userId in assistants) GroupRole.ASSISTANT else null) }
        }
    }

    override suspend fun setAssistant(userId: String, isAssistant: Boolean): GroupOverviewDto {
        university.simulateNetworkLatency()
        return mutex.withLock {
            if (isAssistant) {
                if (assistants.size >= MAX_ASSISTANTS && userId !in assistants) {
                    throw GroupBoardException.Refused("too_many_assistants", "Помощников может быть не больше двух.")
                }
                val member = classmates.firstOrNull { it.userId == userId }
                    ?: throw GroupBoardException.Refused("assistant_invalid", "Этого человека нет в группе.")
                assistants[userId] = member.name
            } else {
                assistants -= userId
            }
            overviewLocked()
        }
    }

    override suspend fun upload(bytes: ByteArray, fileName: String, mimeType: String): GroupAttachmentDto {
        university.simulateNetworkLatency()
        return mutex.withLock {
            val id = nextUpload++
            val isPhoto = mimeType.startsWith("image/")
            GroupAttachmentDto(
                id = id,
                kind = if (isPhoto) GroupAttachment.KIND_PHOTO else GroupAttachment.KIND_FILE,
                fileName = fileName,
                size = bytes.size.toLong(),
                mimeType = mimeType,
                url = "",
            ).also { uploads[id] = it }
        }
    }

    suspend fun hideCopy(postId: Long) = mutex.withLock { hidden += postId }

    private fun overviewLocked(): GroupOverviewDto = GroupOverviewDto(
        group = GroupRefDto(groupId, groupName),
        role = GroupRole.STAROSTA,
        subgroup = subgroup,
        staff = listOf(GroupStaffDto(me.userId, me.name, GroupRole.STAROSTA, "admin")) +
            assistants.map { (id, name) -> GroupStaffDto(id, name, GroupRole.ASSISTANT, "starosta") },
        memberCount = classmates.size + 1,
        canPublish = true,
        canManageAssistants = true,
        maxAssistants = MAX_ASSISTANTS,
    )

    private fun dto(row: Row): GroupPostDto {
        val post = row.post
        if (row.deleted) return GroupPostDto(id = post.id, version = post.version, seq = post.seq, deleted = true)
        val published = post.status == GroupPostStatus.PUBLISHED.wireName
        val audience = classmates.size
        return post.copy(
            isRead = post.isMine == true || post.id in read,
            isHidden = post.id in hidden,
            readCount = if (published) readCountOf(post, audience) else null,
            audienceCount = if (published) audience else null,
        )
    }

    private fun readCountOf(post: GroupPostDto, audience: Int): Int {
        val created = parseMoment(post.createdAt) ?: return 0
        val hours = Duration.between(created, clock.instant()).toHours().coerceAtLeast(0)
        return (audience * minOf(1.0, 0.25 + hours / 30.0)).toInt().coerceIn(0, audience)
    }

    private suspend fun layOut(row: Row) {
        val post = row.post
        if (post.kind != GroupPostKind.HOMEWORK.wireName) return
        if (row.deleted || post.status != GroupPostStatus.PUBLISHED.wireName || post.id in hidden) {
            tasks.removeSharedCopy(post.id)
            return
        }
        val lesson = post.lesson ?: return
        tasks.upsertSharedCopy(
            postId = post.id,
            title = post.title.orEmpty(),
            notes = post.body,
            lesson = lesson,
            shared = TaskSharedDto(
                postId = post.id,
                groupId = groupId,
                authorName = post.author?.name,
                authorRole = post.author?.role,
                subgroup = post.subgroup,
                attachments = post.attachments,
                canEdit = post.canEdit,
            ),
        )
    }

    private fun GroupPostDto.applying(body: JsonObject): GroupPostDto {
        var post = this
        body.string("title")?.let { post = post.copy(title = it.trim()) }
        if ("body" in body) post = post.copy(body = body.string("body")?.trim()?.ifEmpty { null })
        body["subgroup"]?.jsonPrimitive?.intOrNull?.let { post = post.copy(subgroup = it.takeIf { n -> n in 1..4 }) }
        if ("lesson" in body) post = post.copy(lesson = (body["lesson"] as? JsonObject)?.lesson())
        body["isImportant"]?.jsonPrimitive?.booleanOrNull?.let { post = post.copy(isImportant = it) }
        if ("expiresAt" in body) post = post.copy(expiresAt = body.string("expiresAt"))
        (body["attachmentIds"] as? JsonArray)?.let { ids ->
            val wanted = ids.mapNotNull { it.jsonPrimitive.longOrNull }
            val known = (post.attachments.orEmpty() + uploads.values).associateBy { it.id }
            post = post.copy(attachments = wanted.mapNotNull(known::get))
        }
        return post
    }

    private fun JsonObject.lesson(): TaskLessonDto? {
        val groupId = this["groupId"]?.jsonPrimitive?.longOrNull ?: return null
        return TaskLessonDto(
            groupId = groupId,
            groupName = string("groupName"),
            date = string("date") ?: return null,
            pairNumber = string("pairNumber"),
            subject = string("subject") ?: return null,
            type = string("type"),
            timeStart = string("timeStart") ?: return null,
            timeEnd = string("timeEnd"),
            room = string("room"),
            teacher = string("teacher"),
        )
    }

    private suspend fun seedIfNeeded() {
        if (seeded) return
        seeded = true
        val catalog = university.catalog()
        val student = catalog.studentProfile(catalog.demoStudent)
        me = GroupPersonDto(student.userId, student.fullName, GroupRole.STAROSTA)
        val group = groups.selectedGroup.first()
        groupId = group?.id?.toLongOrNull() ?: DEMO_GROUP_ID
        groupName = group?.name
        classmates = catalog.students.filter { it != catalog.demoStudent }.take(CLASSMATES).map { name ->
            val profile = catalog.studentProfile(name)
            GroupMemberDto(profile.userId, profile.fullName)
        }
        val assistant = classmates.firstOrNull()
        assistant?.let { assistants[it.userId] = it.name }
        val proposer = classmates.getOrNull(1)
        val assistantPerson = assistant?.let { GroupPersonDto(it.userId, it.name, GroupRole.ASSISTANT) }

        val now = clock.instant()
        val pairs = tasks.upcomingDemoLessons().map { it.toWire() }
        fun add(post: GroupPostDto) {
            val row = Row(post.copy(seq = ++seq))
            rows[post.id] = row
        }

        add(
            GroupPostDto(
                id = 1, clientId = "demo-post-1", groupId = groupId, kind = GroupPostKind.ANNOUNCEMENT.wireName,
                status = GroupPostStatus.PUBLISHED.wireName,
                title = "Завтра пары по физике в 403 аудитории",
                body = "Кафедра переносит лабораторные: 513 на ремонте до конца недели. Методички берём с собой.",
                isImportant = true, author = assistantPerson, isMine = false,
                canEdit = true, canDelete = true,
                createdAt = formatMoment(now.minus(Duration.ofHours(3))), version = 1,
            ),
        )
        add(
            GroupPostDto(
                id = 2, clientId = "demo-post-2", groupId = groupId, kind = GroupPostKind.ANNOUNCEMENT.wireName,
                status = GroupPostStatus.PUBLISHED.wireName,
                title = "Сбор на фото для выпускного альбома",
                body = "В четверг после третьей пары у главного входа. Форма одежды свободная.",
                author = me, isMine = true, canEdit = true, canDelete = true,
                createdAt = formatMoment(now.minus(Duration.ofDays(2))), version = 1,
            ),
        )
        pairs.firstOrNull()?.let { lesson ->
            add(
                GroupPostDto(
                    id = 3, clientId = "demo-post-3", groupId = groupId, kind = GroupPostKind.HOMEWORK.wireName,
                    status = GroupPostStatus.PUBLISHED.wireName,
                    title = "Задачи 4–9 из сборника",
                    body = "Стр. 40, без седьмой. Решения — в тетради, преподаватель проверяет выборочно.",
                    lesson = lesson, author = me, isMine = true, canEdit = true, canDelete = true,
                    createdAt = formatMoment(now.minus(Duration.ofHours(20))), version = 1,
                ),
            )
        }
        pairs.drop(1).firstOrNull { it.subject != pairs.first().subject }?.let { lesson ->
            add(
                GroupPostDto(
                    id = 4, clientId = "demo-post-4", groupId = groupId, kind = GroupPostKind.HOMEWORK.wireName,
                    status = GroupPostStatus.PUBLISHED.wireName,
                    title = "Подготовить отчёт по лабораторной №3",
                    body = "Шаблон титульного листа — в «Файлах группы».",
                    subgroup = 1, lesson = lesson, author = assistantPerson, isMine = false,
                    canEdit = true, canDelete = true,
                    createdAt = formatMoment(now.minus(Duration.ofHours(6))), version = 1,
                ),
            )
            add(
                GroupPostDto(
                    id = 5, clientId = "demo-post-5", groupId = groupId, kind = GroupPostKind.HOMEWORK.wireName,
                    status = GroupPostStatus.PROPOSED.wireName,
                    title = "Повторить формулы к самостоятельной",
                    body = "Сказали, что в начале пары будет летучка на 15 минут.",
                    lesson = lesson, proposedBy = proposer?.let { GroupPersonDto(it.userId, it.name, null) },
                    isMine = false, canEdit = true, canDelete = true,
                    createdAt = formatMoment(now.minus(Duration.ofMinutes(40))), version = 1,
                ),
            )
        }
        rows.values.forEach { layOut(it) }
    }

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)
        ?.takeUnless { it is JsonNull }
        ?.contentOrNull

    private companion object {
        const val MAX_ASSISTANTS = 2
        const val CLASSMATES = 23
        const val DEMO_GROUP_ID = 55021L
    }
}

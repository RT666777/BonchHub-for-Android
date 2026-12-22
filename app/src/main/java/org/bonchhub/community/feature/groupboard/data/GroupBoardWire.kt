package org.bonchhub.community.feature.groupboard.data

import org.bonchhub.community.feature.groupboard.domain.GroupAttachment
import org.bonchhub.community.feature.groupboard.domain.GroupMember
import org.bonchhub.community.feature.groupboard.domain.GroupOverview
import org.bonchhub.community.feature.groupboard.domain.GroupPerson
import org.bonchhub.community.feature.groupboard.domain.GroupPost
import org.bonchhub.community.feature.groupboard.domain.GroupPostKind
import org.bonchhub.community.feature.groupboard.domain.GroupPostStatus
import org.bonchhub.community.feature.groupboard.domain.GroupRef
import org.bonchhub.community.feature.groupboard.domain.GroupStaff
import org.bonchhub.community.feature.tasks.data.TaskLessonDto
import org.bonchhub.community.feature.tasks.data.formatMoment
import org.bonchhub.community.feature.tasks.data.parseMoment
import org.bonchhub.community.feature.tasks.data.toDomain
import org.bonchhub.community.feature.tasks.data.toWire
import org.bonchhub.community.feature.tasks.domain.TaskLessonLink
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import java.time.Instant

interface GroupBoardApi {
    @GET("group")
    suspend fun overview(): GroupOverviewDto

    @GET("group/posts")
    suspend fun posts(@Query("since") since: Long?, @Query("groupId") groupId: Long?): GroupPostsSnapshotDto

    @GET("group/posts/{id}")
    suspend fun post(@Path("id") id: Long): GroupPostDto

    @GET("group/posts/lesson")
    suspend fun lessonHomework(@Query("date") date: String, @Query("pairNumber") pairNumber: String): GroupPostListDto

    @POST("group/posts")
    suspend fun create(@Body body: JsonObject): GroupPostDto

    @PATCH("group/posts/{id}")
    suspend fun update(@Path("id") id: Long, @Body body: JsonObject): GroupPostDto

    @DELETE("group/posts/{id}")
    suspend fun delete(@Path("id") id: Long)

    @POST("group/posts/{id}/resolve")
    suspend fun resolve(@Path("id") id: Long, @Body body: JsonObject): GroupPostDto

    @POST("group/posts/read")
    suspend fun markRead(@Body body: GroupReadRequest)

    @POST("group/posts/{id}/restore")
    suspend fun restore(@Path("id") id: Long): GroupPostDto

    @PUT("group/subgroup")
    suspend fun setSubgroup(@Body body: GroupSubgroupRequest): GroupOverviewDto

    @GET("group/members")
    suspend fun members(): GroupMembersDto

    @PUT("group/staff/{userId}")
    suspend fun addAssistant(@Path("userId") userId: String): GroupOverviewDto

    @DELETE("group/staff/{userId}")
    suspend fun removeAssistant(@Path("userId") userId: String): GroupOverviewDto

    @Multipart
    @POST("group/uploads")
    suspend fun upload(@Part file: MultipartBody.Part, @Part("fileName") fileName: RequestBody): GroupAttachmentDto
}

@Serializable
data class GroupRefDto(val id: Long, val name: String? = null)

@Serializable
data class GroupStaffDto(val userId: String, val name: String = "", val role: String = "", val source: String? = null)

@Serializable
data class GroupOverviewDto(
    val group: GroupRefDto? = null,
    val role: String? = null,
    val subgroup: Int? = null,
    val staff: List<GroupStaffDto> = emptyList(),
    val memberCount: Int = 0,
    val canPublish: Boolean = false,
    val canManageAssistants: Boolean = false,
    val maxAssistants: Int = 2,
)

@Serializable
data class GroupPersonDto(val userId: String, val name: String = "", val role: String? = null)

@Serializable
data class GroupAttachmentDto(
    val id: Long,
    val kind: String = GroupAttachment.KIND_FILE,
    val fileName: String = "",
    val size: Long = 0,
    val mimeType: String? = null,
    val url: String = "",
    val previewUrl: String? = null,
    val width: Int? = null,
    val height: Int? = null,
)

@Serializable
data class GroupPostDto(
    val id: Long,
    val clientId: String? = null,
    val groupId: Long? = null,
    val kind: String? = null,
    val status: String? = null,
    val title: String? = null,
    val body: String? = null,
    val subgroup: Int? = null,
    val lesson: TaskLessonDto? = null,
    val dueAt: String? = null,
    val isImportant: Boolean? = null,
    val expiresAt: String? = null,
    val author: GroupPersonDto? = null,
    val proposedBy: GroupPersonDto? = null,
    val attachments: List<GroupAttachmentDto>? = null,
    val isRead: Boolean? = null,
    val isHidden: Boolean? = null,
    val canEdit: Boolean? = null,
    val canDelete: Boolean? = null,
    val isMine: Boolean? = null,
    val readCount: Int? = null,
    val audienceCount: Int? = null,
    val createdAt: String? = null,
    val version: Int = 0,
    val seq: Long = 0,
    val deleted: Boolean = false,
)

@Serializable
data class GroupPostsSnapshotDto(
    val groupId: Long,
    val posts: List<GroupPostDto> = emptyList(),
    val cursor: Long,
    val full: Boolean,
    val readIds: List<Long>? = null,
    val hiddenIds: List<Long>? = null,
)

@Serializable
data class GroupPostListDto(val posts: List<GroupPostDto> = emptyList())

@Serializable
data class GroupMemberDto(val userId: String, val name: String = "", val avatarUrl: String? = null, val role: String? = null)

@Serializable
data class GroupMembersDto(val members: List<GroupMemberDto> = emptyList())

@Serializable
data class GroupReadRequest(val ids: List<Long>)

@Serializable
data class GroupSubgroupRequest(val subgroup: Int)

@Serializable
data class GroupFrameDto(val type: String, val postId: Long? = null, val seq: Long? = null)

fun GroupOverviewDto.toDomain() = GroupOverview(
    group = group?.let { GroupRef(it.id, it.name?.trim()?.ifEmpty { null }) },
    role = role,
    subgroup = subgroup?.takeIf { it in 1..MAX_SUBGROUP },
    staff = staff.map { GroupStaff(it.userId, it.name.trim(), it.role, it.source) },
    memberCount = memberCount.coerceAtLeast(0),
    canPublish = canPublish,
    canManageAssistants = canManageAssistants,
    maxAssistants = maxAssistants,
)

fun GroupAttachmentDto.toDomain() = GroupAttachment(
    id = id,
    kind = kind,
    fileName = fileName.ifBlank { DEFAULT_FILE_NAME },
    size = size,
    mimeType = mimeType,
    url = url,
    previewUrl = previewUrl,
    width = width,
    height = height,
)

fun GroupMemberDto.toDomain() = GroupMember(userId, name.trim(), avatarUrl, role)

private fun GroupPersonDto.toDomain() = GroupPerson(userId, name.trim(), role)

fun GroupPostDto.toDomain(): GroupPost? {
    if (deleted) return null
    val title = title ?: return null
    val groupId = groupId ?: return null
    val kind = GroupPostKind.of(kind) ?: return null
    val status = GroupPostStatus.of(status) ?: return null
    return GroupPost(
        id = id,
        clientId = clientId ?: "post-$id",
        groupId = groupId,
        kind = kind,
        status = status,
        title = title,
        body = body?.takeIf(String::isNotBlank),
        subgroup = subgroup?.takeIf { it in 1..MAX_SUBGROUP },
        lesson = lesson?.toDomain(serverStart = parseMoment(dueAt)),
        isImportant = isImportant == true,
        expiresAt = parseMoment(expiresAt),
        author = author?.toDomain(),
        proposedBy = proposedBy?.toDomain(),
        attachments = attachments.orEmpty().map(GroupAttachmentDto::toDomain),
        isRead = isRead == true,
        isHidden = isHidden == true,
        canEdit = canEdit == true,
        canDelete = canDelete == true,
        isMine = isMine == true,
        readCount = readCount,
        audienceCount = audienceCount,
        createdAt = parseMoment(createdAt) ?: Instant.EPOCH,
        version = version,
        seq = seq,
    )
}

data class GroupPostDraft(
    val kind: GroupPostKind,
    val title: String,
    val body: String?,
    val subgroup: Int,
    val lesson: TaskLessonLink?,
    val isImportant: Boolean,
    val expiresAt: Instant?,
    val attachmentIds: List<Long>,
)

fun groupPostBody(
    draft: GroupPostDraft,
    clientId: String? = null,
    sourceTaskId: Long? = null,
    approve: Boolean? = null,
): JsonObject = buildJsonObject {
    if (clientId != null) {
        put("clientId", clientId)
        put("kind", draft.kind.wireName)
    }
    put("title", draft.title)
    put("body", draft.body)
    put("subgroup", draft.subgroup)
    val lesson = draft.lesson?.toWire()
    if (lesson == null) {
        put("lesson", JsonNull)
    } else {
        putJsonObject("lesson") {
            put("groupId", lesson.groupId)
            put("groupName", lesson.groupName)
            put("date", lesson.date)
            put("pairNumber", lesson.pairNumber)
            put("subject", lesson.subject)
            put("type", lesson.type)
            put("timeStart", lesson.timeStart)
            put("timeEnd", lesson.timeEnd)
            put("room", lesson.room)
            put("teacher", lesson.teacher)
        }
    }
    if (draft.kind == GroupPostKind.ANNOUNCEMENT) {
        put("isImportant", draft.isImportant)
        put("expiresAt", draft.expiresAt?.let(::formatMoment))
    }
    put("attachmentIds", JsonArray(draft.attachmentIds.map(::JsonPrimitive)))
    if (sourceTaskId != null) put("sourceTaskId", sourceTaskId)
    if (approve != null) put("approve", approve)
}

fun resolveOnlyBody(approve: Boolean): JsonObject = buildJsonObject { put("approve", approve) }

private const val MAX_SUBGROUP = 4
private const val DEFAULT_FILE_NAME = "Файл"

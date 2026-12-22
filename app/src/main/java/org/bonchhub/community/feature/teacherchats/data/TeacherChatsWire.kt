package org.bonchhub.community.feature.teacherchats.data

import org.bonchhub.community.core.network.CabinetRequest
import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.feature.teacherchats.domain.MailBox
import org.bonchhub.community.feature.teacherchats.domain.TeacherLetter
import org.bonchhub.community.feature.teacherchats.domain.TeacherLetterAttachment
import org.bonchhub.community.feature.teacherchats.domain.TeacherRecipient
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

interface TeacherChatsApi {
    @POST("get_messages")
    suspend fun inbox(@Body request: CabinetRequest): SutMessagesResponseDto

    @POST("get_sent_messages")
    suspend fun outbox(@Body request: CabinetRequest): SutMessagesResponseDto

    @POST("get_message_detail")
    suspend fun detail(@Body request: MessageDetailRequest): MessageDetailDto

    @POST("get_teacher_message_recipients")
    suspend fun recipients(@Body request: CabinetRequest): TeacherRecipientsDto

    @POST("get_group_files")
    suspend fun groupFiles(@Body request: CabinetRequest): GroupFilesDto
}

interface TeacherLetterApi {
    @Multipart
    @POST("send_teacher_message")
    suspend fun send(
        @Part("user_id") userId: RequestBody,
        @Part("recipient_id") recipientId: RequestBody,
        @Part("title") title: RequestBody,
        @Part("message_text") messageText: RequestBody,
        @Part files: List<MultipartBody.Part>,
    )
}

@Serializable
data class MessageDetailRequest(
    @SerialName("user_id") val userId: String,
    @SerialName("message_id") val messageId: String,
    val box: String,
)

@Serializable
data class SutMessagesResponseDto(
    val messages: List<SutMessageDto> = emptyList(),
    @SerialName("is_cached") val isCached: Boolean? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
)

@Serializable
data class SutMessageDto(
    val id: String = "",
    val date: String = "",
    val time: String = "",
    val subject: String = "",
    val sender: String = "",
    val fileName: String? = null,
    val fileLink: String? = null,
    val content: String? = null,
    val files: List<SutMessageAttachmentDto>? = null,
)

@Serializable
data class SutMessageAttachmentDto(
    @SerialName("file_name") val fileName: String = "",
    @SerialName("file_url") val fileUrl: String? = null,
)

@Serializable
data class MessageDetailDto(val annotation: String = "")

@Serializable
data class TeacherRecipientsDto(val recipients: List<TeacherRecipientDto> = emptyList())

@Serializable
data class TeacherRecipientDto(val id: String = "", val name: String = "")

@Serializable
data class GroupFilesDto(
    @SerialName("group_name") val groupName: String? = null,
    val files: List<GroupFileEntryDto> = emptyList(),
    @SerialName("is_cached") val isCached: Boolean? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
)

@Serializable
data class GroupFileEntryDto(
    val id: String = "",
    val sender: String = "",
    val date: String = "",
    val time: String = "",
    val subject: String = "",
    val message: String = "",
    @SerialName("message_markdown") val messageMarkdown: String? = null,
    @SerialName("is_read") val isRead: Boolean = false,
    val files: List<GroupFileAttachmentDto> = emptyList(),
)

@Serializable
data class GroupFileAttachmentDto(
    @SerialName("file_name") val fileName: String = "",
    @SerialName("file_url") val fileUrl: String = "",
)

fun SutMessageDto.toDomain(box: MailBox, body: String?): TeacherLetter = TeacherLetter(
    id = id,
    box = box,
    subject = subject.trim(),
    senderName = sender.trim(),
    body = (body ?: content)?.trim()?.takeIf { it.isNotEmpty() },
    sentAt = parseCabinetTimestamp(date, time),
    rawDate = date,
    rawTime = time,
    attachments = (files ?: listOf(SutMessageAttachmentDto(fileName.orEmpty(), fileLink)))
        .mapNotNull { it.toDomain() },
)

private fun SutMessageAttachmentDto.toDomain(): TeacherLetterAttachment? {
    val name = fileName.trim().takeIf { it.isNotEmpty() }
    val rawUrl = fileUrl.orEmpty().trim()
    if (name == null && rawUrl.isEmpty()) return null
    val url = resolveCabinetFileUrl(rawUrl)
    val fallbackName = url?.toHttpUrl()?.pathSegments?.lastOrNull()?.takeIf { it.isNotBlank() }
    return TeacherLetterAttachment(fileName = name ?: fallbackName, fileUrl = url)
}

fun TeacherRecipientDto.toDomain(): TeacherRecipient = TeacherRecipient(id = id, name = name.trim())

fun parseCabinetTimestamp(date: String, time: String): Instant? {
    val day = cabinetDateOf(date) ?: return null
    val moment = cabinetTimeOf(time) ?: LocalTime.MIDNIGHT
    return day.atTime(moment).atZone(UniversityZone).toInstant()
}

private fun cabinetDateOf(raw: String): LocalDate? {
    val parts = numbersOf(raw, DateSeparators)?.takeIf { it.size == 3 } ?: return null
    val (day, month, year) = if (parts[0] > MAX_DAY_OF_MONTH) {
        Triple(parts[2], parts[1], parts[0])
    } else {
        Triple(parts[0], parts[1], parts[2])
    }
    return runCatching { LocalDate.of(year, month, day) }.getOrNull()
}

private fun cabinetTimeOf(raw: String): LocalTime? {
    val parts = numbersOf(raw, TimeSeparators)?.takeIf { it.size == 2 || it.size == 3 } ?: return null
    return runCatching { LocalTime.of(parts[0], parts[1], parts.getOrElse(2) { 0 }) }.getOrNull()
}

private fun numbersOf(raw: String, separators: CharArray): List<Int>? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    return trimmed.split(*separators).map { it.toIntOrNull() ?: return null }
}

private val DateSeparators = charArrayOf('-', '.', '/')
private val TimeSeparators = charArrayOf(':', '.')
private const val MAX_DAY_OF_MONTH = 31

fun resolveCabinetFileUrl(raw: String): String? {
    val trimmed = raw.trim().replace("&amp;", "&")
    if (trimmed.isEmpty()) return null
    return CabinetOrigin.resolve(trimmed)?.toString()
}

private val CabinetOrigin = "https://lk.sut.ru/".toHttpUrl()

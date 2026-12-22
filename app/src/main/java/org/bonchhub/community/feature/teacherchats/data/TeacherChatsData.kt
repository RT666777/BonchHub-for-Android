package org.bonchhub.community.feature.teacherchats.data

import androidx.compose.runtime.Immutable
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.lkdirect.LkAccess
import org.bonchhub.community.core.lkdirect.LkCredentials
import org.bonchhub.community.core.lkdirect.LkDirectCabinet
import org.bonchhub.community.core.lkdirect.LkDirectException
import org.bonchhub.community.core.lkdirect.LkFileLink
import org.bonchhub.community.core.lkdirect.LkGroupFileEntry
import org.bonchhub.community.core.lkdirect.LkMessage
import org.bonchhub.community.core.lkdirect.LkPageParsers
import org.bonchhub.community.core.lkdirect.LkRequestKind
import org.bonchhub.community.core.network.CabinetRequest
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.teacherchats.domain.MailBox
import org.bonchhub.community.feature.teacherchats.domain.TeacherLetter
import org.bonchhub.community.feature.teacherchats.domain.TeacherRecipient
import org.bonchhub.community.feature.teacherchats.domain.TeacherReference
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class TeacherMailboxDto(
    val inbox: List<SutMessageDto> = emptyList(),
    val outbox: List<SutMessageDto> = emptyList(),
    val recipients: List<TeacherRecipientDto> = emptyList(),
)

@Immutable
data class TeacherMailbox(
    val inbox: List<TeacherLetter>,
    val outbox: List<TeacherLetter>,
    val recipients: List<TeacherRecipient>,
)

fun TeacherMailboxDto.toDomain(): TeacherMailbox = TeacherMailbox(
    inbox = inbox.map { it.toDomain(MailBox.INBOX, body = null) },
    outbox = outbox.map { it.toDomain(MailBox.OUTBOX, body = null) },
    recipients = recipients.map { it.toDomain() },
)

@Serializable
data class LetterBodiesDto(val bodies: Map<String, String> = emptyMap())

val ALLOWED_ATTACHMENT_EXTENSIONS = setOf(
    "doc", "docx", "rtf", "jpg", "jpeg", "png", "pdf", "xls", "xlsx", "txt",
)

const val MAX_ATTACHMENT_BYTES = 5L * 1024 * 1024

const val MAX_CACHED_BODIES = 300

@Immutable
data class TeacherAttachment(
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray,
) {
    override fun equals(other: Any?): Boolean = this === other ||
        (other is TeacherAttachment && fileName == other.fileName && bytes.contentEquals(other.bytes))

    override fun hashCode(): Int = 31 * fileName.hashCode() + bytes.contentHashCode()
}

enum class AttachmentProblem { EXTENSION, TOO_LARGE }

fun attachmentProblem(fileName: String, sizeBytes: Long): AttachmentProblem? {
    val extension = fileName.substringAfterLast('.', "").lowercase()
    return when {
        extension !in ALLOWED_ATTACHMENT_EXTENSIONS -> AttachmentProblem.EXTENSION
        sizeBytes > MAX_ATTACHMENT_BYTES -> AttachmentProblem.TOO_LARGE
        else -> null
    }
}

enum class LetterProblem { NO_RECIPIENT, NO_SUBJECT, EMPTY }

fun letterProblem(
    recipientId: String?,
    subject: String,
    text: String,
    attachmentCount: Int,
): LetterProblem? = when {
    recipientId.isNullOrBlank() -> LetterProblem.NO_RECIPIENT
    subject.isBlank() -> LetterProblem.NO_SUBJECT
    text.isBlank() && attachmentCount == 0 -> LetterProblem.EMPTY
    else -> null
}

interface TeacherChatsRemoteDataSource {
    suspend fun mailbox(userId: String): TeacherMailboxDto

    suspend fun letterBody(userId: String, messageId: String, box: MailBox): String

    suspend fun send(
        userId: String,
        recipientId: String,
        title: String,
        text: String,
        attachments: List<TeacherAttachment>,
    )

    suspend fun groupFiles(userId: String, cached: GroupFilesDto?): GroupFilesDto
}

fun interface TeacherDirectoryLookup {
    suspend fun teachers(): List<TeacherReference>
}

@Singleton
class LetterBodyStore @Inject constructor(private val cache: DocumentCache) {
    private val writes = Mutex()

    suspend fun bodies(userId: String): Map<String, String> =
        cache.read(key(userId), LetterBodiesDto.serializer()) { it.bodies }.orEmpty()

    suspend fun remember(userId: String, messageId: String, box: MailBox, body: String) = writes.withLock {
        val existing = bodies(userId)
        val updated = LinkedHashMap<String, String>(existing)
        updated.remove(bodyKey(messageId, box))
        updated[bodyKey(messageId, box)] = body
        while (updated.size > MAX_CACHED_BODIES) {
            updated.remove(updated.keys.first())
        }
        cache.write(key(userId), LetterBodiesDto.serializer(), LetterBodiesDto(updated))
    }

    fun observe(userId: String) =
        cache.observe(key(userId), LetterBodiesDto.serializer()) { it.bodies }

    fun bodyKey(messageId: String, box: MailBox): String = "${box.wireName}:$messageId"

    private fun key(userId: String) = "teacher_letter_bodies:$userId"
}

@Singleton
class RetrofitTeacherChatsRemoteDataSource @Inject constructor(
    private val api: TeacherChatsApi,
    private val letters: TeacherLetterApi,
    private val access: LkAccess,
    private val cabinet: LkDirectCabinet,
    private val clock: AppClock,
) : TeacherChatsRemoteDataSource {
    override suspend fun mailbox(userId: String): TeacherMailboxDto {
        val request = CabinetRequest(userId)
        return coroutineScope {
            val inbox = async { box("messages", "in") { api.inbox(request) } }
            val outbox = async { runCatching { box("sent_messages", "out") { api.outbox(request) } }.getOrDefault(emptyList()) }
            val recipients = async {
                runCatching {
                    access.perform(
                        resource = "teacher_recipients",
                        server = { api.recipients(request).recipients },
                        phone = { credentials ->
                            cabinet.recipients(credentials).map { TeacherRecipientDto(id = it.id, name = it.name) }
                        },
                    )
                }.getOrDefault(emptyList())
            }
            TeacherMailboxDto(
                inbox = inbox.await(),
                outbox = outbox.await(),
                recipients = recipients.await(),
            )
        }
    }

    private suspend fun box(
        resource: String,
        wireName: String,
        server: suspend () -> SutMessagesResponseDto,
    ): List<SutMessageDto> = access.perform(
        resource = resource,
        server = server,
        phone = { credentials ->
            SutMessagesResponseDto(messages = cabinet.messages(credentials, wireName).map(::sutMessageOf), isCached = false)
        },
        isStale = { access.isStale(it.isCached, it.updatedAt) },
    ).messages

    override suspend fun letterBody(userId: String, messageId: String, box: MailBox): String =
        access.perform(
            resource = "message_detail",
            server = {
                api.detail(MessageDetailRequest(userId = userId, messageId = messageId, box = box.wireName))
            },
            phone = { credentials -> MessageDetailDto(annotation = cabinet.messageDetail(credentials, messageId).plain) },
        ).annotation.trim()

    override suspend fun send(
        userId: String,
        recipientId: String,
        title: String,
        text: String,
        attachments: List<TeacherAttachment>,
    ) {
        access.perform(
            resource = "send_teacher_message",
            kind = LkRequestKind.ACTION,
            server = {
                letters.send(
                    userId = userId.asFormField(),
                    recipientId = recipientId.asFormField(),
                    title = title.asFormField(),
                    messageText = text.asFormField(),
                    files = attachments.map { it.asFilePart() },
                )
            },
            phone = { credentials -> sendFromPhone(credentials, recipientId, title, text, attachments) },
        )
    }

    override suspend fun groupFiles(userId: String, cached: GroupFilesDto?): GroupFilesDto = access.perform(
        resource = "group_files",
        server = { api.groupFiles(CabinetRequest(userId)) },
        phone = { credentials -> groupFilesOf(cabinet.groupFiles(credentials), cached, clock.instant()) },
        isStale = { access.isStale(it.isCached, it.updatedAt) },
    )

    private suspend fun sendFromPhone(
        credentials: LkCredentials,
        recipientId: String,
        title: String,
        text: String,
        attachments: List<TeacherAttachment>,
    ) {
        val cleanTitle = title.trim()
        val cleanText = text.trim()
        if (cleanTitle.isEmpty()) throw LkDirectException.Rejected("Тема сообщения обязательна.")
        attachments.forEach { file ->
            when (attachmentProblem(file.fileName, file.bytes.size.toLong())) {
                AttachmentProblem.EXTENSION -> throw LkDirectException.Rejected("Недопустимое расширение файла: ${file.fileName}")
                AttachmentProblem.TOO_LARGE -> throw LkDirectException.Rejected("Файл слишком большой: ${file.fileName}. Максимум 5 MB.")
                null -> Unit
            }
        }
        if (cleanText.isEmpty() && attachments.isEmpty()) {
            throw LkDirectException.Rejected("Нужно передать текст сообщения или хотя бы один файл.")
        }
        cabinet.sendMessage(
            credentials,
            recipientId = recipientId,
            title = cleanTitle,
            text = cleanText,
            files = attachments.map { LkDirectCabinet.OutgoingFile(it.fileName, it.mimeType, it.bytes) },
        )
    }
}

internal fun sutMessageOf(message: LkMessage): SutMessageDto = SutMessageDto(
    id = message.id,
    date = message.date,
    time = message.time,
    subject = message.subject,
    sender = message.sender,
    fileName = message.fileName,
    fileLink = message.fileLink,
    content = message.content,
    files = message.files.map { SutMessageAttachmentDto(fileName = it.fileName, fileUrl = it.fileUrl) },
)

internal fun groupFilesOf(fetched: LkPageParsers.GroupFilesPage, cached: GroupFilesDto?, now: Instant): GroupFilesDto {
    val readById = HashMap<String, Boolean>()
    cached?.files?.forEach { readById.putIfAbsent(it.id, it.isRead) }

    val entries = fetched.entries.toMutableList()
    val fetchedIds = entries.mapTo(HashSet()) { it.id }
    val oldestFetched = fetched.entries.mapNotNull { it.id.toIntOrNull() }.minOrNull()
    if (cached != null && oldestFetched != null) {
        for (entry in cached.files) {
            if (entry.id in fetchedIds) continue
            val id = entry.id.toIntOrNull() ?: continue
            if (id >= oldestFetched) continue
            entries += LkGroupFileEntry(
                id = entry.id,
                sender = entry.sender,
                date = entry.date,
                time = entry.time,
                subject = entry.subject,
                message = entry.message,
                messageMarkdown = entry.messageMarkdown,
                files = entry.files.map { LkFileLink(it.fileName, it.fileUrl) },
                source = "pps",
            )
        }
    }

    return GroupFilesDto(
        groupName = fetched.groupName ?: cached?.groupName,
        files = LkPageParsers.sortGroupFiles(entries).map { entry ->
            GroupFileEntryDto(
                id = entry.id,
                sender = entry.sender,
                date = entry.date,
                time = entry.time,
                subject = entry.subject,
                message = entry.message,
                messageMarkdown = entry.messageMarkdown,
                isRead = readById[entry.id] ?: false,
                files = entry.files.map { GroupFileAttachmentDto(fileName = it.fileName, fileUrl = it.fileUrl) },
            )
        },
        isCached = false,
        updatedAt = LkPageParsers.timestamp(now),
    )
}

private fun String.asFormField(): RequestBody = toRequestBody(FormFieldMediaType)

private fun TeacherAttachment.asFilePart(): MultipartBody.Part =
    MultipartBody.Part.createFormData(
        "files",
        fileName,
        bytes.toRequestBody(mimeType.toMediaTypeOrNull()),
    )

private val FormFieldMediaType = "text/plain; charset=utf-8".toMediaType()

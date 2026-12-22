package org.bonchhub.community.feature.teacherchats.data

import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.feature.teacherchats.domain.GroupFileItem
import org.bonchhub.community.feature.teacherchats.domain.GroupFileKind
import org.bonchhub.community.feature.teacherchats.domain.GroupFiles
import org.bonchhub.community.feature.teacherchats.domain.TeacherLetter
import org.bonchhub.community.feature.teacherchats.domain.TeacherReference
import org.bonchhub.community.feature.teacherchats.domain.TeacherThread
import org.bonchhub.community.feature.teacherchats.domain.TeacherThreadBuilder
import org.bonchhub.community.feature.teacherchats.domain.groupFileKindOf
import org.bonchhub.community.feature.teacherchats.domain.lkMessageTextOf
import org.bonchhub.community.core.lkdirect.LkDirectException
import org.bonchhub.community.core.network.ApiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import javax.inject.Inject
import javax.net.ssl.SSLException
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

private val MAILBOX_FRESHNESS = 10.minutes
private const val MAILBOX_CACHE_PREFIX = "teacher_mailbox"

private val GROUP_FILES_FRESHNESS = 30.minutes
private const val GROUP_FILES_CACHE_PREFIX = "teacher_group_files"

@Singleton
class TeacherChatsRepository @Inject constructor(
    private val remote: TeacherChatsRemoteDataSource,
    private val bodies: LetterBodyStore,
    private val directory: TeacherDirectoryLookup,
    private val cache: DocumentCache,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val refreshes = Mutex()

    val mailbox = DocumentSection(
        cache = cache,
        serializer = TeacherMailboxDto.serializer(),
        keyPrefix = MAILBOX_CACHE_PREFIX,
        freshness = MAILBOX_FRESHNESS,
        fetch = { userId ->
            val fetched = remote.mailbox(userId)
            val previous = cache.read("$MAILBOX_CACHE_PREFIX:$userId", TeacherMailboxDto.serializer()) { it }
            fetched.withCachedAttachments(previous)
        },
        toDomain = TeacherMailboxDto::toDomain,
    )

    val groupFiles = DocumentSection(
        cache = cache,
        serializer = GroupFilesDto.serializer(),
        keyPrefix = GROUP_FILES_CACHE_PREFIX,
        freshness = GROUP_FILES_FRESHNESS,
        fetch = { userId ->
            remote.groupFiles(userId, cached = cache.read("$GROUP_FILES_CACHE_PREFIX:$userId", GroupFilesDto.serializer()) { it })
        },
        toDomain = GroupFilesDto::toDomain,
    )

    private val teachers = MutableStateFlow<List<TeacherReference>>(emptyList())

    fun observeThreads(userId: String): Flow<List<TeacherThread>?> = combine(
        mailbox.observe(userId),
        bodies.observe(userId),
        teachers,
    ) { mailbox, storedBodies, knownTeachers ->
        mailbox?.let {
            TeacherThreadBuilder.build(
                inbox = it.inbox.withBodies(storedBodies.orEmpty()),
                outbox = it.outbox.withBodies(storedBodies.orEmpty()),
                recipients = it.recipients,
                teachers = knownTeachers,
            )
        }
    }.flowOn(ioDispatcher)

    suspend fun refresh(userId: String) = refreshes.withLock { refreshMailbox(userId) }

    suspend fun isMailboxFresh(userId: String): Boolean {
        val document = cache.read("$MAILBOX_CACHE_PREFIX:$userId", TeacherMailboxDto.serializer()) { it }
        return document != null && document.inbox.all { it.files != null } &&
            document.outbox.all { it.files != null } && mailbox.isFresh(userId)
    }

    suspend fun refreshIfNeeded(userId: String) = refreshes.withLock {
        if (!isMailboxFresh(userId)) refreshMailbox(userId)
    }

    private suspend fun refreshMailbox(userId: String) {
        runCatching { teachers.value = directory.teachers() }
        mailbox.refresh(userId)
    }

    suspend fun teacherDirectory(): List<TeacherReference> =
        runCatching { directory.teachers() }.getOrDefault(emptyList())

    suspend fun primeDirectory() {
        runCatching { teachers.value = directory.teachers() }
    }

    suspend fun loadBody(userId: String, letter: TeacherLetter): String? {
        if (!letter.needsBody) return letter.body
        val body = remote.letterBody(userId, letter.id, letter.box).takeIf { it.isNotBlank() }
            ?: return null
        bodies.remember(userId, letter.id, letter.box, body)
        return body
    }

    suspend fun send(
        userId: String,
        recipientId: String,
        title: String,
        text: String,
        attachments: List<TeacherAttachment>,
    ) {
        val sentBefore = cachedOutbox(userId)
        try {
            remote.send(userId, recipientId, title, text, attachments)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            if (!letterMayHaveGone(error)) throw error
            val sentAfter = runCatching {
                refreshes.withLock { mailbox.refresh(userId) }
                cachedOutbox(userId)
            }.getOrNull()
            if (sentAfter == null || !letterAppeared(sentBefore, sentAfter, title)) {
                throw LetterOutcomeUnknownException(error)
            }
            return
        }
        runCatching { refreshes.withLock { mailbox.refresh(userId) } }
    }

    private suspend fun cachedOutbox(userId: String): List<SutMessageDto>? =
        cache.read("$MAILBOX_CACHE_PREFIX:$userId", TeacherMailboxDto.serializer()) { it.outbox }

    private fun List<TeacherLetter>.withBodies(stored: Map<String, String>): List<TeacherLetter> =
        map { letter ->
            if (!letter.needsBody) {
                letter
            } else {
                letter.copy(body = stored[bodies.bodyKey(letter.id, letter.box)])
            }
        }
}

class LetterOutcomeUnknownException(cause: Throwable) : Exception("letter outcome unknown", cause)

internal fun letterMayHaveGone(error: Throwable): Boolean = when (error) {
    is ApiException -> false
    is LkDirectException.Unreachable -> error.requestMayHaveArrived
    is LkDirectException -> false
    is UnknownHostException, is ConnectException, is NoRouteToHostException, is SSLException -> false
    is IOException -> true
    else -> false
}

internal fun letterAppeared(before: List<SutMessageDto>?, after: List<SutMessageDto>, title: String): Boolean {
    val known = before.orEmpty().mapTo(HashSet()) { it.id }
    val wanted = title.collapseSpaces()
    return wanted.isNotEmpty() && after.any { it.id !in known && it.subject.collapseSpaces().equals(wanted, ignoreCase = true) }
}

private fun String.collapseSpaces(): String = trim().replace(Regex("\\s+"), " ")

internal fun TeacherMailboxDto.withCachedAttachments(previous: TeacherMailboxDto?): TeacherMailboxDto {
    fun List<SutMessageDto>.merge(cached: List<SutMessageDto>): List<SutMessageDto> {
        val known = cached.associateBy { it.id }
        return map { message ->
            if (message.files != null) message else message.copy(files = known[message.id]?.files)
        }
    }
    return copy(
        inbox = inbox.merge(previous?.inbox.orEmpty()),
        outbox = outbox.merge(previous?.outbox.orEmpty()),
    )
}

fun GroupFilesDto.toDomain(): GroupFiles = GroupFiles(
    groupName = groupName?.takeIf { it.isNotBlank() },
    files = files.flatMap { entry ->
        val sentAt = parseCabinetTimestamp(entry.date, entry.time)
        val sender = entry.sender.trim()
        val subject = entry.subject.trim()
        val message = lkMessageTextOf(entry.messageMarkdown, entry.message)
        fun item(id: String, fileName: String, url: String, kind: GroupFileKind) = GroupFileItem(
            id = id,
            entryId = entry.id,
            fileName = fileName,
            url = url,
            kind = kind,
            sender = sender,
            subject = subject,
            message = message,
            sentAt = sentAt,
            rawDate = entry.date.trim(),
        )

        if (entry.files.isEmpty()) {
            val links = message.links
            return@flatMap when {
                links.isEmpty() -> emptyList()
                links.size == 1 -> listOf(item("${entry.id}#links", links.single().title, links.single().url, GroupFileKind.LINK))
                else -> listOf(item("${entry.id}#links", "", "", GroupFileKind.LINK))
            }
        }
        entry.files.mapIndexedNotNull { index, attachment ->
            val url = resolveCabinetFileUrl(attachment.fileUrl) ?: return@mapIndexedNotNull null
            val fileName = attachment.fileName.trim().ifEmpty { url.substringAfterLast('/') }
            item("${entry.id}#$index", fileName, url, groupFileKindOf(fileName, url))
        }
    },
)

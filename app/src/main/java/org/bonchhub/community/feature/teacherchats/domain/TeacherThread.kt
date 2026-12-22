package org.bonchhub.community.feature.teacherchats.domain

import androidx.compose.runtime.Immutable
import java.time.Instant
import java.time.LocalDate

enum class MailBox(val wireName: String) {
    INBOX("in"),
    OUTBOX("out"),
}

@Immutable
data class TeacherLetter(
    val id: String,
    val box: MailBox,
    val subject: String,
    val senderName: String,
    val body: String?,
    val sentAt: Instant?,
    val rawDate: String,
    val rawTime: String,
    val attachments: List<TeacherLetterAttachment> = emptyList(),
) {
    val isOutgoing: Boolean get() = box == MailBox.OUTBOX

    val needsBody: Boolean get() = body.isNullOrBlank()

    val displayText: String get() = body?.takeIf { it.isNotBlank() } ?: subject

    val hasAttachment: Boolean get() = attachments.isNotEmpty()
}

@Immutable
data class TeacherLetterAttachment(val fileName: String?, val fileUrl: String?)

@Immutable
data class TeacherCounterparty(
    val id: String,
    val displayName: String,
    val recipientId: String?,
    val teacherId: Int?,
    val avatarUrl: String?,
    val keys: Set<String>,
) {
    val canReply: Boolean get() = recipientId != null
}

@Immutable
data class TeacherThread(
    val counterparty: TeacherCounterparty,
    val letters: List<TeacherLetter>,
) {
    val id: String get() = counterparty.id

    val latest: TeacherLetter? get() = letters.lastOrNull()

    val attachmentCount: Int get() = letters.sumOf { it.attachments.size }
}

@Immutable
data class TeacherRecipient(val id: String, val name: String)

@Immutable
data class TeacherReference(val id: Int, val fullName: String, val avatarUrl: String? = null)

object TeacherThreadBuilder {
    fun build(
        inbox: List<TeacherLetter>,
        outbox: List<TeacherLetter>,
        recipients: List<TeacherRecipient>,
        teachers: List<TeacherReference>,
    ): List<TeacherThread> {
        val index = buildIndex(recipients, teachers)

        val byCounterparty = (inbox + outbox)
            .filter { it.senderName.isNotBlank() }
            .groupBy { letter -> resolve(letter.senderName, index) ?: unknownCounterparty(letter.senderName) }

        return byCounterparty
            .map { (counterparty, letters) ->
                TeacherThread(
                    counterparty = counterparty,
                    letters = letters.sortedWith(byTime),
                )
            }
            .sortedWith(
                compareByDescending<TeacherThread> { it.latest?.sentAt ?: Instant.EPOCH }
                    .thenBy { it.counterparty.displayName },
            )
    }

    private fun buildIndex(
        recipients: List<TeacherRecipient>,
        teachers: List<TeacherReference>,
    ): List<TeacherCounterparty> {
        val index = teachers.mapTo(ArrayList()) { teacher ->
            TeacherCounterparty(
                id = "teacher-${teacher.id}",
                displayName = teacher.fullName.trim(),
                recipientId = null,
                teacherId = teacher.id,
                avatarUrl = teacher.avatarUrl,
                keys = TeacherNameKey.candidates(teacher.fullName),
            )
        }

        for (recipient in recipients) {
            val name = recipient.name.trim()
            if (name.isEmpty()) continue

            val numericMatch = recipient.id.toIntOrNull()
                ?.let { id -> index.indexOfFirst { it.teacherId == id } }
                ?.takeIf { it >= 0 }

            val matched = numericMatch ?: bestMatch(name, TeacherNameKey.candidates(name), index)

            if (matched != null) {
                index[matched] = index[matched].merged(recipient)
            } else {
                index += TeacherCounterparty(
                    id = "recipient-${recipient.id}",
                    displayName = name,
                    recipientId = recipient.id,
                    teacherId = null,
                    avatarUrl = null,
                    keys = TeacherNameKey.candidates(name),
                )
            }
        }

        return index
    }

    private fun TeacherCounterparty.merged(recipient: TeacherRecipient): TeacherCounterparty {
        val name = TeacherNameKey.preferred(displayName, recipient.name.trim())
        return copy(
            displayName = name,
            recipientId = recipient.id,
            keys = keys + TeacherNameKey.candidates(recipient.name),
        )
    }

    private fun resolve(
        rawName: String,
        index: List<TeacherCounterparty>,
    ): TeacherCounterparty? {
        val name = rawName.trim()
        if (name.isEmpty()) return null
        return bestMatch(name, TeacherNameKey.candidates(name), index)?.let { index[it] }
    }

    private fun bestMatch(
        rawName: String,
        keys: Set<String>,
        index: List<TeacherCounterparty>,
    ): Int? {
        val normalized = TeacherNameKey.normalize(rawName)
        var bestIndex: Int? = null
        var bestScore = Int.MIN_VALUE

        index.forEachIndexed { position, candidate ->
            val overlap = candidate.keys.count { it in keys }
            if (overlap == 0) return@forEachIndexed

            var score = overlap * 1_000
            if (normalized in candidate.keys) score += 10_000
            if (TeacherNameKey.normalize(candidate.displayName) == normalized) score += 20_000
            if (candidate.teacherId != null) score += 100
            score += TeacherNameKey.score(candidate.displayName)

            if (score > bestScore) {
                bestScore = score
                bestIndex = position
            }
        }

        return bestIndex
    }

    private fun unknownCounterparty(rawName: String): TeacherCounterparty {
        val name = rawName.trim()
        return TeacherCounterparty(
            id = "sender-${TeacherNameKey.normalize(name)}",
            displayName = name,
            recipientId = null,
            teacherId = null,
            avatarUrl = null,
            keys = TeacherNameKey.candidates(name),
        )
    }

    private val byTime = compareBy<TeacherLetter>({ it.sentAt ?: Instant.EPOCH }, { it.id })
}

@Immutable
data class TeacherThreadDay(val date: LocalDate?, val letters: List<TeacherLetter>)

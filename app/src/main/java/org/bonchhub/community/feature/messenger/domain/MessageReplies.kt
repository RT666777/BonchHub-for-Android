package org.bonchhub.community.feature.messenger.domain

import androidx.compose.runtime.Immutable

@Immutable
data class MessageReply(
    val messageId: Long,
    val senderUserId: String?,
    val body: String?,
    val isDeleted: Boolean,
    val photo: MessagePhoto? = null,
    val photoCount: Int = 0,
    val videoCount: Int = 0,
)

val ChatMessage.canBeRepliedTo: Boolean
    get() = messageId != null && !isDeleted && service == null

fun quoteOf(original: ChatMessage): MessageReply {
    val album = if (original.isDeleted) emptyList() else original.photos
    return MessageReply(
        messageId = original.messageId ?: 0,
        senderUserId = original.senderUserId,
        body = if (original.isDeleted) null else original.body,
        isDeleted = original.isDeleted,
        photo = album.firstOrNull(),
        photoCount = album.size,
        videoCount = album.count { it.video != null },
    )
}

fun resolveQuotes(messages: List<ChatMessage>): List<ChatMessage> {
    if (messages.none { it.replyToMessageId != null }) return messages
    val loaded = HashMap<Long, ChatMessage>(messages.size)
    messages.forEach { message -> message.messageId?.let { loaded[it] = message } }
    return messages.map { message ->
        val replyTo = message.replyToMessageId
        when {
            replyTo == null -> message
            message.isDeleted -> if (message.replyTo == null) message else message.copy(replyTo = null)
            else -> {
                val quote = loaded[replyTo]?.let(::quoteOf)
                    ?: message.replyTo
                    ?: MessageReply(messageId = replyTo, senderUserId = null, body = null, isDeleted = true)
                if (quote == message.replyTo) message else message.copy(replyTo = quote)
            }
        }
    }
}

fun quoteLine(reply: MessageReply): String? {
    if (reply.isDeleted) return null
    val words = reply.body?.let(::oneLine)?.takeIf { it.isNotEmpty() }
    if (reply.photoCount > 0) {
        return words ?: albumLabel(photos = reply.photoCount - reply.videoCount, videos = reply.videoCount)
    }
    return words.orEmpty()
}

fun oneLine(text: String): String = text.trim().replace(Whitespace, " ")

private val Whitespace = Regex("\\s+")

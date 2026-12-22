package org.bonchhub.community.feature.feed.data

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import javax.inject.Inject
import javax.inject.Singleton

sealed interface FeedNotice {
    val at: Long

    data class Hidden(val postId: Long, override val at: Long, val undo: () -> Unit) : FeedNotice
    data class Muted(val name: String, override val at: Long, val undo: () -> Unit) : FeedNotice
    data class Reported(val isReply: Boolean, override val at: Long) : FeedNotice
    data class Copied(override val at: Long) : FeedNotice

    data class Failed(val error: Exception, override val at: Long) : FeedNotice

    data class DraftKept(override val at: Long) : FeedNotice
}

@Singleton
class FeedNotices @Inject constructor() {
    private val channel = Channel<FeedNotice>(capacity = 8, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    fun post(notice: FeedNotice) {
        channel.trySend(notice)
    }

    val notices: Flow<FeedNotice> = channel.receiveAsFlow()
}

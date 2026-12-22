package org.bonchhub.community.feature.messenger.data.realtime

import org.bonchhub.community.feature.messenger.data.RealtimeEventDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.JsonObject

enum class RealtimeState { DISCONNECTED, CONNECTING, CONNECTED }

sealed interface RealtimeSignal {
    data object Connected : RealtimeSignal

    data class Event(val event: RealtimeEventDto) : RealtimeSignal

    data class ResyncRequired(val cursor: Long) : RealtimeSignal
}

interface MessengerRealtime {
    val state: StateFlow<RealtimeState>

    val signals: Flow<RealtimeSignal>

    fun connect(cursor: Long)

    fun disconnect()

    fun acknowledge(eventId: Long)
}

data class TopicFrame(val topic: String, val payload: JsonObject)

interface RealtimeTopics {
    val frames: SharedFlow<TopicFrame>

    val resubscribed: SharedFlow<Unit>

    fun setTopics(owner: String, topics: Set<String>)
}

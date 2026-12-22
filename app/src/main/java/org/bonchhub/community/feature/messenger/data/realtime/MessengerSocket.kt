package org.bonchhub.community.feature.messenger.data.realtime

import android.util.Log
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.account.TokenStore
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.network.TokenRefresher
import org.bonchhub.community.feature.messenger.data.MessengerSocketClient
import org.bonchhub.community.feature.messenger.data.RealtimeEventDto
import org.bonchhub.community.feature.messenger.domain.MessengerCapabilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MessengerSocket @Inject constructor(
    @param:MessengerSocketClient private val client: OkHttpClient,
    private val tokenStore: TokenStore,
    private val tokenRefresher: TokenRefresher,
    private val json: Json,
    @param:ApplicationScope private val scope: CoroutineScope,
) : MessengerRealtime, RealtimeTopics {
    private val _state = MutableStateFlow(RealtimeState.DISCONNECTED)
    override val state: StateFlow<RealtimeState> = _state.asStateFlow()

    private val _signals = Channel<RealtimeSignal>(Channel.UNLIMITED)
    override val signals: Flow<RealtimeSignal> = _signals.receiveAsFlow()

    private val _frames = MutableSharedFlow<TopicFrame>(
        extraBufferCapacity = TOPIC_FRAME_BUFFER,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val frames: SharedFlow<TopicFrame> = _frames.asSharedFlow()

    private val _resubscribed = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val resubscribed: SharedFlow<Unit> = _resubscribed.asSharedFlow()

    private val topicLock = Any()
    private val wantedTopics = LinkedHashMap<String, Set<String>>()
    private var subscribedTopics: Set<String> = emptySet()

    private val lifecycle = Mutex()

    private var socket: WebSocket? = null
    private var pumpJob: Job? = null
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null
    private var connectJob: Job? = null

    private var cursor: Long = 0
    private var attempt: Int = 0
    private var wantsConnection: Boolean = false

    override fun connect(cursor: Long) {
        scope.launch {
            lifecycle.withLock {
                advanceCursor(cursor)
                wantsConnection = true
                if (socket != null || connectJob?.isActive == true) return@withLock
                startConnecting()
            }
        }
    }

    override fun disconnect() {
        scope.launch {
            lifecycle.withLock {
                wantsConnection = false
                attempt = 0
                teardown(closeCode = NORMAL_CLOSURE)
                _state.value = RealtimeState.DISCONNECTED
            }
        }
    }

    override fun acknowledge(eventId: Long) {
        send(buildJsonObject { put("type", "ack"); put("eventId", eventId) })
    }

    override fun setTopics(owner: String, topics: Set<String>) {
        synchronized(topicLock) {
            if (topics.isEmpty()) wantedTopics.remove(owner) else wantedTopics[owner] = topics
        }
        syncTopics()
    }

    private fun syncTopics() {
        val (added, removed) = synchronized(topicLock) {
            if (_state.value != RealtimeState.CONNECTED) return
            val desired = wantedTopics.values.flatten().distinct().take(MAX_TOPICS).toSet()
            val added = desired - subscribedTopics
            val removed = subscribedTopics - desired
            subscribedTopics = desired
            added to removed
        }
        if (removed.isNotEmpty()) send(topicsFrame(UNSUBSCRIBE, removed))
        if (added.isNotEmpty()) send(topicsFrame(SUBSCRIBE, added))
    }

    private fun topicsFrame(type: String, topics: Set<String>): JsonObject = buildJsonObject {
        put("type", type)
        putJsonArray("topics") { topics.forEach { add(it) } }
    }

    private fun startConnecting() {
        _state.value = RealtimeState.CONNECTING
        connectJob = scope.launch {
            val token = freshAccessToken()
            if (token == null) {
                lifecycle.withLock {
                    wantsConnection = false
                    _state.value = RealtimeState.DISCONNECTED
                }
                return@launch
            }

            val incoming = Channel<String>(Channel.UNLIMITED)
            val request = Request.Builder().url(BuildConfig.BASE_URL + WEBSOCKET_PATH).build()

            lifecycle.withLock {
                if (!wantsConnection) return@launch
                val opened = client.newWebSocket(request, SocketListener(incoming))
                socket = opened
                pumpJob = scope.launch { pump(incoming) }
                opened.send(
                    json.encodeToString(
                        JsonObject.serializer(),
                        buildJsonObject {
                            put("type", "auth")
                            put("token", token)
                            put("cursor", cursor)
                            putJsonArray("capabilities") {
                                MessengerCapabilities.declared.forEach { add(it) }
                            }
                        },
                    ),
                )
            }
        }
    }

    private suspend fun freshAccessToken(): String? {
        val session = tokenStore.read() ?: return null
        val now = System.currentTimeMillis() / 1000
        return if (session.isExpiringWithin(RENEW_MARGIN_SECONDS, now)) {
            runCatching { tokenRefresher.refresh(session.accessToken) }.getOrNull()
                ?: session.accessToken
        } else {
            session.accessToken
        }
    }

    private suspend fun pump(incoming: Channel<String>) {
        for (text in incoming) {
            val frame = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()
                ?: continue
            handle(frame)
        }
    }

    private suspend fun handle(frame: JsonObject) {
        val topic = frame["topic"]?.jsonPrimitive?.contentOrNull
        if (topic != null) {
            _frames.tryEmit(TopicFrame(topic, frame))
            return
        }

        val type = frame["type"]?.jsonPrimitive?.contentOrNull

        if (type != null) {
            when (type) {
                "connected" -> {
                    attempt = 0
                    synchronized(topicLock) { subscribedTopics = emptySet() }
                    _state.value = RealtimeState.CONNECTED
                    _signals.send(RealtimeSignal.Connected)
                    syncTopics()
                    _resubscribed.tryEmit(Unit)
                }

                "resync_required", "backlog_truncated" -> {
                    val at = frame["cursor"]?.jsonPrimitive?.longOrNull ?: cursor
                    _signals.send(RealtimeSignal.ResyncRequired(at))
                }

                "error" -> Log.w(
                    TAG,
                    "server error frame: ${frame["detail"]?.jsonPrimitive?.contentOrNull}",
                )

                "acknowledged", "pong", "presence", "subscribed", "unsubscribed" -> Unit

                else -> Log.d(TAG, "ignoring control frame $type")
            }
            return
        }

        val event = runCatching {
            json.decodeFromJsonElement(RealtimeEventDto.serializer(), frame)
        }.getOrNull() ?: return

        advanceCursor(event.eventId)
        _signals.send(RealtimeSignal.Event(event))
    }

    private fun send(payload: JsonObject) {
        socket?.send(json.encodeToString(JsonObject.serializer(), payload))
    }

    private fun advanceCursor(value: Long) {
        if (value > cursor) cursor = value
    }

    private fun startHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive) {
                delay(HEARTBEAT_MILLIS)
                send(buildJsonObject { put("type", "ping") })
            }
        }
    }

    private fun onClosed(code: Int) {
        scope.launch {
            lifecycle.withLock {
                teardown(closeCode = null)
                if (!wantsConnection) {
                    _state.value = RealtimeState.DISCONNECTED
                    return@withLock
                }

                if (code == AUTH_FAILED) {
                    val renewed = runCatching {
                        tokenRefresher.refresh(tokenStore.read()?.accessToken)
                    }.getOrNull()
                    if (renewed == null) {
                        wantsConnection = false
                        _state.value = RealtimeState.DISCONNECTED
                        return@withLock
                    }
                }

                scheduleReconnect(wasRefused = code == REFUSED)
            }
        }
    }

    private fun scheduleReconnect(wasRefused: Boolean) {
        reconnectJob?.cancel()
        attempt += 1
        _state.value = RealtimeState.CONNECTING

        val base = if (wasRefused) REFUSED_BASE_MILLIS else BASE_MILLIS
        val ceiling = if (wasRefused) REFUSED_BASE_MILLIS * 2 else MAX_MILLIS
        val capped = min(base * 2.0.pow(attempt - 1), ceiling.toDouble())
        val delayMillis = (capped + capped * JITTER * Random.nextDouble()).toLong()

        reconnectJob = scope.launch {
            delay(delayMillis)
            lifecycle.withLock {
                if (!wantsConnection || socket != null) return@withLock
                startConnecting()
            }
        }
    }

    private fun teardown(closeCode: Int?) {
        connectJob?.cancel()
        connectJob = null
        heartbeatJob?.cancel()
        heartbeatJob = null
        pumpJob?.cancel()
        pumpJob = null
        reconnectJob?.cancel()
        reconnectJob = null
        closeCode?.let { socket?.close(it, null) } ?: socket?.cancel()
        socket = null
    }

    private inner class SocketListener(private val incoming: Channel<String>) : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            startHeartbeat()
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            incoming.trySend(text)
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            incoming.close()
            onClosed(code)
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            incoming.close()
            onClosed(code = 0)
        }
    }

    private companion object {
        const val TAG = "MessengerSocket"
        const val WEBSOCKET_PATH = "messaging/ws"

        const val HEARTBEAT_MILLIS = 25_000L
        const val RENEW_MARGIN_SECONDS = 5L * 60

        const val NORMAL_CLOSURE = 1000

        const val AUTH_FAILED = 4401

        const val REFUSED = 4429

        const val SUBSCRIBE = "subscribe"
        const val UNSUBSCRIBE = "unsubscribe"

        const val MAX_TOPICS = 64

        const val TOPIC_FRAME_BUFFER = 64

        const val BASE_MILLIS = 1_000L
        const val MAX_MILLIS = 60_000L
        const val REFUSED_BASE_MILLIS = 30_000L
        const val JITTER = 0.3
    }
}

package org.bonchhub.community.feature.tasks.data

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.feature.messenger.data.realtime.RealtimeTopics
import org.bonchhub.community.feature.tasks.domain.TaskItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TasksSyncManager @Inject constructor(
    private val repository: TasksRepository,
    private val reminders: TaskReminderScheduler,
    private val topics: RealtimeTopics,
    private val json: Json,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val started = AtomicBoolean(false)

    @OptIn(FlowPreview::class)
    fun start() {
        if (!started.compareAndSet(false, true)) return

        scope.launch {
            var previous: String? = null
            repository.owner.collect { owner ->
                if (previous != null && owner != previous) {
                    repository.reset()
                    reminders.cancelAll()
                }
                previous = owner
                if (repository.isLive) {
                    topics.setTopics(TOPIC_OWNER, owner?.let { setOf(topicOf(it)) }.orEmpty())
                }
            }
        }

        scope.launch {
            val foreground = ProcessLifecycleOwner.get().lifecycle.currentStateFlow
                .map { it.isAtLeast(Lifecycle.State.STARTED) }
                .distinctUntilChanged()
            combine(repository.owner, foreground) { owner, isForeground -> owner.takeIf { isForeground } }
                .distinctUntilChanged()
                .filterNotNull()
                .collect {
                    repository.sync()
                    repository.flush()
                    reminders.reschedule()
                }
        }

        if (repository.isLive) {
            scope.launch {
                topics.frames.collect { frame ->
                    if (!frame.topic.startsWith(TOPIC_PREFIX)) return@collect
                    val decoded = runCatching { json.decodeFromJsonElement(TaskFrameDto.serializer(), frame.payload) }
                        .getOrNull() ?: return@collect
                    repository.applyFrame(decoded)
                }
            }
            scope.launch { topics.resubscribed.collect { repository.sync() } }
        }

        scope.launch {
            repository.observe()
                .filterNotNull()
                .map { snapshot -> snapshot.tasks }
                .distinctUntilChanged()
                .debounce(PLAN_DEBOUNCE_MILLIS)
                .collect { tasks ->
                    reminders.prune(tasks.filterNot(TaskItem::isCompleted).map(TaskItem::clientId).toSet())
                    reminders.reschedule()
                }
        }
    }

    private companion object {
        const val TOPIC_OWNER = "tasks"
        const val TOPIC_PREFIX = "tasks:"
        const val PLAN_DEBOUNCE_MILLIS = 800L

        fun topicOf(userId: String) = "$TOPIC_PREFIX$userId"
    }
}

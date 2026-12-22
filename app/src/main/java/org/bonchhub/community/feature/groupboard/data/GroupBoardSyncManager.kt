package org.bonchhub.community.feature.groupboard.data

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.feature.messenger.data.realtime.RealtimeTopics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GroupBoardSyncManager @Inject constructor(
    private val repository: GroupBoardRepository,
    private val topics: RealtimeTopics,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val started = AtomicBoolean(false)

    fun start() {
        if (!started.compareAndSet(false, true)) return

        scope.launch {
            var previous: String? = null
            repository.owner.collect { owner ->
                if (previous != null && owner != previous) repository.reset()
                previous = owner
            }
        }

        scope.launch {
            val foreground = ProcessLifecycleOwner.get().lifecycle.currentStateFlow
                .map { it.isAtLeast(Lifecycle.State.STARTED) }
                .distinctUntilChanged()
            combine(repository.owner, foreground) { owner, isForeground -> owner.takeIf { isForeground } }
                .distinctUntilChanged()
                .filterNotNull()
                .collect { repository.sync() }
        }

        if (repository.isLive) {
            scope.launch {
                repository.observe()
                    .map { it.overview?.group?.id }
                    .distinctUntilChanged()
                    .collect { groupId ->
                        topics.setTopics(TOPIC_OWNER, groupId?.let { setOf("$TOPIC_PREFIX$it") }.orEmpty())
                    }
            }
            scope.launch {
                topics.frames.collect { frame ->
                    if (frame.topic.startsWith(TOPIC_PREFIX)) repository.sync()
                }
            }
            scope.launch { topics.resubscribed.collect { repository.sync() } }
        }
    }

    private companion object {
        const val TOPIC_OWNER = "group_board"
        const val TOPIC_PREFIX = "group:"
    }
}

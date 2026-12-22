package org.bonchhub.community.feature.feedback.domain

import androidx.compose.runtime.Immutable
import java.time.Instant

enum class SuggestionStatus(val wireName: String) {
    NEW("new"),
    ACCEPTED("accepted"),
    IN_PROGRESS("in_progress"),
    DONE("done"),
    REJECTED("rejected"),
    DEFERRED("deferred"),
    ;

    val pipelineIndex: Int? get() = PIPELINE.indexOf(this).takeIf { it >= 0 }

    val isOffRamp: Boolean get() = pipelineIndex == null

    companion object {
        val PIPELINE = listOf(NEW, ACCEPTED, IN_PROGRESS, DONE)

        private val byWireName = entries.associateBy(SuggestionStatus::wireName)

        fun of(wireName: String?): SuggestionStatus? = byWireName[wireName?.trim()]
    }
}

@Immutable
data class SuggestionStatusEvent(
    val status: SuggestionStatus?,
    val rawStatus: String,
    val comment: String?,
    val at: Instant?,
)

@Immutable
data class Suggestion(
    val id: Int,
    val text: String,
    val imagePaths: List<String>,
    val videos: List<SuggestionVideo> = emptyList(),
    val status: SuggestionStatus?,
    val rawStatus: String,
    val createdAt: Instant?,
    val updatedAt: Instant?,
    val events: List<SuggestionStatusEvent>,
) {
    val reachedPipelineIndex: Int =
        events.mapNotNull { it.status?.pipelineIndex }.maxOrNull()
            ?: status?.pipelineIndex
            ?: 0
}

@Immutable
data class SuggestionVideo(
    val id: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
)

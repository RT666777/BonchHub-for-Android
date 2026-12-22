package org.bonchhub.community.feature.roadmap.domain

import androidx.compose.runtime.Immutable

enum class RoadmapStage {
    PLANNED,

    IN_PROGRESS,

    RELEASED,
    ;

    companion object {
        fun ofWire(raw: String?): RoadmapStage = when (raw) {
            "in_progress" -> IN_PROGRESS
            "released" -> RELEASED
            else -> PLANNED
        }
    }
}

enum class RoadmapTopic {
    SCHEDULE, NAVIGATOR, MESSENGER, PROFILE, TEACHERS, STUDY, OTHER;

    companion object {
        fun ofWire(raw: String?): RoadmapTopic =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OTHER
    }
}

@Immutable
data class RoadmapItem(
    val id: String,
    val symbol: String,
    val topic: RoadmapTopic,
    val title: String,
    val details: String,
    val link: String? = null,
)

@Immutable
data class RoadmapMilestone(
    val id: String,
    val title: String,
    val stage: RoadmapStage,
    val progress: Int? = null,
    val date: String? = null,
    val items: List<RoadmapItem> = emptyList(),
) {
    val progressPercent: Int get() = (progress ?: 0).coerceIn(0, 100)
}

@Immutable
data class Roadmap(
    val revision: Int,
    val milestones: List<RoadmapMilestone>,
)

fun shownRoadmap(fetched: Roadmap?): Roadmap =
    fetched?.takeIf { it.revision != 0 } ?: BundledRoadmap

@Immutable
data class RoadmapTimelineEntry(
    val milestone: RoadmapMilestone,
    val isLatestRelease: Boolean,
    val isCollapsible: Boolean,
    val railAbove: RoadmapRail?,
    val railBelow: RoadmapRail,
    val isLast: Boolean,
)

enum class RoadmapRail { DASHED, SOLID }

private val RoadmapStage.rail: RoadmapRail
    get() = if (this == RoadmapStage.PLANNED) RoadmapRail.DASHED else RoadmapRail.SOLID

fun roadmapTimeline(roadmap: Roadmap): List<RoadmapTimelineEntry> {
    val milestones = roadmap.milestones
    val latestReleaseId = milestones.firstOrNull { it.stage == RoadmapStage.RELEASED }?.id
    return milestones.mapIndexed { index, milestone ->
        val isLatest = milestone.id == latestReleaseId
        RoadmapTimelineEntry(
            milestone = milestone,
            isLatestRelease = isLatest,
            isCollapsible = milestone.stage == RoadmapStage.RELEASED && !isLatest && milestone.items.isNotEmpty(),
            railAbove = milestones.getOrNull(index - 1)?.stage?.rail,
            railBelow = milestone.stage.rail,
            isLast = index == milestones.lastIndex,
        )
    }
}

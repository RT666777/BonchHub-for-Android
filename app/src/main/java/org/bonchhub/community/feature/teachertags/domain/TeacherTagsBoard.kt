package org.bonchhub.community.feature.teachertags.domain

import androidx.compose.runtime.Immutable

@Immutable
data class TeacherTagsBoard(
    val snapshot: TeacherTagsSnapshot,
    private val order: List<String>,
    private val prominentIds: List<String>,
    private val listedIds: Set<String>,
) {
    val entries: List<TeacherTagEntry>
        get() {
            val byId = snapshot.entries.associateBy { it.id }
            val known = order.toSet()
            return order.mapNotNull { byId[it] } + snapshot.entries.filter { it.id !in known }
        }

    val listedEntries: List<TeacherTagEntry>
        get() = entries.filter { it.isListed || it.id in listedIds }

    val prominentEntries: List<TeacherTagEntry>
        get() {
            val byId = snapshot.entries.associateBy { it.id }
            return prominentIds.mapNotNull { byId[it] }
        }

    val hasMoreThanProminent: Boolean
        get() {
            val prominent = prominentIds.toSet()
            return listedEntries.any { it.id !in prominent }
        }

    fun withSnapshot(snapshot: TeacherTagsSnapshot): TeacherTagsBoard = copy(snapshot = snapshot)

    companion object {
        const val PROMINENT_LIMIT = 6

        const val PROMINENT_VOTE_THRESHOLD = 3

        fun arrange(snapshot: TeacherTagsSnapshot): TeacherTagsBoard {
            val sorted = snapshot.entries.withIndex()
                .sortedWith(
                    compareByDescending<IndexedValue<TeacherTagEntry>> { it.value.score }
                        .thenByDescending { it.value.agreeCount }
                        .thenBy { it.index },
                )
                .map { it.value }

            return TeacherTagsBoard(
                snapshot = snapshot,
                order = sorted.map { it.id },
                prominentIds = sorted
                    .filter { it.isVotedByMe || it.score >= PROMINENT_VOTE_THRESHOLD }
                    .take(PROMINENT_LIMIT)
                    .map { it.id },
                listedIds = sorted.filter { it.isListed }.mapTo(mutableSetOf()) { it.id },
            )
        }
    }
}

@Immutable
data class TeacherTagSelection(
    val tags: List<TeacherTag>,
    val limits: TeacherTagLimits,
    val authoredIds: Set<String>,
    val initialSelection: Set<String>,
    val selection: Set<String> = initialSelection,
    val drafts: List<String> = emptyList(),
) {
    val hasChanges: Boolean get() = selection != initialSelection || drafts.isNotEmpty()

    val pool: List<TeacherTag>
        get() = tags + drafts.map { title ->
            TeacherTag(id = draftTagId(title), title = title, category = TeacherTagCategory.CUSTOM, isPendingReview = true)
        }

    val agreeCount: Int get() = selection.size + drafts.size
    val isAtAgreeLimit: Boolean get() = agreeCount >= limits.maxAgree

    val customTagCount: Int
        get() = tags.count { it.id in authoredIds && (!it.isPendingReview || it.id in selection) } + drafts.size

    val creationLimit: TeacherTagLimitReached?
        get() = when {
            customTagCount >= limits.maxCustomTags -> TeacherTagLimitReached.CustomTags(limits.maxCustomTags)
            isAtAgreeLimit -> TeacherTagLimitReached.Agree(limits.maxAgree)
            else -> null
        }

    fun isSelected(tag: TeacherTag): Boolean =
        tag.id in selection || drafts.any { draftTagId(it) == tag.id }

    fun isEnabled(tag: TeacherTag): Boolean = isSelected(tag) || !isAtAgreeLimit

    fun toggled(tag: TeacherTag): TeacherTagSelection {
        val draft = drafts.indexOfFirst { draftTagId(it) == tag.id }
        return when {
            draft >= 0 -> copy(drafts = drafts.filterIndexed { index, _ -> index != draft })
            tag.id in selection -> copy(selection = selection - tag.id)
            !isAtAgreeLimit -> copy(selection = selection + tag.id)
            else -> this
        }
    }

    fun creating(title: String): TeacherTagSelection {
        if (creationLimit != null) return this
        if (drafts.any { TeacherTagTitle.key(it) == TeacherTagTitle.key(title) }) return this
        return copy(drafts = drafts + title)
    }

    fun votes(myVotes: Map<String, TeacherTagVote>): Map<String, TeacherTagVote> {
        val known = tags.mapTo(mutableSetOf()) { it.id }
        val kept = myVotes.filter { (id, vote) ->
            id !in known || (vote == TeacherTagVote.DISAGREE && id !in selection)
        }
        return kept + selection.filter { it in known }.associateWith { TeacherTagVote.AGREE }
    }

    companion object {
        fun from(board: TeacherTagsBoard): TeacherTagSelection {
            val snapshot = board.snapshot
            return TeacherTagSelection(
                tags = board.entries.map { it.tag },
                limits = snapshot.limits,
                authoredIds = snapshot.entries.filter { it.isAuthoredByMe }.mapTo(mutableSetOf()) { it.id },
                initialSelection = snapshot.myTagIds,
            )
        }
    }
}

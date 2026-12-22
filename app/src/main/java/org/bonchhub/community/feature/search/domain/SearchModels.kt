package org.bonchhub.community.feature.search.domain

import androidx.compose.runtime.Immutable

enum class SearchSectionId(val wire: String) {
    SETTINGS("settings"),
    ACTIONS("actions"),
    PEOPLE("people"),
    TASKS("tasks"),
    TEACHERS("teachers"),
    GROUP("group"),
    MESSAGES("messages"),
    ;

    companion object {
        fun of(wire: String?): SearchSectionId? = entries.firstOrNull { it.wire == wire }
    }
}

object SearchKind {
    const val SECTION = "section"
    const val SETTING = "setting"
    const val ACTION = "action"
    const val LINK = "link"
    const val PERSON = "person"
    const val CHAT = "chat"
    const val MESSAGE = "message"
    const val LETTER = "letter"
    const val TEACHER = "teacher"
    const val TASK = "task"
    const val GROUP_POST = "group_post"

    val catalog = setOf(SECTION, SETTING, ACTION, LINK)
}

@Immutable
data class SearchRange(val start: Int, val end: Int)

@Immutable
data class SearchSnippet(val text: String, val highlights: List<SearchRange>)

@Immutable
data class SearchItem(
    val id: String,
    val kind: String,
    val title: String,
    val titleHighlights: List<SearchRange> = emptyList(),
    val subtitle: String? = null,
    val path: List<String> = emptyList(),
    val icon: String? = null,
    val color: String? = null,
    val link: String? = null,
    val action: String? = null,
    val locked: String? = null,
    val snippet: SearchSnippet? = null,
    val userId: String? = null,
    val username: String? = null,
    val avatarUrl: String? = null,
    val isGroup: Boolean? = null,
    val sentAt: String? = null,
    val date: String? = null,
    val fileName: String? = null,
    val teacherId: Int? = null,
    val photoUrl: String? = null,
) {
    val isLocked: Boolean get() = locked != null

    val isCatalog: Boolean get() = kind in SearchKind.catalog

    fun forHistory(): SearchItem = copy(snippet = null, titleHighlights = emptyList())
}

@Immutable
data class SearchSection(
    val id: SearchSectionId,
    val title: String,
    val items: List<SearchItem>,
    val total: Int,
    val hasMore: Boolean,
    val nextCursor: String? = null,
)

@Immutable
data class SearchCorrection(val text: String, val kind: String)

@Immutable
data class SearchResponse(
    val query: String,
    val correction: SearchCorrection? = null,
    val topHit: SearchItem? = null,
    val sections: List<SearchSection> = emptyList(),
    val partial: List<SearchSectionId> = emptyList(),
) {
    val isEmpty: Boolean get() = topHit == null && sections.isEmpty()
}

const val SEARCH_QUERY_MAX_LENGTH = 200

fun normalizedSearchQuery(text: String): String =
    text.split(Regex("\\s+")).filter(String::isNotEmpty).joinToString(" ").take(SEARCH_QUERY_MAX_LENGTH)

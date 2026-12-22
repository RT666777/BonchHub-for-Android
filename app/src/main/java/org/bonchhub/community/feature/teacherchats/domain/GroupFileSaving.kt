package org.bonchhub.community.feature.teacherchats.domain

import androidx.compose.runtime.Immutable

@Immutable
sealed interface GroupFileFolder {
    data object Downloads : GroupFileFolder

    data class Picked(val treeUri: String, val label: String) : GroupFileFolder
}

fun groupFileSaveQueue(selected: List<GroupFileItem>, saved: Set<String>): List<GroupFileItem> =
    selected.distinctBy { it.url }.filter { it.url !in saved }

fun selectionAfterSelectAll(selected: Set<String>, visible: List<String>): Set<String> =
    if (visible.isNotEmpty() && selected.containsAll(visible)) selected - visible.toSet() else selected + visible

fun selectionStillListed(selected: Set<String>, listed: Collection<GroupFileItem>): Set<String> {
    if (selected.isEmpty()) return selected
    val ids = listed.mapTo(HashSet()) { it.id }
    return selected.filterTo(LinkedHashSet()) { it in ids }
}

fun groupFileFolderLabel(authority: String, documentId: String, displayName: String?): String? {
    if (authority == EXTERNAL_STORAGE_AUTHORITY) {
        val path = documentId.substringAfter(':', missingDelimiterValue = "").trim('/')
        if (path.isNotEmpty()) return path
    }
    return displayName?.takeIf { it.isNotBlank() }
}

@Immutable
data class GroupFileSaveReport(
    val saved: Int,
    val needsBrowser: Int,
    val failed: Int,
    val folderUnavailable: Boolean,
    val folder: GroupFileFolder,
) {
    val attempted: Int get() = saved + needsBrowser + failed
}

@Immutable
data class GroupFileSaveProgress(
    val total: Int,
    val done: Int,
    val currentUrl: String?,
    val queuedUrls: Set<String>,
)

private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"

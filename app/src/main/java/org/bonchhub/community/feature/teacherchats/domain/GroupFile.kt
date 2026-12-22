package org.bonchhub.community.feature.teacherchats.domain

import androidx.compose.runtime.Immutable
import java.time.Instant

@Immutable
data class GroupFiles(
    val groupName: String?,
    val files: List<GroupFileItem>,
)

@Immutable
data class GroupFileItem(
    val id: String,
    val entryId: String,
    val fileName: String,
    val url: String,
    val kind: GroupFileKind,
    val sender: String,
    val subject: String,
    val message: LkMessageText = LkMessageText.Empty,
    val sentAt: Instant?,
    val rawDate: String,
) {
    val note: String get() = message.plainText

    val isLinks: Boolean get() = kind == GroupFileKind.LINK
}

enum class GroupFileKind {
    PDF,
    DOCUMENT,
    SPREADSHEET,
    PRESENTATION,
    IMAGE,
    MEDIA,
    ARCHIVE,
    TEXT,
    OTHER,

    LINK,
}

fun groupFileKindOf(fileName: String, url: String = ""): GroupFileKind {
    val extension = extensionOf(fileName) ?: extensionOf(url.substringBefore('?').substringBefore('#').substringAfterLast('/'))
    return extension?.let(KindByExtension::get) ?: GroupFileKind.OTHER
}

fun extensionOf(name: String): String? {
    val trimmed = name.trim()
    val dot = trimmed.lastIndexOf('.')
    if (dot <= 0 || dot == trimmed.lastIndex) return null
    return trimmed.substring(dot + 1).lowercase()
}

private val KindByExtension: Map<String, GroupFileKind> = buildMap {
    put("pdf", GroupFileKind.PDF)
    listOf("doc", "docx", "rtf", "odt", "pages").forEach { put(it, GroupFileKind.DOCUMENT) }
    listOf("xls", "xlsx", "csv", "ods", "numbers").forEach { put(it, GroupFileKind.SPREADSHEET) }
    listOf("ppt", "pptx", "odp", "key").forEach { put(it, GroupFileKind.PRESENTATION) }
    listOf("jpg", "jpeg", "png", "heic", "gif", "bmp", "tiff", "webp", "svg")
        .forEach { put(it, GroupFileKind.IMAGE) }
    listOf("mp4", "mov", "m4v", "avi", "mkv", "mp3", "wav", "m4a", "aac", "ogg")
        .forEach { put(it, GroupFileKind.MEDIA) }
    listOf("zip", "rar", "7z", "tar", "gz").forEach { put(it, GroupFileKind.ARCHIVE) }
    listOf("txt", "md", "log").forEach { put(it, GroupFileKind.TEXT) }
}

package org.bonchhub.community.core.media

import androidx.compose.runtime.Immutable
import org.bonchhub.community.BuildConfig

@Immutable
sealed interface StatusEmoji {
    data class Unicode(val glyph: String) : StatusEmoji

    data class Custom(val url: String) : StatusEmoji
}

fun statusEmojiOf(emojiId: String?): StatusEmoji? {
    val value = emojiId?.trim().orEmpty()
    if (value.isEmpty()) return null
    return if (value.all { it.code < 128 }) {
        StatusEmoji.Custom(customEmojiUrl(value))
    } else {
        StatusEmoji.Unicode(value)
    }
}

private fun customEmojiUrl(fileName: String): String =
    "${BuildConfig.BASE_URL.trimEnd('/')}/get_media?file_path=media/statuses/$fileName"

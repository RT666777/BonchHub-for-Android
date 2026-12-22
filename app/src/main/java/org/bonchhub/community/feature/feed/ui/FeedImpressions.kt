package org.bonchhub.community.feature.feed.ui

import androidx.compose.foundation.lazy.LazyListLayoutInfo
import org.bonchhub.community.feature.feed.domain.FEED_POST_KEY_PREFIX

fun visibleFeedPosts(layout: LazyListLayoutInfo): Map<Long, Int> {
    val start = layout.viewportStartOffset
    val end = layout.viewportEndOffset
    return layout.visibleItemsInfo.mapNotNull { item ->
        val id = (item.key as? String)
            ?.takeIf { it.startsWith(FEED_POST_KEY_PREFIX) }
            ?.removePrefix(FEED_POST_KEY_PREFIX)
            ?.toLongOrNull()
            ?: return@mapNotNull null
        val visible = minOf(item.offset + item.size, end) - maxOf(item.offset, start)
        if (item.size > 0 && visible * 2 >= item.size) id to item.index else null
    }.toMap()
}

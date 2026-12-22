package org.bonchhub.community.feature.feed.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.bonchhub.community.R
import org.bonchhub.community.feature.feed.domain.FeedCount
import org.bonchhub.community.feature.feed.domain.feedCount

@Composable
fun countText(value: Int): String = when (val count = feedCount(value)) {
    is FeedCount.Exact -> count.value.toString()
    is FeedCount.Thousands -> stringResource(R.string.feed_count_thousands, count.text)
}

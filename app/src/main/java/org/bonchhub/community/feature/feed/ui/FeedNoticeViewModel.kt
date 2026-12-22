package org.bonchhub.community.feature.feed.ui

import androidx.lifecycle.ViewModel
import org.bonchhub.community.feature.feed.data.FeedImpressionTracker
import org.bonchhub.community.feature.feed.data.FeedNotice
import org.bonchhub.community.feature.feed.data.FeedNotices
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

@HiltViewModel
class FeedNoticeViewModel @Inject constructor(
    notices: FeedNotices,
    private val impressions: FeedImpressionTracker,
) : ViewModel() {
    val notices: Flow<FeedNotice> = notices.notices

    fun setVisible(owner: String, rows: Map<Long, Int>) = impressions.setVisible(owner, rows)

    fun endSession(owner: String) = impressions.endSession(owner)
}

package org.bonchhub.community.feature.feed.ui

import androidx.lifecycle.ViewModel
import org.bonchhub.community.core.coroutines.ApplicationScope
import org.bonchhub.community.core.settings.AppSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@HiltViewModel
class FeedTabViewModel @Inject constructor(
    private val settings: AppSettingsRepository,
    @param:ApplicationScope private val scope: CoroutineScope,
) : ViewModel() {
    val enabled: Flow<Boolean> = settings.settings.map { it.feedTabEnabled }

    fun setEnabled(enabled: Boolean) {
        scope.launch { settings.setFeedTabEnabled(enabled) }
    }
}

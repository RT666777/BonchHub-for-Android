package org.bonchhub.community.feature.wall.ui.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchChoiceSection
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.rememberBonchSheetHandle
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.wall.data.WallRepository
import org.bonchhub.community.feature.wall.domain.WallAudience
import org.bonchhub.community.feature.wall.domain.WallSettings
import org.bonchhub.community.feature.wall.ui.components.wallErrorText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class WallSettingsUiState(
    val settings: WallSettings? = null,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val failure: Exception? = null,
)

@HiltViewModel
class WallSettingsViewModel @Inject constructor(
    private val repository: WallRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(WallSettingsUiState())
    val uiState: StateFlow<WallSettingsUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        _uiState.update { it.copy(isLoading = true, failure = null) }
        viewModelScope.launch {
            try {
                val settings = repository.settings()
                _uiState.update { it.copy(settings = settings, isLoading = false) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _uiState.update { it.copy(isLoading = false, failure = error) }
            }
        }
    }

    fun setWhoCanPost(audience: WallAudience) = save { it.copy(whoCanPost = audience) }

    fun setWhoCanComment(audience: WallAudience) = save { it.copy(whoCanComment = audience) }

    private fun save(change: (WallSettings) -> WallSettings) {
        val previous = _uiState.value.settings ?: return
        val updated = change(previous)
        if (updated == previous) return
        _uiState.update { it.copy(settings = updated, isSaving = true, failure = null) }
        viewModelScope.launch {
            try {
                val saved = repository.updateSettings(updated)
                _uiState.update { it.copy(settings = saved, isSaving = false) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        settings = previous,
                        isSaving = false,
                        failure = error.takeUnless { e -> e.isShownAsRateLimitAlert },
                    )
                }
            }
        }
    }
}

fun LazyListScope.wallSettingsSection(
    state: WallSettingsUiState,
    onWhoCanPost: (WallAudience) -> Unit,
    onWhoCanComment: (WallAudience) -> Unit,
    onRetry: () -> Unit,
) {
    item(key = "wall-settings") {
        val accents = LocalAccentPalette.current
        var choosing by rememberSaveable { mutableStateOf<WallSettingField?>(null) }
        val settings = state.settings

        BonchListSection(
            header = stringResource(R.string.privacy_section_wall),
            footer = stringResource(R.string.wall_settings_footer),
        ) {
            when {
                settings != null -> {
                    AudienceRow(
                        icon = BonchIcons.Notes,
                        accent = accents.orange,
                        title = stringResource(R.string.wall_settings_who_can_post),
                        value = audienceLabel(settings.whoCanPost),
                        index = 0,
                        enabled = !state.isSaving,
                        onClick = { choosing = WallSettingField.POST },
                    )
                    AudienceRow(
                        icon = BonchIcons.Forum,
                        accent = accents.cyan,
                        title = stringResource(R.string.wall_settings_who_can_comment),
                        value = audienceLabel(settings.whoCanComment),
                        index = 1,
                        enabled = !state.isSaving,
                        onClick = { choosing = WallSettingField.COMMENT },
                    )
                }
                state.isLoading -> BonchListRow(shape = BonchListDefaults.RowShape) {
                    CircularProgressIndicator(modifier = Modifier.padding(4.dp).width(24.dp).height(24.dp), strokeWidth = 2.5.dp)
                    Spacer(Modifier.width(14.dp))
                    BonchRowText(title = stringResource(R.string.wall_settings_who_can_post))
                }
                else -> BonchListRow(shape = BonchListDefaults.RowShape, onClick = onRetry) {
                    BonchRowText(
                        title = stringResource(R.string.wall_settings_load_failed),
                        subtitle = stringResource(R.string.wall_retry),
                    )
                }
            }
            state.failure?.takeIf { settings != null }?.let { failure ->
                Text(
                    text = wallErrorText(failure),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                )
            }
        }

        if (settings != null) {
            when (choosing) {
                WallSettingField.POST -> AudienceSheet(
                    title = stringResource(R.string.wall_settings_who_can_post),
                    options = WallAudience.ForPosts,
                    selected = settings.whoCanPost,
                    onSelect = onWhoCanPost,
                    onDismiss = { choosing = null },
                )
                WallSettingField.COMMENT -> AudienceSheet(
                    title = stringResource(R.string.wall_settings_who_can_comment),
                    options = WallAudience.ForComments,
                    selected = settings.whoCanComment,
                    onSelect = onWhoCanComment,
                    onDismiss = { choosing = null },
                )
                null -> Unit
            }
        }
    }
}

private enum class WallSettingField { POST, COMMENT }

@Composable
private fun AudienceRow(
    icon: ImageVector,
    accent: AccentColors,
    title: String,
    value: String,
    index: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    BonchListRow(
        shape = BonchListDefaults.rowShape(index = index, count = 2),
        onClick = onClick.takeIf { enabled },
    ) {
        BonchRowIcon(icon = icon, container = accent.container, tint = accent.onContainer)
        Spacer(Modifier.width(14.dp))
        BonchRowText(title = title, subtitle = value, titleMaxLines = 1)
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AudienceSheet(
    title: String,
    options: List<WallAudience>,
    selected: WallAudience,
    onSelect: (WallAudience) -> Unit,
    onDismiss: () -> Unit,
) {
    val handle = rememberBonchSheetHandle()
    val scope = rememberCoroutineScope()
    val haptics = LocalHaptics.current

    BonchModalSheet(onDismissRequest = onDismiss, handle = handle) {
        BonchSheetColumn(title = title) {
            BonchChoiceSection(
                options = options,
                selected = selected,
                label = { audienceLabel(it) },
                onSelect = { audience ->
                    haptics.tick()
                    onSelect(audience)
                    scope.launch {
                        handle.close()
                        onDismiss()
                    }
                },
            )
        }
    }
}

@Composable
private fun audienceLabel(audience: WallAudience): String = stringResource(
    when (audience) {
        WallAudience.EVERYONE -> R.string.wall_audience_everyone
        WallAudience.CONTACTS -> R.string.wall_audience_contacts
        WallAudience.OWNER -> R.string.wall_audience_owner
        WallAudience.NOBODY -> R.string.wall_audience_nobody
    },
)

package org.bonchhub.community.feature.dating.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchConfirmSheet
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.BonchSwitchRow
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.dating.data.DatingRepository
import org.bonchhub.community.feature.dating.data.needsDatingMessage
import org.bonchhub.community.feature.dating.domain.DatingPhoto
import org.bonchhub.community.feature.dating.domain.DatingProfile
import org.bonchhub.community.feature.dating.domain.DatingProfileDraft
import org.bonchhub.community.feature.dating.domain.DatingRules
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

@Immutable
data class DatingEditorUiState(
    val draft: DatingProfileDraft? = null,
    val original: DatingProfileDraft? = null,
    val isSaving: Boolean = false,
    val error: Throwable? = null,
    val preview: DatingProfile? = null,
    val today: LocalDate = LocalDate.now(),
) {
    val hasChanges: Boolean get() = draft != null && draft != original
    val issues: List<DatingRules.Issue> get() = draft?.let(DatingRules::issues).orEmpty()
    val canSave: Boolean get() = hasChanges && issues.isEmpty() && !isSaving
}

@HiltViewModel
class DatingEditorViewModel @Inject constructor(
    private val repository: DatingRepository,
    private val clock: AppClock,
) : ViewModel() {
    private val draft = MutableStateFlow<DatingProfileDraft?>(null)
    private val original = MutableStateFlow<DatingProfileDraft?>(null)
    private val saving = MutableStateFlow(false)
    private val error = MutableStateFlow<Throwable?>(null)
    private val saved = Channel<Unit>(Channel.CONFLATED)
    val savedEvents = saved.receiveAsFlow()

    init {
        viewModelScope.launch {
            repository.state.collect { state ->
                val own = state.own ?: return@collect
                if (original.value == null) {
                    original.value = own.content
                    draft.value = own.content
                }
            }
        }
    }

    val uiState: StateFlow<DatingEditorUiState> = combine(draft, original, saving, error, repository.state) { current, base, busy, failure, state ->
        val today = clock.today()
        DatingEditorUiState(
            draft = current,
            original = base,
            isSaving = busy,
            error = failure,
            preview = current?.let { content ->
                val own = state.own
                DatingRules.preview(
                    draft = content,
                    userId = own?.userId.orEmpty(),
                    firstName = own?.firstName ?: state.firstName,
                    academic = own?.academic ?: state.viewerAcademic,
                    isVerifiedStudent = own?.isVerifiedStudent ?: state.viewerVerified,
                    today = today,
                )
            },
            today = today,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, DatingEditorUiState(today = clock.today()))

    fun update(transform: (DatingProfileDraft) -> DatingProfileDraft) {
        draft.value = draft.value?.let(transform)
        error.value = null
    }

    suspend fun uploadPhoto(uri: Uri): DatingPhoto = repository.uploadPhoto(uri)

    fun save() {
        val state = uiState.value
        val content = state.draft ?: return
        if (!state.canSave) return
        saving.value = true
        viewModelScope.launch {
            try {
                repository.update(content)
                saved.send(Unit)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                error.value = failure.takeIf { it.needsDatingMessage }
            } finally {
                saving.value = false
            }
        }
    }
}

private enum class EditorTab { EDIT, PREVIEW }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatingEditorRoute(onClose: () -> Unit, viewModel: DatingEditorViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = LocalHaptics.current
    val scope = rememberCoroutineScope()
    var discardAsked by remember { mutableStateOf(false) }
    val pagerState = rememberPagerState { EditorTab.entries.size }
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.savedEvents.collect {
            haptics.confirm()
            onClose()
        }
    }
    val close = { if (state.hasChanges) discardAsked = true else onClose() }
    BackHandler(onBack = close)

    DatingTheme {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                Column {
                    TopAppBar(
                        title = { Text(stringResource(R.string.dating_editor_title)) },
                        navigationIcon = {
                            IconButton(onClick = close) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.dating_close)) }
                        },
                        actions = {
                            if (state.isSaving) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.padding(horizontal = 16.dp).size(20.dp))
                            } else {
                                TextButton(onClick = viewModel::save, enabled = state.canSave) {
                                    Text(stringResource(R.string.dating_editor_save))
                                }
                            }
                        },
                    )
                    PrimaryTabRow(selectedTabIndex = pagerState.currentPage, containerColor = MaterialTheme.colorScheme.surface) {
                        EditorTab.entries.forEach { tab ->
                            Tab(
                                selected = pagerState.currentPage == tab.ordinal,
                                selectedContentColor = MaterialTheme.colorScheme.primary,
                                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                onClick = { scope.launch { pagerState.animateScrollToPage(tab.ordinal) } },
                                text = {
                                    Text(stringResource(if (tab == EditorTab.EDIT) R.string.dating_editor_tab_edit else R.string.dating_editor_tab_preview))
                                },
                            )
                        }
                    }
                }
            },
        ) { padding ->
            CenteredContent(modifier = Modifier.padding(padding)) {
                val draft = state.draft ?: return@CenteredContent
                HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                    when (EditorTab.entries[page]) {
                        EditorTab.EDIT -> EditorForm(draft, state, viewModel)
                        EditorTab.PREVIEW -> Column(
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .navigationBarsPadding()
                                .padding(horizontal = DatingMetrics.PageMargin, vertical = 8.dp),
                        ) {
                            state.preview?.let { DatingProfileCardColumn(it) }
                        }
                    }
                }
            }
        }
        if (discardAsked) {
            BonchConfirmSheet(
                icon = Icons.Filled.Close,
                title = stringResource(R.string.dating_editor_discard_title),
                confirmLabel = stringResource(R.string.dating_editor_discard),
                isDestructive = true,
                onConfirm = onClose,
                onDismiss = { discardAsked = false },
            )
        }
    }
}

@Composable
private fun EditorForm(draft: DatingProfileDraft, state: DatingEditorUiState, viewModel: DatingEditorViewModel) {
    val resources = LocalResources.current
    var interestsOpen by remember { mutableStateOf(false) }
    Column(
        verticalArrangement = Arrangement.spacedBy(32.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = DatingMetrics.PageMargin, vertical = 12.dp),
    ) {
        val notice = state.error?.let { datingErrorText(it) } ?: state.issues.firstOrNull()?.let { issueText(resources, it) }
        AnimatedVisibility(visible = notice != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.Info,
                    contentDescription = null,
                    tint = if (state.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    notice.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Section(stringResource(R.string.dating_editor_photos)) {
            DatingPhotoGrid(
                photos = draft.photos,
                onChange = { photos -> viewModel.update { it.copy(photos = photos) } },
                upload = viewModel::uploadPhoto,
                errorText = { datingErrorText(resources, it) },
            )
        }
        Section(stringResource(R.string.dating_editor_modes)) {
            DatingModesField(draft.modes) { modes -> viewModel.update { it.copy(modes = modes) } }
        }
        AnimatedVisibility(visible = DatingRules.needsGender(draft)) {
            Section(stringResource(R.string.dating_editor_gender)) {
                DatingGenderField(
                    gender = draft.gender,
                    audience = draft.audience,
                    onGender = { gender -> viewModel.update { it.copy(gender = gender) } },
                    onAudience = { audience -> viewModel.update { it.copy(audience = audience) } },
                )
            }
        }
        Section(stringResource(R.string.dating_editor_prompts)) {
            DatingPromptsField(draft.answers) { answers -> viewModel.update { it.copy(answers = answers) } }
        }
        Section(stringResource(R.string.dating_about)) {
            DatingAboutField(draft.about) { about -> viewModel.update { it.copy(about = about) } }
        }
        Section(stringResource(R.string.dating_editor_interests)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(BonchListDefaults.RowShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable { interestsOpen = true }
                    .padding(16.dp),
            ) {
                if (draft.interestIds.isEmpty()) {
                    Text(
                        stringResource(R.string.dating_editor_interests_none),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    DatingInterestFlow(draft.interestIds, emptySet(), Modifier.weight(1f))
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
            }
        }
        Section(stringResource(R.string.dating_editor_age)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(BonchListDefaults.RowShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(16.dp),
                ) {
                    Text(stringResource(R.string.dating_editor_age_on_card), modifier = Modifier.weight(1f))
                    draft.birthDate?.let { Text(yearsText(DatingRules.age(it, state.today)), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Icon(
                        BonchIcons.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(start = 10.dp).size(18.dp),
                    )
                }
                Text(stringResource(R.string.dating_editor_age_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Section(stringResource(R.string.dating_editor_study)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BonchSwitchRow(
                    shape = BonchListDefaults.RowShape,
                    checked = draft.showsAcademic,
                    onCheckedChange = { shows -> viewModel.update { it.copy(showsAcademic = shows) } },
                ) {
                    BonchRowText(title = stringResource(R.string.dating_editor_study_switch))
                }
                Text(stringResource(R.string.dating_editor_study_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (interestsOpen) {
        BonchModalSheet(onDismissRequest = { interestsOpen = false }) {
            BonchSheetColumn(title = stringResource(R.string.dating_editor_interests)) {
                DatingInterestsField(draft.interestIds, onChange = { ids -> viewModel.update { it.copy(interestIds = ids) } })
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DatingFieldTitle(title)
        content()
    }
}

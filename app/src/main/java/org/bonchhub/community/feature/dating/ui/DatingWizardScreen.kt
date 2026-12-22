package org.bonchhub.community.feature.dating.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.dating.data.DatingRepository
import org.bonchhub.community.feature.dating.data.needsDatingMessage
import org.bonchhub.community.feature.dating.domain.DatingPhoto
import org.bonchhub.community.feature.dating.domain.DatingProfile
import org.bonchhub.community.feature.dating.domain.DatingProfileDraft
import org.bonchhub.community.feature.dating.domain.DatingRules
import org.bonchhub.community.feature.dating.domain.DatingRules.WizardStep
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
data class DatingWizardUiState(
    val draft: DatingProfileDraft = DatingProfileDraft(),
    val step: WizardStep = WizardStep.MODES,
    val steps: List<WizardStep> = DatingRules.wizardSteps(DatingProfileDraft()),
    val isPublishing: Boolean = false,
    val error: Throwable? = null,
    val preview: DatingProfile? = null,
    val today: LocalDate = LocalDate.now(),
) {
    val index: Int get() = steps.indexOf(step).coerceAtLeast(0)
    val isFirst: Boolean get() = index == 0
}

@HiltViewModel
class DatingWizardViewModel @Inject constructor(
    private val repository: DatingRepository,
    private val clock: AppClock,
) : ViewModel() {
    private val publishing = MutableStateFlow(false)
    private val error = MutableStateFlow<Throwable?>(null)
    private val published = Channel<Unit>(Channel.CONFLATED)
    val publishedEvents = published.receiveAsFlow()

    val uiState: StateFlow<DatingWizardUiState> = combine(repository.wizard, repository.state, publishing, error) { wizard, state, busy, failure ->
        val today = clock.today()
        val draft = wizard.draft
        DatingWizardUiState(
            draft = draft,
            step = DatingRules.resumeStep(draft, wizard.step),
            steps = DatingRules.wizardSteps(draft),
            isPublishing = busy,
            error = failure,
            preview = DatingRules.preview(
                draft = draft,
                userId = state.userId.orEmpty(),
                firstName = state.firstName.ifBlank { state.own?.firstName.orEmpty() },
                academic = state.viewerAcademic,
                isVerifiedStudent = state.viewerVerified,
                today = today,
            ),
            today = today,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, DatingWizardUiState(today = clock.today()))

    fun update(transform: (DatingProfileDraft) -> DatingProfileDraft) {
        repository.updateWizard(transform(repository.wizard.value.draft))
    }

    suspend fun uploadPhoto(uri: Uri): DatingPhoto = repository.uploadPhoto(uri)

    fun advance() {
        val state = uiState.value
        if (state.isPublishing || !DatingRules.canAdvance(state.step, state.draft)) return
        error.value = null
        if (state.step != WizardStep.PREVIEW) {
            state.steps.getOrNull(state.index + 1)?.let(repository::setWizardStep)
            return
        }
        publishing.value = true
        viewModelScope.launch {
            try {
                repository.publish(state.draft)
                repository.showPublished()
                published.send(Unit)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Exception) {
                publishing.value = false
                error.value = failure.takeIf { it.needsDatingMessage }
            }
        }
    }

    fun back(): Boolean {
        val state = uiState.value
        if (state.isPublishing || state.isFirst) return false
        error.value = null
        repository.setWizardStep(state.steps[state.index - 1])
        return true
    }

    fun onPublishedLeft() = repository.clearWizard()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatingWizardRoute(
    onClose: (keptDraft: Boolean) -> Unit,
    onPublished: () -> Unit,
    viewModel: DatingWizardViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = LocalHaptics.current
    LaunchedEffect(viewModel) {
        viewModel.publishedEvents.collect {
            haptics.confirm()
            onPublished()
            viewModel.onPublishedLeft()
        }
    }
    val close = { if (!state.isPublishing) onClose(!state.draft.isEmpty) }
    BackHandler { if (!viewModel.back()) close() }

    DatingTheme {
        val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
        val scrolled = scrollBehavior.state.overlappedFraction > 0.01f
        val barColor by animateColorAsState(
            if (scrolled) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface,
            BonchMotion.EffectsColor,
            label = "wizard-bar",
        )
        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            topBar = {
                Column(Modifier.background(barColor)) {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent),
                        scrollBehavior = scrollBehavior,
                        title = { Text(stringResource(R.string.dating_wizard_title)) },
                        navigationIcon = {
                            IconButton(onClick = { if (!viewModel.back()) close() }) {
                                if (state.isFirst) {
                                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.dating_wizard_close_hint))
                                } else {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                                }
                            }
                        },
                        actions = {
                            if (!state.isFirst) {
                                IconButton(onClick = close) {
                                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.dating_wizard_close_hint))
                                }
                            }
                        },
                    )
                    val progress by animateFloatAsState(
                        (state.index + 1f) / state.steps.size.coerceAtLeast(1),
                        BonchMotion.Progress,
                        label = "wizard-progress",
                    )
                    val stepLabel = stringResource(R.string.dating_wizard_step, state.index + 1, state.steps.size)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(top = 4.dp, bottom = 8.dp)
                            .semantics { contentDescription = stepLabel },
                    )
                }
            },
        ) { padding ->
            CenteredContent(modifier = Modifier.padding(top = padding.calculateTopPadding())) {
              DatingBottomBarLayout(bar = { WizardButton(state, onClick = viewModel::advance) }) { barPadding ->
                AnimatedContent(
                    targetState = state.step,
                    transitionSpec = {
                        val forward = targetState.ordinal > initialState.ordinal
                        (slideInHorizontally(BonchMotion.Slide) { if (forward) it / 5 else -it / 5 } + fadeIn(BonchMotion.Effects)) togetherWith
                            (slideOutHorizontally(BonchMotion.Slide) { if (forward) -it / 5 else it / 5 } + fadeOut(BonchMotion.Effects))
                    },
                    label = "wizard-step",
                    modifier = Modifier.fillMaxSize(),
                ) { step ->
                    WizardPage(step, state, viewModel, barPadding)
                }
              }
            }
        }
    }
}

@Composable
private fun WizardButton(state: DatingWizardUiState, onClick: () -> Unit) {
    val skipping = DatingRules.isSkipping(state.step, state.draft)
    val enabled = DatingRules.canAdvance(state.step, state.draft)
    DatingBottomBar(imeAware = true) {
        Button(
            onClick = { if (!state.isPublishing) onClick() },
            enabled = enabled,
            colors = if (skipping) {
                ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.primary,
                )
            } else {
                ButtonDefaults.buttonColors()
            },
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (state.isPublishing) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                }
                Text(
                    stringResource(
                        when {
                            state.isPublishing -> R.string.dating_wizard_publishing
                            skipping -> R.string.dating_wizard_skip
                            state.step == WizardStep.PREVIEW -> R.string.dating_wizard_publish
                            else -> R.string.dating_wizard_next
                        },
                    ),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
private fun WizardPage(step: WizardStep, state: DatingWizardUiState, viewModel: DatingWizardViewModel, barPadding: PaddingValues) {
    val draft = state.draft
    Column(
        verticalArrangement = Arrangement.spacedBy(24.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp, bottom = barPadding.calculateBottomPadding()),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(step.titleRes), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(stringResource(step.subtitleRes), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val resources = LocalResources.current
        when (step) {
            WizardStep.MODES -> DatingModesField(draft.modes) { modes -> viewModel.update { it.copy(modes = modes) } }
            WizardStep.BIRTH_DATE -> DatingBirthDateField(draft.birthDate, state.today) { date -> viewModel.update { it.copy(birthDate = date) } }
            WizardStep.GENDER -> DatingGenderField(
                gender = draft.gender,
                audience = draft.audience,
                onGender = { gender -> viewModel.update { it.copy(gender = gender) } },
                onAudience = { audience -> viewModel.update { it.copy(audience = audience) } },
                showsNote = false,
            )
            WizardStep.PHOTOS -> DatingPhotoGrid(
                photos = draft.photos,
                onChange = { photos -> viewModel.update { it.copy(photos = photos) } },
                upload = viewModel::uploadPhoto,
                errorText = { datingErrorText(resources, it) },
            )
            WizardStep.PROMPTS -> DatingPromptsField(draft.answers) { answers -> viewModel.update { it.copy(answers = answers) } }
            WizardStep.ABOUT -> Column(verticalArrangement = Arrangement.spacedBy(28.dp)) {
                DatingAboutField(draft.about) { about -> viewModel.update { it.copy(about = about) } }
                DatingInterestsField(
                    ids = draft.interestIds,
                    onChange = { ids -> viewModel.update { it.copy(interestIds = ids) } },
                    title = stringResource(R.string.dating_wizard_interests),
                    hint = stringResource(R.string.dating_wizard_interests_hint),
                )
            }
            WizardStep.PREVIEW -> {
                state.preview?.let { DatingProfileCardColumn(it, sharedInterests = emptySet()) }
                state.error?.let { failure ->
                    Text(datingErrorText(failure), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

private val WizardStep.titleRes: Int
    get() = when (this) {
        WizardStep.MODES -> R.string.dating_wizard_modes
        WizardStep.BIRTH_DATE -> R.string.dating_wizard_birth
        WizardStep.GENDER -> R.string.dating_wizard_gender
        WizardStep.PHOTOS -> R.string.dating_wizard_photos
        WizardStep.PROMPTS -> R.string.dating_wizard_prompts
        WizardStep.ABOUT -> R.string.dating_wizard_about
        WizardStep.PREVIEW -> R.string.dating_wizard_preview
    }

private val WizardStep.subtitleRes: Int
    get() = when (this) {
        WizardStep.MODES -> R.string.dating_wizard_modes_subtitle
        WizardStep.BIRTH_DATE -> R.string.dating_wizard_birth_subtitle
        WizardStep.GENDER -> R.string.dating_wizard_gender_subtitle
        WizardStep.PHOTOS -> R.string.dating_wizard_photos_subtitle
        WizardStep.PROMPTS -> R.string.dating_wizard_prompts_subtitle
        WizardStep.ABOUT -> R.string.dating_wizard_about_subtitle
        WizardStep.PREVIEW -> R.string.dating_wizard_preview_subtitle
    }

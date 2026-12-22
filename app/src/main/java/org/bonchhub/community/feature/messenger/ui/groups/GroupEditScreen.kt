package org.bonchhub.community.feature.messenger.ui.groups

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchConfirmSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.media.ImageDownscaler
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.feature.messenger.data.MessengerRepository
import org.bonchhub.community.feature.messenger.domain.ChatGroup
import org.bonchhub.community.feature.messenger.domain.GroupTitleRule
import org.bonchhub.community.navigation.GroupEditDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class GroupEditUiState(
    val group: ChatGroup? = null,
    val title: String = "",
    val photo: ByteArray? = null,
    val removesPhoto: Boolean = false,
    val isPreparingPhoto: Boolean = false,
    val photoUnreadable: Boolean = false,
    val isSaving: Boolean = false,
    val failure: GroupFailure? = null,
) {
    val trimmedTitle: String get() = title.trim()

    val titleChanged: Boolean get() = group != null && trimmedTitle != group.title

    val hasChanges: Boolean get() = titleChanged || photo != null || removesPhoto

    val canSave: Boolean get() = trimmedTitle.isNotEmpty() && hasChanges && !isSaving && !isPreparingPhoto

    override fun equals(other: Any?): Boolean = other is GroupEditUiState &&
        group == other.group && title == other.title && (photo === other.photo || (photo != null &&
        other.photo != null && photo.contentEquals(other.photo))) && removesPhoto == other.removesPhoto &&
        isPreparingPhoto == other.isPreparingPhoto && photoUnreadable == other.photoUnreadable &&
        isSaving == other.isSaving && failure == other.failure

    override fun hashCode(): Int = listOf(group, title, photo?.size, removesPhoto, isSaving, failure).hashCode()
}

@HiltViewModel
class GroupEditViewModel @Inject constructor(
    private val repository: MessengerRepository,
    private val downscaler: ImageDownscaler,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val chatId = savedStateHandle.toRoute<GroupEditDestination>().chatId

    private val _uiState = MutableStateFlow(GroupEditUiState())
    val uiState: StateFlow<GroupEditUiState> = _uiState.asStateFlow()

    private val _saved = Channel<Unit>(Channel.CONFLATED)
    val saved: Flow<Unit> = _saved.receiveAsFlow()

    init {
        viewModelScope.launch {
            val first = repository.observeHeader(chatId).first { it?.group != null }?.group
            _uiState.update { it.copy(group = first, title = first?.title.orEmpty()) }
            repository.observeHeader(chatId).collect { header ->
                header?.group?.let { group -> _uiState.update { it.copy(group = group) } }
            }
        }
    }

    fun onTitleChanged(value: String) =
        _uiState.update { it.copy(title = GroupTitleRule.clamped(value.replace('\n', ' '))) }

    fun onPhotoPicked(uri: Uri) {
        _uiState.update { it.copy(isPreparingPhoto = true, photoUnreadable = false) }
        viewModelScope.launch {
            try {
                val jpeg = downscaler.squareJpeg(uri, GROUP_PHOTO_SIDE, GROUP_PHOTO_MAX_BYTES)
                _uiState.update { it.copy(photo = jpeg, removesPhoto = false, isPreparingPhoto = false) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _uiState.update { it.copy(isPreparingPhoto = false, photoUnreadable = true) }
            }
        }
    }

    fun onRemovePhoto() = _uiState.update { it.copy(photo = null, removesPhoto = it.group?.photo != null) }

    fun onDismissFailure() = _uiState.update { it.copy(failure = null) }

    fun onDismissPhotoUnreadable() = _uiState.update { it.copy(photoUnreadable = false) }

    fun onSave() {
        val state = _uiState.value
        if (!state.canSave) return
        _uiState.update { it.copy(isSaving = true, failure = null) }
        viewModelScope.launch {
            var operation = GroupOperation.RENAME
            try {
                if (state.titleChanged) repository.renameGroup(chatId, state.trimmedTitle)
                operation = GroupOperation.SET_AVATAR
                when {
                    state.photo != null -> repository.setGroupAvatar(chatId, state.photo)
                    state.removesPhoto -> repository.setGroupAvatar(chatId, null)
                }
                _uiState.update { it.copy(isSaving = false) }
                _saved.trySend(Unit)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _uiState.update { it.copy(isSaving = false, failure = groupFailureOf(error, operation)) }
            }
        }
    }
}

@Composable
fun GroupEditRoute(
    onBack: () -> Unit,
    viewModel: GroupEditViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.saved.collect { onBack() } }
    BackHandler(enabled = uiState.isSaving) {}

    DetailScaffold(
        title = stringResource(R.string.group_edit_title),
        onBack = { if (!uiState.isSaving) onBack() },
        actions = {
            IconButton(onClick = viewModel::onSave, enabled = uiState.canSave) {
                if (uiState.isSaving) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Check, contentDescription = stringResource(R.string.group_edit_save))
                }
            }
        },
    ) { padding ->
        CenteredContent(modifier = Modifier.padding(padding)) {
            LazyColumn(
                modifier = Modifier.collapsingAppBarScroll().fillMaxSize().imePadding(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 32.dp),
            ) {
                item(key = "identity") {
                    val group = uiState.group
                    GroupIdentityEditor(
                        title = uiState.title,
                        onTitleChanged = viewModel::onTitleChanged,
                        draft = uiState.photo,
                        current = group?.photo?.takeUnless { uiState.removesPhoto },
                        isPreparingPhoto = uiState.isPreparingPhoto,
                        onPhotoPicked = viewModel::onPhotoPicked,
                        onRemovePhoto = viewModel::onRemovePhoto.takeIf {
                            uiState.photo != null || (group?.photo != null && !uiState.removesPhoto)
                        },
                        enabled = !uiState.isSaving,
                        footer = null,
                        onDone = viewModel::onSave,
                    )
                }
            }
        }
    }

    uiState.failure?.let { failure ->
        GroupFailureSheet(failure = failure, onDismiss = viewModel::onDismissFailure, onRetry = viewModel::onSave)
    }
    if (uiState.photoUnreadable) {
        BonchConfirmSheet(
            icon = BonchIcons.Image,
            title = stringResource(R.string.group_error_avatar),
            body = stringResource(R.string.group_photo_unreadable),
            confirmLabel = stringResource(R.string.group_error_ok),
            onConfirm = viewModel::onDismissPhotoUnreadable,
            onDismiss = viewModel::onDismissPhotoUnreadable,
        )
    }
}

@HiltViewModel
class GroupAddMembersViewModel @Inject constructor(
    pickerFactory: GroupMemberPickerFactory,
    private val repository: MessengerRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val chatId = savedStateHandle.toRoute<org.bonchhub.community.navigation.GroupAddMembersDestination>().chatId

    val picker = pickerFactory.create(viewModelScope)

    private val _isAdding = MutableStateFlow(false)
    val isAdding: StateFlow<Boolean> = _isAdding.asStateFlow()

    private val _failure = MutableStateFlow<GroupFailure?>(null)
    val failure: StateFlow<GroupFailure?> = _failure.asStateFlow()

    private val _added = Channel<Unit>(Channel.CONFLATED)
    val added: Flow<Unit> = _added.receiveAsFlow()

    init {
        viewModelScope.launch {
            repository.observeMembers(chatId).collect { members ->
                picker.setExistingMembers(members.filter { it.isCurrent }.mapTo(HashSet()) { it.userId })
            }
        }
    }

    fun onAdd() {
        val ids = picker.state.value.selected.map { it.userId }
        if (ids.isEmpty() || _isAdding.value) return
        _isAdding.value = true
        viewModelScope.launch {
            try {
                repository.addGroupMembers(chatId, ids)
                _added.trySend(Unit)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                _failure.value = groupFailureOf(error, GroupOperation.ADD_MEMBERS)
            } finally {
                _isAdding.value = false
            }
        }
    }

    fun onDismissFailure() {
        _failure.value = null
    }
}

@Composable
fun GroupAddMembersRoute(
    onBack: () -> Unit,
    viewModel: GroupAddMembersViewModel = hiltViewModel(),
) {
    val picker by viewModel.picker.state.collectAsStateWithLifecycle()
    val isAdding by viewModel.isAdding.collectAsStateWithLifecycle()
    val failure by viewModel.failure.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.added.collect { onBack() } }

    DetailScaffold(
        title = stringResource(R.string.group_add_members_title),
        onBack = onBack,
        floatingActionButton = {
            if (picker.selected.isNotEmpty()) {
                androidx.compose.material3.ExtendedFloatingActionButton(
                    onClick = viewModel::onAdd,
                    icon = {
                        if (isAdding) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(BonchIcons.GroupAdd, contentDescription = null)
                        }
                    },
                    text = {
                        androidx.compose.material3.Text(
                            stringResource(R.string.group_add_members_confirm) + " · " + picker.selected.size,
                        )
                    },
                    modifier = Modifier.imePadding(),
                )
            }
        },
    ) { padding ->
        CenteredContent(modifier = Modifier.padding(padding)) {
            MemberPickerList(
                state = picker,
                onQueryChanged = viewModel.picker::onQueryChanged,
                onToggle = viewModel.picker::toggle,
                enabled = !isAdding,
            )
        }
    }

    failure?.let {
        GroupFailureSheet(
            failure = it,
            onDismiss = viewModel::onDismissFailure,
            name = picker::nameOf,
            onRemoveUnavailable = viewModel.picker::deselect,
            onRetry = viewModel::onAdd,
        )
    }
}

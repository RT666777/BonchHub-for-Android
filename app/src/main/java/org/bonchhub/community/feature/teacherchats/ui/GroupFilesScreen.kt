package org.bonchhub.community.feature.teacherchats.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Person
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import org.bonchhub.community.feature.teacherchats.domain.LkMessageText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchChoiceSection
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchSearchField
import org.bonchhub.community.core.designsystem.component.BonchSectionHeader
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.component.ErrorState
import org.bonchhub.community.core.designsystem.component.InPlaceSelectableText
import org.bonchhub.community.core.designsystem.component.InPlaceTextSelection
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.SearchQueryEffect
import org.bonchhub.community.core.designsystem.component.SectionSkeleton
import org.bonchhub.community.core.designsystem.component.StaleBanner
import org.bonchhub.community.core.designsystem.component.bonchListSection
import org.bonchhub.community.core.designsystem.component.inPlaceSelectionHost
import org.bonchhub.community.core.designsystem.component.rememberInPlaceTextSelection
import org.bonchhub.community.core.designsystem.component.rememberSettled
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.ScrollToTopHandler
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.core.ui.copyPlainText
import org.bonchhub.community.core.ui.formatShortDate
import org.bonchhub.community.core.ui.formatUpdatedAt
import org.bonchhub.community.core.ui.openFile
import org.bonchhub.community.core.ui.openUrl
import org.bonchhub.community.core.ui.shareFile
import org.bonchhub.community.feature.teacherchats.data.DOWNLOADS_SUBFOLDER
import org.bonchhub.community.feature.teacherchats.data.groupFilePickerStart
import org.bonchhub.community.feature.teacherchats.domain.GroupFileFolder
import org.bonchhub.community.feature.teacherchats.domain.GroupFileHeading
import org.bonchhub.community.feature.teacherchats.domain.GroupFileItem
import org.bonchhub.community.feature.teacherchats.domain.GroupFileKind
import org.bonchhub.community.feature.teacherchats.domain.GroupFileSaveProgress
import org.bonchhub.community.feature.teacherchats.domain.GroupFileSaveReport
import org.bonchhub.community.feature.teacherchats.domain.GroupFileSenderFilter
import org.bonchhub.community.feature.teacherchats.domain.GroupFileSenderSuggestion
import org.bonchhub.community.feature.teacherchats.domain.GroupFileStamp
import org.bonchhub.community.feature.teacherchats.domain.GroupFilesGrouping
import org.bonchhub.community.feature.teacherchats.domain.GroupFilesSort
import org.bonchhub.community.feature.teacherchats.domain.groupFileStamp
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun GroupFilesRoute(
    onBack: () -> Unit,
    viewModel: GroupFilesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        viewModel.onFolderPicked(tree)
    }
    var showsFolderSheet by rememberSaveable { mutableStateOf(false) }

    val fetchFailed = stringResource(R.string.group_files_fetch_failed)
    val noViewer = stringResource(R.string.group_files_no_viewer)
    val folderRefused = stringResource(R.string.group_files_folder_refused)
    val folderUnavailable = stringResource(R.string.group_files_folder_unavailable)
    val folderUnavailableAction = stringResource(R.string.group_files_folder_unavailable_action)
    val downloadsLabel = downloadsFolderLabel()
    val pickedLabel = stringResource(R.string.group_files_folder_picked)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is GroupFilesEvent.Open ->
                    if (!context.openFile(event.uri, event.mimeType)) snackbarHostState.showSnackbar(noViewer)
                is GroupFilesEvent.Share -> context.shareFile(event.uri, event.mimeType)
                is GroupFilesEvent.OpenInBrowser -> context.openUrl(event.url)
                GroupFilesEvent.FetchFailed -> snackbarHostState.showSnackbar(fetchFailed)
                GroupFilesEvent.FolderRefused -> snackbarHostState.showSnackbar(folderRefused)
                is GroupFilesEvent.SaveReported -> if (event.report.folderUnavailable) {
                    val result = snackbarHostState.showSnackbar(folderUnavailable, actionLabel = folderUnavailableAction)
                    if (result == SnackbarResult.ActionPerformed) showsFolderSheet = true
                } else {
                    val folder = folderLabel(event.report.folder, downloadsLabel, pickedLabel)
                    snackbarHostState.showSnackbar(context.saveReportText(event.report, folder))
                }
            }
        }
    }

    BackHandler(enabled = uiState.isSelecting, onBack = viewModel::onEndSelection)

    GroupFilesScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onQueryChanged = viewModel::onQueryChanged,
        onKindSelected = viewModel::onKindSelected,
        onSortSelected = viewModel::onSortSelected,
        onGroupingSelected = viewModel::onGroupingSelected,
        onResetKind = { viewModel.onKindSelected(null) },
        onSenderSelected = viewModel::onSenderSelected,
        onSenderCleared = viewModel::onSenderCleared,
        onOpen = viewModel::onOpen,
        onShare = viewModel::onShare,
        onSave = viewModel::onSave,
        onStartSelection = viewModel::onStartSelection,
        onToggleSelected = viewModel::onToggleSelected,
        onSelectAll = viewModel::onSelectAll,
        onEndSelection = viewModel::onEndSelection,
        onSaveSelected = viewModel::onSaveSelected,
        onCancelSaving = viewModel::onCancelSaving,
        onChangeFolder = { showsFolderSheet = true },
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
    )

    if (showsFolderSheet) {
        FolderSheet(
            folder = uiState.folder,
            onUseDownloads = viewModel::onUseDownloads,
            onPick = {
                showsFolderSheet = false
                pickFolder.launch(groupFilePickerStart(uiState.folder))
            },
            onDismiss = { showsFolderSheet = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupFilesScreen(
    uiState: GroupFilesUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onQueryChanged: (String) -> Unit,
    onKindSelected: (GroupFileKind?) -> Unit,
    onSortSelected: (GroupFilesSort) -> Unit,
    onGroupingSelected: (GroupFilesGrouping) -> Unit,
    onResetKind: () -> Unit,
    onSenderSelected: (GroupFileSenderFilter) -> Unit,
    onSenderCleared: () -> Unit,
    onOpen: (GroupFileItem) -> Unit,
    onShare: (GroupFileItem) -> Unit,
    onSave: (GroupFileItem) -> Unit,
    onStartSelection: (GroupFileItem?) -> Unit,
    onToggleSelected: (GroupFileItem) -> Unit,
    onSelectAll: () -> Unit,
    onEndSelection: () -> Unit,
    onSaveSelected: () -> Unit,
    onCancelSaving: () -> Unit,
    onChangeFolder: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
) {
    val listState = rememberLazyListState()
    val searchState = rememberTextFieldState()
    SearchQueryEffect(searchState, onQueryChanged)

    val scope = rememberCoroutineScope()
    val haptics = LocalHaptics.current
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val linkCopied = stringResource(R.string.group_files_link_copied)
    val textCopied = stringResource(R.string.group_files_text_copied)
    val linksCopied = stringResource(R.string.group_files_links_copied)
    val textSelection = rememberInPlaceTextSelection()

    var showsDisplaySheet by rememberSaveable { mutableStateOf(false) }
    var expandedMessages by rememberSaveable(stateSaver = ExpandedMessagesSaver) { mutableStateOf(emptySet<String>()) }
    val toggleMessage: (GroupFileItem) -> Unit = { file ->
        haptics.tick()
        textSelection.end()
        expandedMessages = if (file.entryId in expandedMessages) expandedMessages - file.entryId else expandedMessages + file.entryId
    }
    var actionsFor by rememberSaveable { mutableStateOf<String?>(null) }

    val scrollHome: () -> Unit = { scope.launch { listState.scrollToItem(0) } }

    val hasFiles = uiState.totalCount > 0

    val selectSender: (GroupFileSenderFilter) -> Unit = { filter ->
        haptics.tick()
        searchState.clearText()
        onSenderSelected(filter)
        scrollHome()
    }
    val clearSender: () -> Unit = {
        haptics.tick()
        onSenderCleared()
        scrollHome()
    }

    val selection = uiState.selection
    val folderName = folderLabel(uiState.folder)

    DetailScaffold(
        title = when {
            selection == null -> stringResource(R.string.group_files_title)
            selection.isEmpty() -> stringResource(R.string.group_files_select_prompt)
            else -> stringResource(R.string.group_files_selected, selection.size)
        },
        onBack = if (selection != null) onEndSelection else onBack,
        snackbarHostState = snackbarHostState,
        actions = {
            AnimatedVisibility(visible = hasFiles, enter = fadeIn(BonchMotion.Effects), exit = fadeOut(BonchMotion.Effects)) {
                if (selection != null) {
                    IconButton(
                        onClick = {
                            haptics.tick()
                            onSelectAll()
                        },
                    ) {
                        Icon(imageVector = BonchIcons.SelectAll, contentDescription = stringResource(R.string.group_files_select_all))
                    }
                } else {
                    Row {
                        IconButton(onClick = { onStartSelection(null) }) {
                            Icon(imageVector = BonchIcons.Checklist, contentDescription = stringResource(R.string.group_files_select))
                        }
                        IconButton(onClick = { showsDisplaySheet = true }) {
                            Icon(
                                imageVector = BonchIcons.FilterList,
                                contentDescription = stringResource(R.string.group_files_display),
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        ScrollToTopHandler(listState)

        CenteredContent(modifier = Modifier.padding(padding)) {
            Column(modifier = Modifier.fillMaxSize()) {
                AnimatedVisibility(
                    visible = hasFiles,
                    enter = fadeIn(BonchMotion.Effects) + expandVertically(BonchMotion.Expand),
                    exit = fadeOut(BonchMotion.Effects) + shrinkVertically(BonchMotion.Expand),
                ) {
                    Column {
                        BonchSearchField(
                            state = searchState,
                            placeholder = stringResource(R.string.group_files_search),
                        )
                        if (uiState.kinds.size > 1 || uiState.sender != null) {
                            FilterChips(
                                kinds = uiState.kinds.takeIf { it.size > 1 }.orEmpty(),
                                selected = uiState.kind,
                                sender = uiState.sender,
                                onSelect = { kind ->
                                    haptics.tick()
                                    onKindSelected(kind)
                                    scrollHome()
                                },
                                onClearSender = clearSender,
                            )
                        }
                    }
                }

                val settled = rememberSettled(key = uiState.files != null)
                val phase = when {
                    uiState.files != null && hasFiles -> Phase.CONTENT
                    uiState.files != null -> Phase.EMPTY
                    uiState.status.isLoading -> Phase.SKELETON
                    uiState.status.hasFailed -> Phase.ERROR
                    !settled -> Phase.PENDING
                    else -> Phase.EMPTY
                }

                PullToRefreshBox(
                    isRefreshing = uiState.status.isRefreshing,
                    onRefresh = {
                        haptics.threshold()
                        onRefresh()
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    AnimatedContent(
                        targetState = phase,
                        transitionSpec = { fadeIn(BonchMotion.Effects) togetherWith fadeOut(BonchMotion.Effects) },
                        label = "group-files-phase",
                    ) { current ->
                        when (current) {
                            Phase.CONTENT -> FileList(
                                uiState = uiState,
                                listState = listState,
                                expandedMessages = expandedMessages,
                                onOpen = { file ->
                                    when {
                                        uiState.isSelecting -> if (!file.isLinks) {
                                            haptics.tick()
                                            onToggleSelected(file)
                                        }
                                        file.isLinks && file.url.isEmpty() -> toggleMessage(file)
                                        else -> onOpen(file)
                                    }
                                },
                                onToggleMessage = toggleMessage,
                                onOpenLink = { context.openUrl(it) },
                                textSelection = textSelection,
                                onMore = {
                                    textSelection.end()
                                    actionsFor = it.id
                                },
                                onSearchAllKinds = {
                                    onResetKind()
                                    scrollHome()
                                },
                                onSuggestionSelected = { selectSender(it.filter) },
                                onClearSender = clearSender,
                            )

                            Phase.SKELETON -> SectionSkeleton()

                            Phase.ERROR -> FullPage {
                                uiState.status.error?.let { ErrorState(error = it, onRetry = onRetry) }
                            }

                            Phase.EMPTY -> FullPage {
                                MessageState(
                                    icon = BonchIcons.Folder,
                                    title = stringResource(R.string.group_files_empty_title),
                                    body = stringResource(R.string.group_files_empty_body),
                                )
                            }

                            Phase.PENDING -> Box(Modifier.fillMaxSize())
                        }
                    }
                }

                val progress = uiState.saveProgress
                AnimatedVisibility(
                    visible = progress != null || selection != null,
                    enter = expandVertically(BonchMotion.Expand) + fadeIn(BonchMotion.Effects),
                    exit = shrinkVertically(BonchMotion.Expand) + fadeOut(BonchMotion.Effects),
                ) {
                    SaveBar(
                        progress = progress,
                        isSelecting = selection != null,
                        hasSelection = !selection.isNullOrEmpty(),
                        toSave = uiState.toSave.size,
                        alreadySaved = uiState.selectedAlreadySaved,
                        folderName = folderName,
                        onSave = {
                            haptics.confirm()
                            onSaveSelected()
                        },
                        onCancelSaving = onCancelSaving,
                        onChangeFolder = onChangeFolder,
                    )
                }
            }
        }
    }

    if (showsDisplaySheet) {
        DisplaySheet(
            sort = uiState.sort,
            grouping = uiState.grouping,
            onSortSelected = { sort ->
                haptics.tick()
                onSortSelected(sort)
                scrollHome()
            },
            onGroupingSelected = { grouping ->
                haptics.tick()
                onGroupingSelected(grouping)
                scrollHome()
            },
            onDismiss = { showsDisplaySheet = false },
        )
    }

    val selected = actionsFor?.let { id -> uiState.files?.files?.firstOrNull { it.id == id } }
    LaunchedEffect(actionsFor, selected, uiState.files) {
        if (actionsFor != null && selected == null && uiState.files != null) actionsFor = null
    }
    if (selected != null && selected.isLinks) {
        val dismiss = { actionsFor = null }
        val links = selected.message.links
        BonchActionSheet(
            title = selected.fileName.ifEmpty { pluralStringResource(R.plurals.group_files_links, links.size, links.size) },
            subtitle = listOfNotNull(
                selected.sender.takeIf { it.isNotEmpty() },
                selected.sentAt?.let { stampText(groupFileStamp(it, uiState.today)) },
            ).joinToString(" · ").takeIf { it.isNotEmpty() },
            onDismiss = dismiss,
            actions = links.map { link ->
                BonchAction(
                    icon = BonchIcons.OpenInNew,
                    label = if (links.size == 1) stringResource(R.string.group_files_action_browser) else link.title,
                    onClick = {
                        dismiss()
                        context.openUrl(link.url)
                    },
                )
            } + BonchAction(
                icon = BonchIcons.Link,
                label = stringResource(if (links.size == 1) R.string.message_action_copy_link else R.string.message_action_copy_links),
                onClick = {
                    dismiss()
                    haptics.confirm()
                    scope.launch {
                        val copied = clipboard.copyPlainText(links.joinToString("\n") { it.url })
                        if (copied) snackbarHostState.showSnackbar(if (links.size == 1) linkCopied else linksCopied)
                    }
                },
            ) + noteActions(
                note = selected.note,
                onCopy = {
                    dismiss()
                    haptics.confirm()
                    scope.launch {
                        if (clipboard.copyPlainText(selected.note)) snackbarHostState.showSnackbar(textCopied)
                    }
                },
                onSelect = {
                    dismiss()
                    textSelection.begin(selected.id)
                },
            ),
        )
    } else if (selected != null) {
        val dismiss = { actionsFor = null }
        BonchActionSheet(
            title = selected.fileName,
            subtitle = listOfNotNull(
                selected.sender.takeIf { it.isNotEmpty() },
                selected.sentAt?.let { stampText(groupFileStamp(it, uiState.today)) },
            ).joinToString(" · ").takeIf { it.isNotEmpty() },
            onDismiss = dismiss,
            actions = listOf(
                BonchAction(
                    icon = BonchIcons.OpenInNew,
                    label = stringResource(R.string.group_files_action_open),
                    onClick = {
                        dismiss()
                        onOpen(selected)
                    },
                ),
                BonchAction(
                    icon = BonchIcons.Share,
                    label = stringResource(R.string.group_files_action_share),
                    onClick = {
                        dismiss()
                        onShare(selected)
                    },
                ),
            ) + saveActions(
                isSaved = selected.url in uiState.savedUrls,
                isQueued = uiState.isQueued(selected) || uiState.isBusy(selected),
                folderName = folderName,
                onSave = {
                    dismiss()
                    haptics.confirm()
                    onSave(selected)
                },
            ) + listOf(
                BonchAction(
                    icon = BonchIcons.Checklist,
                    label = stringResource(R.string.group_files_action_select),
                    onClick = {
                        dismiss()
                        onStartSelection(selected)
                    },
                ),
                BonchAction(
                    icon = BonchIcons.Link,
                    label = stringResource(R.string.group_files_action_copy_link),
                    onClick = {
                        dismiss()
                        haptics.confirm()
                        scope.launch {
                            if (clipboard.copyPlainText(selected.url)) snackbarHostState.showSnackbar(linkCopied)
                        }
                    },
                ),
                BonchAction(
                    icon = BonchIcons.Language,
                    label = stringResource(R.string.group_files_action_browser),
                    onClick = {
                        dismiss()
                        context.openUrl(selected.url)
                    },
                ),
            ) + noteActions(
                note = selected.note,
                onCopy = {
                    dismiss()
                    haptics.confirm()
                    scope.launch {
                        if (clipboard.copyPlainText(selected.note)) snackbarHostState.showSnackbar(textCopied)
                    }
                },
                onSelect = {
                    dismiss()
                    textSelection.begin(selected.id)
                },
            ),
        )
    }
}

@Composable
private fun saveActions(isSaved: Boolean, isQueued: Boolean, folderName: String, onSave: () -> Unit): List<BonchAction> =
    if (isSaved || isQueued) {
        emptyList()
    } else {
        listOf(
            BonchAction(
                icon = BonchIcons.Download,
                label = stringResource(R.string.group_files_action_save),
                detail = stringResource(R.string.group_files_action_save_detail, folderName),
                onClick = onSave,
            ),
        )
    }

@Composable
private fun noteActions(note: String, onCopy: () -> Unit, onSelect: () -> Unit): List<BonchAction> =
    if (note.isEmpty()) {
        emptyList()
    } else {
        listOf(
            BonchAction(
                icon = BonchIcons.ContentCopy,
                label = stringResource(R.string.message_action_copy_text),
                onClick = onCopy,
            ),
            BonchAction(
                icon = BonchIcons.SelectAll,
                label = stringResource(R.string.message_action_select_text),
                onClick = onSelect,
            ),
        )
    }

private enum class Phase { PENDING, SKELETON, CONTENT, EMPTY, ERROR }

@Composable
private fun FileList(
    uiState: GroupFilesUiState,
    listState: LazyListState,
    textSelection: InPlaceTextSelection,
    expandedMessages: Set<String>,
    onOpen: (GroupFileItem) -> Unit,
    onMore: (GroupFileItem) -> Unit,
    onToggleMessage: (GroupFileItem) -> Unit,
    onOpenLink: (String) -> Unit,
    onSearchAllKinds: () -> Unit,
    onSuggestionSelected: (GroupFileSenderSuggestion) -> Unit,
    onClearSender: () -> Unit,
) {
    val teachersHeader = stringResource(R.string.group_files_teachers)
    LazyColumn(
        state = listState,
        modifier = Modifier
            .collapsingAppBarScroll()
            .fillMaxSize()
            .inPlaceSelectionHost(textSelection),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp),
    ) {
        if (uiState.status.hasFailed) {
            item(key = "stale", contentType = "stale") { StaleBanner() }
        }

        if (uiState.suggestions.isNotEmpty()) {
            bonchListSection(
                items = uiState.suggestions,
                sectionKey = "teachers",
                key = { it.key },
                header = teachersHeader,
            ) { suggestion, shape ->
                SenderSuggestionRow(
                    suggestion = suggestion,
                    shape = shape,
                    onClick = { onSuggestionSelected(suggestion) },
                )
            }
        }

        if (uiState.isSenderMissed) {
            item(key = "sender-missed", contentType = "nothing-found") {
                SenderMissed(sender = uiState.sender ?: return@item, onShowAll = onClearSender)
            }
        } else if (uiState.isNarrowedToNothing) {
            item(key = "nothing-found", contentType = "nothing-found") {
                NothingFound(query = uiState.query, kind = uiState.kind, onSearchAllKinds = onSearchAllKinds)
            }
        }

        uiState.sections.forEach { section ->
            section.heading?.let { heading ->
                item(key = "${section.key}-header", contentType = "section-header") {
                    BonchSectionHeader(text = headingText(heading))
                }
            }
            bonchListSection(
                items = section.files,
                sectionKey = section.key,
                key = { it.id },
            ) { file, shape ->
                GroupFileRow(
                    file = file,
                    shape = shape,
                    today = uiState.today,
                    showsSubject = uiState.grouping != GroupFilesGrouping.SUBJECT,
                    showsSender = uiState.grouping != GroupFilesGrouping.SENDER,
                    isContinuation = file.id in section.continuations,
                    isMessageExpanded = file.entryId in expandedMessages,
                    isOpening = uiState.isBusy(file),
                    saveState = when {
                        file.url in uiState.savedUrls -> SaveState.SAVED
                        uiState.isQueued(file) -> SaveState.QUEUED
                        else -> SaveState.NONE
                    },
                    isSelected = uiState.selection?.contains(file.id),
                    textSelection = textSelection,
                    onClick = { onOpen(file) },
                    onLongClick = if (uiState.isSelecting) null else { { onMore(file) } },
                    onToggleMessage = { onToggleMessage(file) },
                    onOpenLink = onOpenLink,
                )
            }
        }

        if (uiState.sections.isNotEmpty()) {
            item(key = "summary", contentType = "summary") { Summary(uiState) }
        }
    }
}

@Composable
private fun GroupFileRow(
    file: GroupFileItem,
    shape: Shape,
    today: LocalDate,
    showsSubject: Boolean,
    showsSender: Boolean,
    isContinuation: Boolean,
    isMessageExpanded: Boolean,
    isOpening: Boolean,
    saveState: SaveState,
    isSelected: Boolean?,
    textSelection: InPlaceTextSelection,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onToggleMessage: () -> Unit,
    onOpenLink: (String) -> Unit,
) {
    val isSelecting = textSelection.isActive(file.id)
    val showsContext = !isContinuation
    val showsMessage = showsContext && !file.message.isEmpty
    BonchListRow(
        shape = shape,
        onClick = onClick.takeUnless { isSelecting },
        onLongClick = onLongClick.takeUnless { isSelecting },
        containerColor = if (isSelected == true) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = if (isContinuation) 10.dp else 14.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FileKindGlyph(kind = file.kind, isOpening = isOpening, isSelected = isSelected == true)
                Spacer(Modifier.width(GlyphGap))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = file.fileName.ifEmpty {
                                pluralStringResource(R.plurals.group_files_links, file.message.links.size, file.message.links.size)
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.MiddleEllipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        SaveMark(saveState)
                        Text(
                            text = file.sentAt?.let { stampText(groupFileStamp(it, today)) } ?: file.rawDate,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    if (showsContext && showsSubject && file.subject.isNotEmpty()) {
                        MetaLine(icon = BonchIcons.MenuBook, text = file.subject)
                    }
                    if (showsContext && showsSender && file.sender.isNotEmpty()) {
                        MetaLine(icon = Icons.Outlined.Person, text = file.sender)
                    }
                }
            }
            if (showsMessage) {
                Spacer(Modifier.height(10.dp))
                MessageTile(
                    message = file.message,
                    key = file.id,
                    isExpanded = isMessageExpanded,
                    textSelection = textSelection,
                    onToggle = onToggleMessage,
                    onOpenLink = onOpenLink,
                )
            }
        }
    }
}

@Composable
private fun MetaLine(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MessageTile(
    message: LkMessageText,
    key: String,
    isExpanded: Boolean,
    textSelection: InPlaceTextSelection,
    onToggle: () -> Unit,
    onOpenLink: (String) -> Unit,
) {
    val tileColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val linkColor = MaterialTheme.colorScheme.primary
    val latestOpenLink by rememberUpdatedState(onOpenLink)
    val text = remember(message, linkColor) {
        buildAnnotatedString {
            message.runs.forEach { run ->
                val style = SpanStyle(
                    fontWeight = if (run.isBold) FontWeight.Bold else null,
                    fontStyle = if (run.isItalic) FontStyle.Italic else null,
                )
                val link = run.link
                if (link == null) {
                    withStyle(style) { append(run.text) }
                } else {
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = link,
                            styles = TextLinkStyles(style = style.merge(SpanStyle(color = linkColor))),
                            linkInteractionListener = { latestOpenLink(link) },
                        ),
                    ) { append(run.text) }
                }
            }
        }
    }
    var isTruncated by remember(message) { mutableStateOf(false) }
    val canToggle = isExpanded || isTruncated
    val expandLabel = stringResource(R.string.group_files_message_expand_label)
    val collapseLabel = stringResource(R.string.group_files_message_collapse_label)
    val isSelectingText = textSelection.isActive(key)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MessageTileShape)
            .background(tileColor)
            .then(
                if (canToggle && !isSelectingText) {
                    Modifier.clickable(onClickLabel = if (isExpanded) collapseLabel else expandLabel, onClick = onToggle)
                } else {
                    Modifier
                },
            )
            .animateContentSize(BonchMotion.Expand)
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        val style = MaterialTheme.typography.bodyMedium
        if (isSelectingText) {
            InPlaceSelectableText(
                text = message.plainText,
                key = key,
                selection = textSelection,
                style = style,
                color = MaterialTheme.colorScheme.onSurface,
            )
        } else {
            Box {
                Text(
                    text = text,
                    style = style,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (isExpanded) Int.MAX_VALUE else MESSAGE_COLLAPSED_LINES,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { layout -> if (!isExpanded) isTruncated = layout.hasVisualOverflow },
                )
                if (!isExpanded && isTruncated) {
                    Text(
                        text = stringResource(R.string.group_files_message_more),
                        style = style,
                        color = linkColor,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .background(Brush.horizontalGradient(0f to tileColor.copy(alpha = 0f), 0.35f to tileColor))
                            .padding(start = 28.dp),
                    )
                }
            }
        }
        if (isExpanded && !isSelectingText) {
            Text(
                text = stringResource(R.string.group_files_message_collapse),
                style = MaterialTheme.typography.bodyMedium,
                color = linkColor,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun FileKindGlyph(kind: GroupFileKind, isOpening: Boolean, isSelected: Boolean, modifier: Modifier = Modifier) {
    val colors = kindColors(kind)
    Box(
        modifier = modifier
            .size(GlyphSize)
            .clip(CircleShape)
            .background(if (isSelected) MaterialTheme.colorScheme.primary else colors.container),
        contentAlignment = Alignment.Center,
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(22.dp),
            )
        } else if (isOpening) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = colors.onContainer,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                imageVector = kindIcon(kind),
                contentDescription = null,
                tint = colors.onContainer,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun FilterChips(
    kinds: List<GroupFileKind>,
    selected: GroupFileKind?,
    sender: GroupFileSenderFilter?,
    onSelect: (GroupFileKind?) -> Unit,
    onClearSender: () -> Unit,
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (sender != null) {
            item(key = "sender") {
                val clear = stringResource(R.string.group_files_sender_clear, sender.title)
                InputChip(
                    selected = true,
                    onClick = onClearSender,
                    label = { Text(sender.title) },
                    avatar = {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            modifier = Modifier.size(InputChipDefaults.AvatarSize),
                        )
                    },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = clear,
                            modifier = Modifier.size(InputChipDefaults.IconSize),
                        )
                    },
                )
            }
        }
        if (kinds.isNotEmpty()) {
            item(key = "all") {
                FilterChip(
                    selected = selected == null,
                    onClick = { onSelect(null) },
                    label = { Text(stringResource(R.string.group_files_kind_all)) },
                )
            }
        }
        items(kinds, key = { it.name }) { kind ->
            FilterChip(
                selected = selected == kind,
                onClick = { onSelect(kind) },
                label = { Text(kindLabel(kind)) },
                leadingIcon = {
                    Icon(
                        imageVector = kindIcon(kind),
                        contentDescription = null,
                        tint = kindColors(kind).accent,
                        modifier = Modifier.size(18.dp),
                    )
                },
            )
        }
    }
}

@Composable
private fun SenderSuggestionRow(suggestion: GroupFileSenderSuggestion, shape: Shape, onClick: () -> Unit) {
    BonchListRow(shape = shape, onClick = onClick) {
        BonchAvatar(name = suggestion.title, size = GlyphSize, photoUrl = suggestion.avatarUrl)
        Spacer(Modifier.width(14.dp))
        BonchRowText(
            title = suggestion.title,
            subtitle = pluralStringResource(R.plurals.group_files_count, suggestion.fileCount, suggestion.fileCount),
            titleMaxLines = 1,
        )
    }
}

@Composable
private fun SenderMissed(sender: GroupFileSenderFilter, onShowAll: () -> Unit) {
    MessageState(
        icon = Icons.Default.Person,
        title = sender.title,
        body = stringResource(R.string.group_files_sender_missed),
        action = { OutlinedButton(onClick = onShowAll) { Text(stringResource(R.string.group_files_show_all)) } },
        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
    )
}

@Composable
private fun NothingFound(query: String, kind: GroupFileKind?, onSearchAllKinds: () -> Unit) {
    MessageState(
        icon = BonchIcons.Folder,
        title = stringResource(
            if (query.isBlank()) R.string.group_files_nothing_fits else R.string.group_files_nothing_found,
        ),
        body = when {
            query.isBlank() -> stringResource(R.string.group_files_nothing_in_kind)
            kind != null -> stringResource(R.string.group_files_nothing_found_in_kind, query.trim(), kindLabel(kind))
            else -> stringResource(R.string.group_files_nothing_found_body, query.trim())
        },
        action = if (kind != null) {
            { OutlinedButton(onClick = onSearchAllKinds) { Text(stringResource(R.string.group_files_search_all_kinds)) } }
        } else {
            null
        },
        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
    )
}

@Composable
private fun Summary(uiState: GroupFilesUiState) {
    val count = if (uiState.visibleCount == uiState.totalCount) {
        pluralStringResource(R.plurals.group_files_count, uiState.totalCount, uiState.totalCount)
    } else {
        pluralStringResource(R.plurals.group_files_count_of, uiState.totalCount, uiState.visibleCount, uiState.totalCount)
    }
    val text = uiState.fetchedAt?.let { stringResource(R.string.group_files_summary, count, formatUpdatedAt(it)) } ?: count
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 20.dp),
    )
}

private enum class SaveState { NONE, QUEUED, SAVED }

@Composable
private fun SaveMark(state: SaveState) {
    if (state == SaveState.NONE) return
    val description = stringResource(
        if (state == SaveState.SAVED) R.string.group_files_saved else R.string.group_files_queued,
    )
    Icon(
        imageVector = if (state == SaveState.SAVED) BonchIcons.DownloadDone else BonchIcons.Download,
        contentDescription = null,
        tint = if (state == SaveState.SAVED) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(end = 4.dp)
            .size(16.dp)
            .semantics { contentDescription = description },
    )
}

@Composable
private fun SaveBar(
    progress: GroupFileSaveProgress?,
    isSelecting: Boolean,
    hasSelection: Boolean,
    toSave: Int,
    alreadySaved: Int,
    folderName: String,
    onSave: () -> Unit,
    onCancelSaving: () -> Unit,
    onChangeFolder: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (progress != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.group_files_saving_progress, minOf(progress.done + 1, progress.total), progress.total),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onCancelSaving) { Text(stringResource(R.string.group_files_saving_cancel)) }
                }
                LinearProgressIndicator(
                    progress = { if (progress.total == 0) 0f else progress.done.toFloat() / progress.total },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                )
            }
            if (isSelecting) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = BonchIcons.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.group_files_folder_to, folderName),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onChangeFolder) { Text(stringResource(R.string.group_files_folder_change)) }
                }
                if (alreadySaved > 0) {
                    Text(
                        text = pluralStringResource(R.plurals.group_files_selected_already_saved, alreadySaved, alreadySaved),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                Button(
                    onClick = onSave,
                    enabled = toSave > 0,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                ) {
                    Icon(imageVector = BonchIcons.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when {
                            toSave > 0 -> pluralStringResource(R.plurals.group_files_save_count, toSave, toSave)
                            hasSelection -> stringResource(R.string.group_files_save_nothing_new)
                            else -> stringResource(R.string.group_files_save)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderSheet(
    folder: GroupFileFolder,
    onUseDownloads: () -> Unit,
    onPick: () -> Unit,
    onDismiss: () -> Unit,
) {
    BonchModalSheet(onDismissRequest = onDismiss) {
        BonchSheetColumn(
            title = stringResource(R.string.group_files_folder_title),
            subtitle = stringResource(R.string.group_files_folder_body),
        ) {
            BonchChoiceSection(
                options = listOfNotNull(GroupFileFolder.Downloads, folder as? GroupFileFolder.Picked),
                selected = folder,
                label = { folderLabel(it) },
                onSelect = { if (it == GroupFileFolder.Downloads) onUseDownloads() },
            )
            Spacer(Modifier.height(8.dp))
            BonchListRow(shape = BonchListDefaults.RowShape, onClick = onPick) {
                Icon(imageVector = BonchIcons.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(14.dp))
                BonchRowText(title = stringResource(R.string.group_files_folder_pick))
            }
        }
    }
}

@Composable
private fun downloadsFolderLabel(): String = "${stringResource(R.string.group_files_folder_downloads)}/$DOWNLOADS_SUBFOLDER"

@Composable
private fun folderLabel(folder: GroupFileFolder): String =
    folderLabel(folder, downloadsFolderLabel(), stringResource(R.string.group_files_folder_picked))

private fun folderLabel(folder: GroupFileFolder, downloads: String, picked: String): String = when (folder) {
    GroupFileFolder.Downloads -> downloads
    is GroupFileFolder.Picked -> folder.label.ifEmpty { picked }
}

private fun Context.saveReportText(report: GroupFileSaveReport, folder: String): String {
    if (report.needsBrowser == 0 && report.failed == 0) {
        return if (report.saved == 1) {
            getString(R.string.group_files_saved_one, folder)
        } else {
            resources.getQuantityString(R.plurals.group_files_saved_many, report.saved, report.saved, folder)
        }
    }
    return listOfNotNull(
        getString(R.string.group_files_saved_partly, report.saved, report.attempted),
        report.needsBrowser.takeIf { it > 0 }?.let {
            resources.getQuantityString(R.plurals.group_files_saved_needs_browser, it, it)
        },
        report.failed.takeIf { it > 0 }?.let { resources.getQuantityString(R.plurals.group_files_saved_failed, it, it) },
    ).joinToString(" ")
}

@Composable
private fun DisplaySheet(
    sort: GroupFilesSort,
    grouping: GroupFilesGrouping,
    onSortSelected: (GroupFilesSort) -> Unit,
    onGroupingSelected: (GroupFilesGrouping) -> Unit,
    onDismiss: () -> Unit,
) {
    BonchModalSheet(onDismissRequest = onDismiss) {
        BonchSheetColumn(title = stringResource(R.string.group_files_display)) {
            BonchChoiceSection(
                header = stringResource(R.string.group_files_sort),
                options = GroupFilesSort.entries,
                selected = sort,
                label = { sortLabel(it) },
                onSelect = onSortSelected,
            )
            BonchChoiceSection(
                header = stringResource(R.string.group_files_grouping),
                options = GroupFilesGrouping.entries,
                selected = grouping,
                label = { groupingLabel(it) },
                onSelect = onGroupingSelected,
            )
        }
    }
}

@Composable
private fun FullPage(content: @Composable () -> Unit) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) { content() }
        }
    }
}

@Composable
private fun headingText(heading: GroupFileHeading): String = when (heading) {
    GroupFileHeading.Today -> stringResource(R.string.group_files_heading_today)
    GroupFileHeading.Yesterday -> stringResource(R.string.group_files_heading_yesterday)
    is GroupFileHeading.Weekday -> heading.day.getDisplayName(TextStyle.FULL_STANDALONE, RussianLocale).capitalized()
    is GroupFileHeading.Month -> {
        val name = MonthFormatter.format(heading.month).capitalized()
        if (heading.withYear) "$name ${heading.month.year}" else name
    }
    GroupFileHeading.Undated -> stringResource(R.string.group_files_heading_undated)
    is GroupFileHeading.Subject -> heading.subject
    GroupFileHeading.NoSubject -> stringResource(R.string.group_files_heading_no_subject)
    is GroupFileHeading.Sender -> heading.sender
    GroupFileHeading.NoSender -> stringResource(R.string.group_files_heading_no_sender)
}

@Composable
private fun stampText(stamp: GroupFileStamp): String = when (stamp) {
    is GroupFileStamp.Time -> TimeStampFormatter.format(stamp.time)
    GroupFileStamp.Yesterday -> stringResource(R.string.group_files_stamp_yesterday)
    is GroupFileStamp.DayMonth -> formatShortDate(stamp.date)
    is GroupFileStamp.FullDate -> FullDateStampFormatter.format(stamp.date)
}

@Composable
private fun sortLabel(sort: GroupFilesSort): String = stringResource(
    when (sort) {
        GroupFilesSort.NEWEST -> R.string.group_files_sort_newest
        GroupFilesSort.OLDEST -> R.string.group_files_sort_oldest
        GroupFilesSort.NAME -> R.string.group_files_sort_name
        GroupFilesSort.SENDER -> R.string.group_files_sort_sender
    },
)

@Composable
private fun groupingLabel(grouping: GroupFilesGrouping): String = stringResource(
    when (grouping) {
        GroupFilesGrouping.DATE -> R.string.group_files_grouping_date
        GroupFilesGrouping.SUBJECT -> R.string.group_files_grouping_subject
        GroupFilesGrouping.SENDER -> R.string.group_files_grouping_sender
        GroupFilesGrouping.NONE -> R.string.group_files_grouping_none
    },
)

@Composable
private fun kindLabel(kind: GroupFileKind): String = stringResource(
    when (kind) {
        GroupFileKind.PDF -> R.string.group_files_kind_pdf
        GroupFileKind.DOCUMENT -> R.string.group_files_kind_document
        GroupFileKind.SPREADSHEET -> R.string.group_files_kind_spreadsheet
        GroupFileKind.PRESENTATION -> R.string.group_files_kind_presentation
        GroupFileKind.IMAGE -> R.string.group_files_kind_image
        GroupFileKind.MEDIA -> R.string.group_files_kind_media
        GroupFileKind.ARCHIVE -> R.string.group_files_kind_archive
        GroupFileKind.TEXT -> R.string.group_files_kind_text
        GroupFileKind.OTHER -> R.string.group_files_kind_other
        GroupFileKind.LINK -> R.string.group_files_kind_link
    },
)

@Composable
private fun kindIcon(kind: GroupFileKind): ImageVector = when (kind) {
    GroupFileKind.PDF -> BonchIcons.PictureAsPdf
    GroupFileKind.DOCUMENT -> BonchIcons.Description
    GroupFileKind.SPREADSHEET -> BonchIcons.TableChart
    GroupFileKind.PRESENTATION -> BonchIcons.Slideshow
    GroupFileKind.IMAGE -> BonchIcons.Image
    GroupFileKind.MEDIA -> BonchIcons.Movie
    GroupFileKind.ARCHIVE -> BonchIcons.FolderZip
    GroupFileKind.TEXT -> BonchIcons.Notes
    GroupFileKind.OTHER -> BonchIcons.InsertDriveFile
    GroupFileKind.LINK -> BonchIcons.Link
}

@Composable
@ReadOnlyComposable
private fun kindColors(kind: GroupFileKind): AccentColors {
    val palette = LocalAccentPalette.current
    return when (kind) {
        GroupFileKind.PDF -> palette.red
        GroupFileKind.DOCUMENT -> palette.blue
        GroupFileKind.SPREADSHEET -> palette.green
        GroupFileKind.PRESENTATION -> palette.orange
        GroupFileKind.IMAGE -> palette.purple
        GroupFileKind.MEDIA -> palette.pink
        GroupFileKind.ARCHIVE -> palette.teal
        GroupFileKind.LINK -> AccentColors(
            accent = MaterialTheme.colorScheme.primary,
            container = MaterialTheme.colorScheme.primaryContainer,
            onContainer = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        GroupFileKind.TEXT, GroupFileKind.OTHER -> AccentColors(
            accent = MaterialTheme.colorScheme.onSurfaceVariant,
            container = MaterialTheme.colorScheme.surfaceContainerHighest,
            onContainer = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun String.capitalized(): String = replaceFirstChar { it.uppercase(RussianLocale) }

private val RussianLocale: Locale = Locale.forLanguageTag("ru-RU")

private val MonthFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("LLLL", RussianLocale)

private val TimeStampFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", RussianLocale)

private val FullDateStampFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yy", RussianLocale)

private val GlyphSize = 40.dp

private val GlyphGap = 14.dp

private val MessageTileShape = RoundedCornerShape(12.dp)

private const val MESSAGE_COLLAPSED_LINES = 3

private val ExpandedMessagesSaver = Saver<Set<String>, ArrayList<String>>(
    save = { ArrayList(it) },
    restore = { it.toSet() },
)

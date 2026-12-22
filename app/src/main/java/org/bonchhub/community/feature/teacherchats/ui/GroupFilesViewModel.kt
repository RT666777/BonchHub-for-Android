package org.bonchhub.community.feature.teacherchats.ui

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.coroutines.DefaultDispatcher
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.ui.AccountSection
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.feature.teacherchats.data.GroupFileDownload
import org.bonchhub.community.feature.teacherchats.data.GroupFileDownloader
import org.bonchhub.community.feature.teacherchats.data.GroupFileSaver
import org.bonchhub.community.feature.teacherchats.data.GroupFilesPreferences
import org.bonchhub.community.feature.teacherchats.data.TeacherChatsRepository
import org.bonchhub.community.feature.teacherchats.domain.GroupFileFolder
import org.bonchhub.community.feature.teacherchats.domain.GroupFileItem
import org.bonchhub.community.feature.teacherchats.domain.GroupFileKind
import org.bonchhub.community.feature.teacherchats.domain.GroupFileSaveProgress
import org.bonchhub.community.feature.teacherchats.domain.GroupFileSaveReport
import org.bonchhub.community.feature.teacherchats.domain.GroupFileSection
import org.bonchhub.community.feature.teacherchats.domain.GroupFileSenderFilter
import org.bonchhub.community.feature.teacherchats.domain.GroupFileSenderSuggestion
import org.bonchhub.community.feature.teacherchats.domain.GroupFiles
import org.bonchhub.community.feature.teacherchats.domain.GroupFilesGrouping
import org.bonchhub.community.feature.teacherchats.domain.GroupFilesSort
import org.bonchhub.community.feature.teacherchats.domain.TeacherReference
import org.bonchhub.community.feature.teacherchats.domain.groupFileSaveQueue
import org.bonchhub.community.feature.teacherchats.domain.groupFileSenderSuggestions
import org.bonchhub.community.feature.teacherchats.domain.organizeGroupFiles
import org.bonchhub.community.feature.teacherchats.domain.selectionAfterSelectAll
import org.bonchhub.community.feature.teacherchats.domain.selectionStillListed
import org.bonchhub.community.navigation.GroupFilesDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

@Immutable
data class GroupFilesUiState(
    val files: GroupFiles? = null,
    val sections: List<GroupFileSection> = emptyList(),
    val kinds: List<GroupFileKind> = emptyList(),
    val kind: GroupFileKind? = null,
    val sender: GroupFileSenderFilter? = null,
    val suggestions: List<GroupFileSenderSuggestion> = emptyList(),
    val query: String = "",
    val sort: GroupFilesSort = GroupFilesSort.NEWEST,
    val grouping: GroupFilesGrouping = GroupFilesGrouping.DATE,
    val visibleCount: Int = 0,
    val today: LocalDate = LocalDate.MIN,
    val openingId: String? = null,
    val savedUrls: Set<String> = emptySet(),
    val saveProgress: GroupFileSaveProgress? = null,
    val folder: GroupFileFolder = GroupFileFolder.Downloads,
    val selection: Set<String>? = null,
    val status: LoadStatus = LoadStatus(),
    val fetchedAt: Instant? = null,
) {
    val totalCount: Int get() = files?.files?.size ?: 0

    val isNarrowedToNothing: Boolean get() = totalCount > 0 && sections.isEmpty()

    val isSenderMissed: Boolean get() = isNarrowedToNothing && sender != null && query.isBlank() && kind == null

    val isSelecting: Boolean get() = selection != null

    private val selectedFiles: List<GroupFileItem>
        get() = selection?.let { ids -> files?.files.orEmpty().filter { it.id in ids } }.orEmpty()

    val toSave: List<GroupFileItem> get() = groupFileSaveQueue(selectedFiles, savedUrls)

    val selectedAlreadySaved: Int get() = selectedFiles.distinctBy { it.url }.count { it.url in savedUrls }

    fun isBusy(file: GroupFileItem): Boolean = openingId == file.id || saveProgress?.currentUrl == file.url

    fun isQueued(file: GroupFileItem): Boolean = saveProgress?.queuedUrls?.contains(file.url) == true
}

sealed interface GroupFilesEvent {
    data class Open(val uri: Uri, val mimeType: String) : GroupFilesEvent
    data class Share(val uri: Uri, val mimeType: String) : GroupFilesEvent
    data class OpenInBrowser(val url: String) : GroupFilesEvent
    data object FetchFailed : GroupFilesEvent
    data class SaveReported(val report: GroupFileSaveReport) : GroupFilesEvent
    data object FolderRefused : GroupFilesEvent
}

@HiltViewModel
class GroupFilesViewModel @Inject constructor(
    private val repository: TeacherChatsRepository,
    accounts: AccountRepository,
    private val downloader: GroupFileDownloader,
    private val saver: GroupFileSaver,
    private val preferences: GroupFilesPreferences,
    private val clock: AppClock,
    @param:DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val section = AccountSection(viewModelScope, accounts, repository.groupFiles)

    private val query = MutableStateFlow("")
    private val kind = MutableStateFlow<GroupFileKind?>(null)
    private val openingId = MutableStateFlow<String?>(null)
    private var fetchJob: Job? = null

    private val senderName = savedStateHandle.getStateFlow(
        SENDER_KEY,
        savedStateHandle.toRoute<GroupFilesDestination>().senderName,
    )
    private val sender = senderName.map(GroupFileSenderFilter::of)

    private val selection = savedStateHandle.getStateFlow<ArrayList<String>?>(SELECTION_KEY, null)

    private val directory = MutableStateFlow<List<TeacherReference>>(emptyList())

    private val _events = Channel<GroupFilesEvent>(Channel.BUFFERED, BufferOverflow.DROP_OLDEST)
    val events: Flow<GroupFilesEvent> = _events.receiveAsFlow()

    private val options: Flow<ViewOptions> = combine(
        combine(query, kind, sender, ::Narrowing),
        preferences.sort,
        preferences.grouping,
        today(),
        directory,
    ) { narrowing, sort, grouping, today, directory -> ViewOptions(narrowing, sort, grouping, today, directory) }

    private val arranged: Flow<GroupFilesUiState> = combine(section.content, options) { files, options ->
        arrange(files, options)
    }.flowOn(defaultDispatcher)

    private val saving: Flow<SavingState> = combine(
        saver.saved,
        saver.progress,
        preferences.folder,
        selection,
    ) { saved, progress, folder, selection ->
        SavingState(saved.keys, progress, folder, selection?.toCollection(LinkedHashSet()))
    }

    val uiState: StateFlow<GroupFilesUiState> = combine(
        arranged,
        openingId,
        section.status,
        section.fetchedAt,
        saving,
    ) { arranged, openingId, status, fetchedAt, saving ->
        arranged.copy(
            openingId = openingId,
            status = status,
            fetchedAt = fetchedAt,
            savedUrls = saving.saved,
            saveProgress = saving.progress,
            folder = saving.folder,
            selection = saving.selection?.let { selectionStillListed(it, arranged.files?.files.orEmpty()) },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GroupFilesUiState(today = clock.today()),
    )

    init {
        section.onOpened()
        viewModelScope.launch { directory.value = repository.teacherDirectory() }
        viewModelScope.launch { saver.reconcile() }
        viewModelScope.launch { saver.reports.collect { _events.trySend(GroupFilesEvent.SaveReported(it)) } }
    }

    fun onRefresh() = section.onRefresh()

    fun onRetry() = section.onRetry()

    fun onQueryChanged(value: String) {
        query.value = value
    }

    fun onKindSelected(value: GroupFileKind?) {
        kind.value = value.takeUnless { it == kind.value }
    }

    fun onSortSelected(value: GroupFilesSort) {
        viewModelScope.launch { preferences.setSort(value) }
    }

    fun onGroupingSelected(value: GroupFilesGrouping) {
        viewModelScope.launch { preferences.setGrouping(value) }
    }

    fun onResetFilters() {
        kind.value = null
        query.value = ""
    }

    fun onSenderSelected(filter: GroupFileSenderFilter) {
        savedStateHandle[SENDER_KEY] = filter.person.fullDisplay
    }

    fun onSenderCleared() {
        savedStateHandle[SENDER_KEY] = ""
    }

    fun onStartSelection(file: GroupFileItem? = null) {
        setSelection(listOfNotNull(file?.takeUnless { it.isLinks }?.id).toSet())
    }

    fun onToggleSelected(file: GroupFileItem) {
        val current = uiState.value.selection ?: return
        if (file.isLinks) return
        setSelection(if (file.id in current) current - file.id else current + file.id)
    }

    fun onSelectAll() {
        val state = uiState.value
        val current = state.selection ?: return
        setSelection(selectionAfterSelectAll(current, state.sections.flatMap { section -> section.files.filterNot { it.isLinks }.map { it.id } }))
    }

    fun onEndSelection() {
        savedStateHandle[SELECTION_KEY] = null
    }

    fun onSaveSelected() {
        val toSave = uiState.value.toSave
        onEndSelection()
        saver.save(toSave)
    }

    fun onSave(file: GroupFileItem) {
        if (file.isLinks || file.url in uiState.value.savedUrls) return
        saver.save(listOf(file))
    }

    fun onCancelSaving() = saver.cancel()

    fun onFolderPicked(tree: Uri?) {
        if (tree == null) return
        viewModelScope.launch {
            try {
                saver.setFolder(tree)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _events.trySend(GroupFilesEvent.FolderRefused)
            }
        }
    }

    fun onUseDownloads() {
        viewModelScope.launch { saver.setFolder(null) }
    }

    private fun setSelection(ids: Set<String>) {
        savedStateHandle[SELECTION_KEY] = ArrayList(ids)
    }

    fun onOpen(file: GroupFileItem) {
        if (file.isLinks) {
            if (file.url.isNotEmpty()) _events.trySend(GroupFilesEvent.OpenInBrowser(file.url))
            return
        }
        if (openingId.value == file.id) {
            fetchJob?.cancel()
            openingId.value = null
            return
        }
        fetch(file) { GroupFilesEvent.Open(it.uri, it.mimeType) }
    }

    private suspend fun fetchOrSaved(file: GroupFileItem): GroupFileDownload =
        saver.savedCopy(file) ?: downloader.fetch(file)

    fun onShare(file: GroupFileItem) {
        if (file.isLinks || openingId.value == file.id) return
        fetch(file) { GroupFilesEvent.Share(it.uri, it.mimeType) }
    }

    private fun fetch(file: GroupFileItem, whenSaved: (GroupFileDownload.Saved) -> GroupFilesEvent) {
        fetchJob?.cancel()
        openingId.value = file.id
        fetchJob = viewModelScope.launch {
            try {
                val event = when (val result = fetchOrSaved(file)) {
                    is GroupFileDownload.Saved -> whenSaved(result)
                    is GroupFileDownload.NeedsBrowser -> GroupFilesEvent.OpenInBrowser(result.url)
                }
                _events.trySend(event)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                _events.trySend(GroupFilesEvent.FetchFailed)
            } finally {
                if (openingId.value == file.id) openingId.value = null
            }
        }
    }

    private fun today(): Flow<LocalDate> = flow {
        while (true) {
            val now = clock.now()
            emit(now.toLocalDate())
            val midnight = now.toLocalDate().plusDays(1).atStartOfDay()
            delay(Duration.between(now, midnight).toMillis() + MIDNIGHT_SLACK_MILLIS)
        }
    }.distinctUntilChanged()

    private data class Narrowing(
        val query: String,
        val kind: GroupFileKind?,
        val sender: GroupFileSenderFilter?,
    )

    private data class SavingState(
        val saved: Set<String>,
        val progress: GroupFileSaveProgress?,
        val folder: GroupFileFolder,
        val selection: Set<String>?,
    )

    private data class ViewOptions(
        val narrowing: Narrowing,
        val sort: GroupFilesSort,
        val grouping: GroupFilesGrouping,
        val today: LocalDate,
        val directory: List<TeacherReference>,
    )

    private fun arrange(files: GroupFiles?, options: ViewOptions): GroupFilesUiState {
        val all = files?.files.orEmpty()
        val present = all.mapTo(HashSet()) { it.kind }
        val kinds = GroupFileKind.entries.filter { it in present }
        val kind = options.narrowing.kind?.takeIf { it in present }
        val sender = options.narrowing.sender
        val query = options.narrowing.query
        val sections = organizeGroupFiles(
            files = all,
            query = query,
            kind = kind,
            sender = sender,
            sort = options.sort,
            grouping = options.grouping,
            today = options.today,
        )
        return GroupFilesUiState(
            files = files,
            sections = sections,
            kinds = kinds,
            kind = kind,
            sender = sender,
            suggestions = if (sender == null) {
                groupFileSenderSuggestions(query = query, files = all, directory = options.directory)
            } else {
                emptyList()
            },
            query = query,
            sort = options.sort,
            grouping = options.grouping,
            visibleCount = sections.sumOf { it.files.size },
            today = options.today,
        )
    }
}

private const val SENDER_KEY = "groupFiles.sender"
private const val SELECTION_KEY = "groupFiles.selection"

private const val MIDNIGHT_SLACK_MILLIS = 1_000L

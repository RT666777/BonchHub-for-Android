package org.bonchhub.community.feature.teachers.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRadioRow
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSearchField
import org.bonchhub.community.core.designsystem.component.MessageState
import org.bonchhub.community.core.designsystem.component.SearchQueryEffect
import org.bonchhub.community.core.designsystem.component.bonchListSection
import org.bonchhub.community.core.designsystem.component.rememberBonchSheetHandle
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.teachers.domain.TeacherDepartment
import org.bonchhub.community.feature.teachers.domain.TeacherDepartmentCatalog
import kotlinx.coroutines.launch

@Composable
fun TeacherDepartmentChip(
    selection: TeacherDepartment?,
    onChoose: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(R.string.teachers_department)
    val all = stringResource(R.string.teachers_department_all)
    FilterChip(
        selected = selection != null,
        onClick = onChoose,
        label = {
            Text(
                text = selection?.shortTitle ?: label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = BonchIcons.AccountBalance,
                contentDescription = null,
                modifier = Modifier.size(FilterChipDefaults.IconSize),
            )
        },
        trailingIcon = {
            if (selection == null) {
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.size(FilterChipDefaults.IconSize),
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.teachers_department_clear),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onClear)
                        .padding(3.dp)
                        .size(FilterChipDefaults.IconSize),
                )
            }
        },
        modifier = modifier.semantics {
            stateDescription = selection?.title ?: all
        },
    )
}

@Composable
fun TeacherDepartmentSheet(
    catalog: TeacherDepartmentCatalog,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val handle = rememberBonchSheetHandle()
    val scope = rememberCoroutineScope()
    val haptics = LocalHaptics.current
    val searchState = rememberTextFieldState()
    var query by remember { mutableStateOf("") }
    SearchQueryEffect(searchState) { query = it.trim() }

    fun choose(id: String?) {
        haptics.tick()
        scope.launch {
            onSelect(id)
            handle.close()
            onDismiss()
        }
    }

    BonchModalSheet(onDismissRequest = onDismiss, handle = handle) {
        Text(
            text = stringResource(R.string.teachers_department),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(horizontal = 16.dp).padding(top = 8.dp),
        )
        BonchSearchField(
            state = searchState,
            placeholder = stringResource(R.string.teachers_department_search),
        )

        val sections = remember(catalog, query) { catalog.sections(query) }
        if (sections.isEmpty()) {
            MessageState(
                icon = BonchIcons.AccountBalance,
                title = stringResource(R.string.teachers_department_nothing_found),
                modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
            )
        } else {
            DepartmentList(
                catalog = catalog,
                sections = sections,
                query = query,
                selectedId = selectedId,
                onChoose = ::choose,
            )
        }
    }
}

@Composable
private fun DepartmentList(
    catalog: TeacherDepartmentCatalog,
    sections: List<TeacherDepartmentCatalog.Section>,
    query: String,
    selectedId: String?,
    onChoose: (String?) -> Unit,
) {
    val known = stringResource(R.string.teachers_department_known, catalog.knownCount, catalog.totalCount)
    val titles = sections.map { section -> sectionTitle(section.kind)?.let { stringResource(it) } }

    LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp)) {
        if (query.isEmpty()) {
            item(key = "all") {
                BonchRadioRow(
                    shape = BonchListDefaults.rowShape(0, 1),
                    selected = selectedId == null,
                    onClick = { if (selectedId != null) onChoose(null) },
                    modifier = Modifier.padding(bottom = 16.dp),
                ) {
                    BonchRowText(title = stringResource(R.string.teachers_department_all))
                }
            }
        }

        sections.forEachIndexed { index, section ->
            val isLast = index == sections.lastIndex
            bonchListSection(
                items = section.entries,
                sectionKey = section.kind.name,
                key = { it.department.id },
                header = titles[index],
                footer = known.takeIf { isLast && query.isEmpty() && catalog.knownCount < catalog.totalCount },
            ) { entry, shape ->
                DepartmentRow(
                    entry = entry,
                    selected = entry.department.id == selectedId,
                    shape = shape,
                    onClick = { if (entry.department.id != selectedId) onChoose(entry.department.id) },
                )
            }
        }
    }
}

@Composable
private fun DepartmentRow(
    entry: TeacherDepartmentCatalog.Entry,
    selected: Boolean,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
) {
    BonchRadioRow(shape = shape, selected = selected, onClick = onClick) {
        BonchRowText(
            title = entry.department.title,
            subtitle = entry.department.abbreviation,
            titleMaxLines = 3,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = entry.teacherCount.toString(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun sectionTitle(kind: TeacherDepartment.Kind): Int? = when (kind) {
    TeacherDepartment.Kind.DEPARTMENT -> null
    TeacherDepartment.Kind.BASE_DEPARTMENT -> R.string.teachers_department_base
    TeacherDepartment.Kind.OTHER -> R.string.teachers_department_other
}

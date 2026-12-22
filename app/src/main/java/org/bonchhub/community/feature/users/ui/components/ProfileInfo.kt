package org.bonchhub.community.feature.users.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.academicinfo.domain.AcademicEntry
import org.bonchhub.community.feature.academicinfo.domain.AcademicField
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.feature.username.ui.MentionText
import org.bonchhub.community.feature.username.ui.UsernameRow

@Composable
fun ProfileInfoRow(
    label: String,
    icon: ImageVector,
    accent: AccentColors,
    shape: Shape,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)? = null,
    alignIconTop: Boolean = false,
    value: @Composable () -> Unit,
) {
    BonchListRow(
        shape = shape,
        onClick = onClick,
        onLongClick = onLongClick,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        BonchRowIcon(
            icon = icon,
            container = accent.container,
            tint = accent.onContainer,
            modifier = if (alignIconTop) Modifier.align(Alignment.Top) else Modifier,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            value()
        }
    }
}

@Composable
fun ProfileInfoSection(
    username: String?,
    invitesUsername: Boolean,
    about: String?,
    academic: List<AcademicEntry>,
    onUsernameClick: () -> Unit,
    onUsernameActions: () -> Unit,
    onShowCode: () -> Unit,
    onAboutActions: () -> Unit,
    onAcademicClick: (AcademicEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = buildList {
        if (username != null || invitesUsername) add(InfoRow.Username)
        if (about != null) add(InfoRow.About(about))
        academic.forEach { add(InfoRow.Academic(it)) }
    }
    if (rows.isEmpty()) return

    BonchListSection(items = rows, modifier = modifier) { row, shape ->
        when (row) {
            InfoRow.Username -> UsernameRow(
                username = username,
                shape = shape,
                onOpenEditor = onUsernameClick,
                onShowActions = onUsernameActions,
                onShowCode = onShowCode,
            )
            is InfoRow.About -> AboutInfoRow(about = row.text, shape = shape, onShowActions = onAboutActions)
            is InfoRow.Academic -> AcademicInfoRow(
                entry = row.entry,
                shape = shape,
                onClick = { onAcademicClick(row.entry) },
            )
        }
    }
}

private sealed interface InfoRow {
    data object Username : InfoRow
    data class About(val text: String) : InfoRow
    data class Academic(val entry: AcademicEntry) : InfoRow
}

@Composable
fun AboutInfoRow(about: String, shape: Shape, onShowActions: () -> Unit) {
    ProfileInfoRow(
        label = stringResource(R.string.profile_info_about),
        icon = BonchIcons.Notes,
        accent = LocalAccentPalette.current.purple,
        shape = shape,
        onClick = null,
        onLongClick = onShowActions,
        alignIconTop = true,
    ) {
        MentionText(
            text = about,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun AcademicInfoRow(entry: AcademicEntry, shape: Shape, onClick: () -> Unit) {
    ProfileInfoRow(
        label = stringResource(entry.field.titleRes),
        icon = entry.field.icon(),
        accent = entry.field.accent(),
        shape = shape,
        onClick = onClick,
    ) {
        Text(
            text = entry.value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun AcademicInfoActionSheet(
    entry: AcademicEntry,
    onCopy: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfigure: (() -> Unit)? = null,
) {
    BonchActionSheet(
        onDismiss = onDismiss,
        title = entry.value,
        subtitle = stringResource(R.string.academic_source),
        actions = buildList {
            add(
                BonchAction(
                    icon = BonchIcons.ContentCopy,
                    label = stringResource(R.string.profile_info_copy),
                    onClick = {
                        onDismiss()
                        onCopy(entry.value)
                    },
                ),
            )
            if (onConfigure != null) {
                add(
                    BonchAction(
                        icon = BonchIcons.Visibility,
                        label = stringResource(R.string.academic_configure),
                        onClick = {
                            onDismiss()
                            onConfigure()
                        },
                    ),
                )
            }
        },
    )
}

@Composable
fun AboutActionSheet(
    about: String,
    onCopy: (String) -> Unit,
    onDismiss: () -> Unit,
    onEdit: (() -> Unit)? = null,
) {
    BonchActionSheet(
        onDismiss = onDismiss,
        title = stringResource(R.string.profile_info_about),
        actions = buildList {
            add(
                BonchAction(
                    icon = BonchIcons.ContentCopy,
                    label = stringResource(R.string.profile_info_copy),
                    onClick = {
                        onDismiss()
                        onCopy(about)
                    },
                ),
            )
            if (onEdit != null) {
                add(
                    BonchAction(
                        icon = Icons.Default.Edit,
                        label = stringResource(R.string.profile_info_edit),
                        onClick = {
                            onDismiss()
                            onEdit()
                        },
                    ),
                )
            }
        },
    )
}

val AcademicField.titleRes: Int
    get() = when (this) {
        AcademicField.GROUP -> R.string.academic_group
        AcademicField.COURSE -> R.string.academic_course
        AcademicField.FACULTY -> R.string.academic_faculty
    }

@Composable
fun AcademicField.icon(): ImageVector = when (this) {
    AcademicField.GROUP -> BonchIcons.People
    AcademicField.COURSE -> BonchIcons.School
    AcademicField.FACULTY -> BonchIcons.MenuBook
}

@Composable
fun AcademicField.accent(): AccentColors = with(LocalAccentPalette.current) {
    when (this@accent) {
        AcademicField.GROUP -> blue
        AcademicField.COURSE -> indigo
        AcademicField.FACULTY -> teal
    }
}

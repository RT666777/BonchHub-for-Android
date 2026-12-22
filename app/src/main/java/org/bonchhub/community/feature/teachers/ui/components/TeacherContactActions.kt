package org.bonchhub.community.feature.teachers.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.feature.teacherchats.domain.TeacherMessagingRoute
import org.bonchhub.community.feature.teachers.ui.TeacherContactState

private val ActionHeight = 48.dp

@Composable
internal fun TeacherContactActions(
    state: TeacherContactState,
    onWrite: () -> Unit,
    onFiles: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val unavailable = state.isSignedIn == true && state.route == TeacherMessagingRoute.Unavailable
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(top = 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val checking = stringResource(R.string.teacher_contact_checking)
            Button(
                onClick = onWrite,
                enabled = state.canWrite,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = ActionHeight)
                    .semantics { if (state.isResolving) stateDescription = checking },
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
            ) {
                ActionContent(
                    icon = BonchIcons.Chat,
                    label = stringResource(R.string.teacher_contact_write),
                    busy = state.isResolving,
                )
            }
            FilledTonalButton(
                onClick = onFiles,
                modifier = Modifier.weight(1f).heightIn(min = ActionHeight),
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
            ) {
                ActionContent(icon = BonchIcons.Folder, label = stringResource(R.string.teacher_contact_files))
            }
        }
        if (unavailable) {
            Text(
                text = stringResource(R.string.teacher_contact_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp).padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun ActionContent(icon: ImageVector, label: String, busy: Boolean = false) {
    if (busy) {
        CircularProgressIndicator(
            modifier = Modifier.size(ButtonDefaults.IconSize),
            color = LocalContentColor.current,
            strokeWidth = 2.dp,
        )
    } else {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
    }
    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
    Text(label, maxLines = 1)
}

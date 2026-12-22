package org.bonchhub.community.feature.wall.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchSectionFooter
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.component.BonchTextField
import org.bonchhub.community.core.designsystem.component.rememberBonchSheetHandle
import kotlinx.coroutines.launch

@Composable
fun ReactionMenuSheet(
    chosenReaction: String?,
    canReact: Boolean,
    actions: List<BonchAction>,
    onReact: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val handle = rememberBonchSheetHandle()
    val scope = rememberCoroutineScope()
    val close: (() -> Unit) -> Unit = { then ->
        scope.launch {
            handle.close()
            onDismiss()
            then()
        }
    }

    BonchModalSheet(onDismissRequest = onDismiss, handle = handle) {
        BonchSheetColumn {
            if (canReact) {
                ReactionPicker(
                    chosen = chosenReaction,
                    onChoose = { emoji ->
                        onReact(emoji)
                        close {}
                    },
                )
                Spacer(Modifier.height(12.dp))
            }
            if (actions.isNotEmpty()) {
                BonchListSection(items = actions) { action, shape ->
                    BonchActionRow(action = action.copy(onClick = { close(action.onClick) }), shape = shape)
                }
            }
        }
    }
}

@Composable
fun WallReportSheet(
    placeholder: String,
    footer: String,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberTextFieldState()
    val canSend by remember { derivedStateOf { state.text.isNotBlank() } }
    val handle = rememberBonchSheetHandle()
    val scope = rememberCoroutineScope()

    BonchModalSheet(onDismissRequest = onDismiss, handle = handle) {
        BonchSheetColumn(title = stringResource(R.string.wall_report_title)) {
            BonchTextField(state = state, placeholder = placeholder, minHeight = 120.dp)
            BonchSectionFooter(text = footer)
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    val description = state.text.toString().trim()
                    scope.launch {
                        handle.close()
                        onDismiss()
                        onSend(description)
                    }
                },
                enabled = canSend,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            ) {
                Text(stringResource(R.string.wall_report_send), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

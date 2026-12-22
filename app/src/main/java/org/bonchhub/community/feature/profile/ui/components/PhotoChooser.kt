package org.bonchhub.community.feature.profile.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchConfirmSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons

@Composable
fun PhotoChooser(
    hasPhoto: Boolean,
    onPicked: (Uri) -> Unit,
    onDelete: () -> Unit,
    content: @Composable (open: () -> Unit) -> Unit,
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { picked ->
        picked?.let(onPicked)
    }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }

    val launchPicker: () -> Unit = {
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    content { if (hasPhoto) choosing = true else launchPicker() }

    if (choosing) {
        BonchActionSheet(
            onDismiss = { choosing = false },
            actions = listOf(
                BonchAction(
                    icon = BonchIcons.Image,
                    label = stringResource(R.string.profile_edit_pick_photo),
                    onClick = {
                        choosing = false
                        launchPicker()
                    },
                ),
                BonchAction(
                    icon = Icons.Default.Delete,
                    label = stringResource(R.string.profile_edit_delete_photo),
                    isDestructive = true,
                    onClick = {
                        choosing = false
                        confirmingDelete = true
                    },
                ),
            ),
        )
    }

    if (confirmingDelete) {
        BonchConfirmSheet(
            icon = Icons.Default.Delete,
            title = stringResource(R.string.profile_edit_delete_photo_title),
            body = stringResource(R.string.profile_edit_delete_photo_body),
            confirmLabel = stringResource(R.string.profile_edit_delete_photo),
            isDestructive = true,
            onConfirm = {
                confirmingDelete = false
                onDelete()
            },
            onDismiss = { confirmingDelete = false },
        )
    }
}

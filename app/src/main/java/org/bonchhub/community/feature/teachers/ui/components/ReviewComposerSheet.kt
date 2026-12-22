package org.bonchhub.community.feature.teachers.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.teachers.domain.ReviewContent
import org.bonchhub.community.feature.teachers.ui.ReviewComposerMode

private const val MAX_REVIEW_LENGTH = 4000

private const val MIN_NEW_REVIEW_LENGTH = 10

@Composable
fun ReviewComposerSheet(
    teacherName: String,
    mode: ReviewComposerMode,
    editsLeft: Int?,
    refusal: String?,
    isSubmitting: Boolean,
    onSubmit: (ReviewContent) -> Unit,
    onDismiss: () -> Unit,
) {
    val original = (mode as? ReviewComposerMode.Edit)?.original
    var rating by rememberSaveable(mode) { mutableIntStateOf(original?.rating ?: 0) }
    var text by rememberSaveable(mode) { mutableStateOf(original?.text.orEmpty()) }
    var isAnonymous by rememberSaveable(mode) { mutableStateOf(original?.isAnonymous ?: false) }

    val content = ReviewContent(text = text, rating = rating, isAnonymous = isAnonymous).normalized()
    val trimmed = content.text
    val minLength = if (original == null) MIN_NEW_REVIEW_LENGTH else 1
    val isUnchanged = original != null && content == original.normalized()
    val canSubmit = rating > 0 && trimmed.length >= minLength && trimmed.length <= MAX_REVIEW_LENGTH &&
        !isUnchanged && !isSubmitting

    BonchModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 20.dp),
        ) {
            Text(
                text = stringResource(
                    if (original == null) R.string.teacher_review_title else R.string.teacher_review_edit_title,
                ),
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = teacherName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(20.dp))
            RatingPicker(rating = rating, onRatingChanged = { rating = it })

            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= MAX_REVIEW_LENGTH || it.length < text.length) text = it },
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                placeholder = { Text(stringResource(R.string.teacher_review_placeholder)) },
                supportingText = {
                    Text("${trimmed.length} / $MAX_REVIEW_LENGTH")
                },
                shape = MaterialTheme.shapes.large,
            )

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.teacher_review_anonymous),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = stringResource(R.string.teacher_review_anonymous_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = isAnonymous, onCheckedChange = { isAnonymous = it })
            }

            if (refusal != null) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = refusal,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                )
            }

            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { onSubmit(content) },
                enabled = canSubmit,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(
                        stringResource(
                            if (original == null) R.string.teacher_review_send else R.string.teacher_review_save,
                        ),
                    )
                }
            }

            val hint = when {
                isSubmitting -> null
                rating == 0 -> stringResource(R.string.teacher_review_needs_rating)
                trimmed.length < minLength -> stringResource(R.string.teacher_review_needs_text)
                isUnchanged -> stringResource(R.string.teacher_review_unchanged)
                original != null && editsLeft != null ->
                    pluralStringResource(R.plurals.teacher_review_edits_left, editsLeft, editsLeft)
                else -> null
            }
            if (hint != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun RatingPicker(rating: Int, onRatingChanged: (Int) -> Unit) {
    val accent = LocalAccentPalette.current.orange.accent

    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (1..5).forEach { star ->
            val label = stringResource(R.string.teacher_review_star, star)
            Icon(
                imageVector = if (star <= rating) Icons.Filled.Star else Icons.Outlined.Star,
                contentDescription = null,
                tint = if (star <= rating) accent else MaterialTheme.colorScheme.outline,
                modifier = Modifier
                    .size(40.dp)
                    .clickable { onRatingChanged(star) }
                    .semantics { contentDescription = label },
            )
        }
    }
}

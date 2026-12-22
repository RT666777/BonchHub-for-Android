package org.bonchhub.community.feature.lesson.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.feature.comparison.domain.ConcurrentGroup
import org.bonchhub.community.feature.comparison.domain.ConcurrentState
import org.bonchhub.community.feature.comparison.ui.comparisonColors
import org.bonchhub.community.feature.comparison.ui.rangeText

@Composable
fun ConcurrentSection(
    groups: List<ConcurrentGroup>,
    colorIndexOf: (String) -> Int,
    modifier: Modifier = Modifier,
) {
    BonchListSection(
        items = groups,
        modifier = modifier,
        header = stringResource(R.string.lesson_concurrent_header),
    ) { group, shape ->
        val scheme = MaterialTheme.colorScheme
        BonchListRow(
            shape = shape,
            modifier = Modifier.semantics(mergeDescendants = true) {},
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(comparisonColors(colorIndexOf(group.groupId)).accent),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = group.groupName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Column(
                    modifier = Modifier.padding(start = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (val state = group.state) {
                        ConcurrentState.Loading -> Muted(stringResource(R.string.lesson_concurrent_loading))
                        ConcurrentState.Failed -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Muted(stringResource(R.string.lesson_concurrent_failed))
                        }
                        ConcurrentState.Free -> Muted(stringResource(R.string.lesson_concurrent_free))
                        is ConcurrentState.Pairs -> state.pairs.forEach { pair ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                if (pair.isJoint) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = BonchIcons.Link,
                                            contentDescription = null,
                                            tint = scheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = stringResource(R.string.lesson_concurrent_joint),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Text(text = pair.subject, style = MaterialTheme.typography.bodyLarge)
                                Muted(listOf(pair.span.rangeText(), pair.room).filter { it.isNotEmpty() }.joinToString(" · "))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Muted(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

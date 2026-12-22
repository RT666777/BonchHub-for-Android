package org.bonchhub.community.feature.university.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchCheckRow
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.university.domain.AutomarkSubject
import org.bonchhub.community.feature.university.domain.SubjectSelection

@Composable
fun SubjectTypesSheet(
    subject: AutomarkSubject,
    onSelectionChange: (SubjectSelection) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = LocalHaptics.current
    val selection = subject.selection

    fun choose(next: SubjectSelection) {
        haptics.tick()
        onSelectionChange(next)
    }

    BonchModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = subject.name,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            )

            Spacer(Modifier.height(8.dp))
            BonchListSection(
                footer = stringResource(
                    if (subject.types.isEmpty()) {
                        R.string.university_types_unknown_footer
                    } else {
                        R.string.university_types_footer
                    },
                ),
            ) {
                val rows = subject.types.size + 1

                BonchCheckRow(
                    shape = BonchListDefaults.rowShape(index = 0, count = rows),
                    checked = selection.everyLesson,
                    onCheckedChange = { checked ->
                        choose(if (checked) SubjectSelection.EveryLesson else SubjectSelection.None)
                    },
                ) {
                    BonchRowText(title = stringResource(R.string.university_all_lessons))
                }

                subject.types.forEachIndexed { index, type ->
                    BonchCheckRow(
                        shape = BonchListDefaults.rowShape(index = index + 1, count = rows),
                        checked = type in selection.types,
                        onCheckedChange = { checked ->
                            val types = if (checked) {
                                selection.types + type
                            } else {
                                selection.types - type
                            }
                            choose(SubjectSelection(types = types))
                        },
                    ) {
                        BonchRowText(title = type)
                    }
                }
            }
        }
    }
}

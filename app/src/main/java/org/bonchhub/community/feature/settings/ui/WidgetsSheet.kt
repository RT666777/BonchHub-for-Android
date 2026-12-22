package org.bonchhub.community.feature.settings.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.feature.widgets.domain.WidgetConfig
import org.bonchhub.community.feature.widgets.domain.WidgetKind
import org.bonchhub.community.feature.widgets.domain.WidgetTheme
import org.bonchhub.community.feature.widgets.ui.config.labelRes

@Composable
internal fun WidgetsSheet(
    widgets: List<PlacedWidgetRow>,
    canAdd: Boolean,
    onOpen: (appWidgetId: Int) -> Unit,
    onAdd: (WidgetKind) -> Unit,
    onDismiss: () -> Unit,
) {
    BonchModalSheet(onDismissRequest = onDismiss) {
        BonchSheetColumn(
            title = stringResource(R.string.settings_widgets),
            subtitle = stringResource(R.string.settings_widgets_hint),
        ) {
            if (widgets.isNotEmpty()) {
                BonchListSection(
                    items = widgets,
                    header = stringResource(R.string.settings_widgets_placed),
                ) { row, shape ->
                    val accent = row.widget.kind.accent()
                    BonchListRow(shape = shape, onClick = { onOpen(row.widget.appWidgetId) }) {
                        BonchRowIcon(icon = BonchIcons.Widgets, container = accent.container, tint = accent.onContainer)
                        Spacer(Modifier.width(14.dp))
                        BonchRowText(
                            title = stringResource(row.widget.kind.labelRes),
                            subtitle = row.config.summary(),
                            titleMaxLines = 1,
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (canAdd) {
                BonchListSection(
                    items = WidgetKind.entries,
                    header = stringResource(R.string.settings_widgets_add),
                ) { kind, shape ->
                    val accent = kind.accent()
                    BonchListRow(shape = shape, onClick = { onAdd(kind) }) {
                        BonchRowIcon(icon = BonchIcons.Widgets, container = accent.container, tint = accent.onContainer)
                        Spacer(Modifier.width(14.dp))
                        BonchRowText(
                            title = stringResource(kind.labelRes),
                            subtitle = stringResource(kind.descriptionRes),
                            titleMaxLines = 1,
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                BonchListSection(
                    header = stringResource(R.string.settings_widgets_add),
                    footer = stringResource(R.string.settings_widgets_add_manual),
                ) {}
            }
        }
    }
}

@Composable
private fun WidgetConfig.summary(): String {
    val background = stringResource(background.labelRes)
    return if (theme == WidgetTheme.APP) {
        background
    } else {
        stringResource(R.string.settings_widgets_summary, background, stringResource(theme.labelRes))
    }
}

private val WidgetKind.descriptionRes: Int
    get() = when (this) {
        WidgetKind.NEXT_LESSON -> R.string.widget_next_lesson_description
        WidgetKind.TODAY -> R.string.widget_today_description
    }

@Composable
private fun WidgetKind.accent(): AccentColors = when (this) {
    WidgetKind.NEXT_LESSON -> LocalAccentPalette.current.cyan
    WidgetKind.TODAY -> LocalAccentPalette.current.blue
}

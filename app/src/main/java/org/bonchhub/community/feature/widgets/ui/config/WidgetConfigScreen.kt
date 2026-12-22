package org.bonchhub.community.feature.widgets.ui.config

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSwitchRow
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.feature.widgets.domain.WidgetConfig
import org.bonchhub.community.feature.widgets.domain.WidgetKind
import org.bonchhub.community.feature.widgets.domain.WidgetTheme

@Composable
internal fun WidgetConfigScreen(
    state: WidgetConfigUiState,
    onUpdate: ((WidgetConfig) -> WidgetConfig) -> Unit,
    onDone: () -> Unit,
) {
    val config = state.config
    val haptics = LocalHaptics.current

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val previewMaxWidth = maxWidth - PreviewGutter * 2
        val previewMaxHeight = maxHeight * PREVIEW_HEIGHT_SHARE

        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = PreviewGutter, vertical = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                WidgetPreview(
                    kind = state.kind,
                    snapshot = state.snapshot,
                    size = state.previewSize,
                    maxWidth = previewMaxWidth,
                    maxHeight = previewMaxHeight,
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth().weight(1f),
                shape = RoundedCornerShape(topStart = PanelCorner, topEnd = PanelCorner),
                color = MaterialTheme.colorScheme.surface,
            ) {
                CenteredContent {
                    Column(modifier = Modifier.fillMaxSize()) {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 24.dp, bottom = 16.dp),
                        ) {
                            item(key = "title") {
                                Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                                    Text(
                                        text = stringResource(state.kind.labelRes),
                                        style = MaterialTheme.typography.headlineSmall,
                                    )
                                    Text(
                                        text = stringResource(R.string.widget_config_live_hint),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                            }

                            item(key = "look") {
                                BonchListSection(header = stringResource(R.string.widget_config_section_look)) {
                                    BackgroundRow(
                                        config = config,
                                        onUpdate = onUpdate,
                                        shape = BonchListDefaults.rowShape(index = 0, count = 2),
                                    )
                                    ThemeRow(
                                        config = config,
                                        onUpdate = onUpdate,
                                        shape = BonchListDefaults.rowShape(index = 1, count = 2),
                                    )
                                }
                            }

                            item(key = "content") {
                                BonchListSection(
                                    items = contentSwitches(state.kind, config),
                                    header = stringResource(R.string.widget_config_section_content),
                                    footer = stringResource(R.string.widget_config_size_hint),
                                ) { entry, shape ->
                                    BonchSwitchRow(
                                        shape = shape,
                                        checked = entry.checked,
                                        onCheckedChange = { checked ->
                                            haptics.toggle(checked)
                                            onUpdate { entry.apply(it, checked) }
                                        },
                                    ) {
                                        BonchRowIcon(
                                            icon = entry.icon,
                                            container = entry.accent.container,
                                            tint = entry.accent.onContainer,
                                        )
                                        Spacer(Modifier.width(14.dp))
                                        BonchRowText(
                                            title = stringResource(entry.titleRes),
                                            subtitle = stringResource(entry.subtitleRes),
                                            titleMaxLines = 1,
                                        )
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = {
                                haptics.confirm()
                                onDone()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Text(stringResource(R.string.widget_config_done))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BackgroundRow(
    config: WidgetConfig,
    onUpdate: ((WidgetConfig) -> WidgetConfig) -> Unit,
    shape: Shape,
) {
    val accent = LocalAccentPalette.current.cyan
    BonchListRow(shape = shape, contentPadding = PaddingValues(16.dp)) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BonchRowIcon(icon = BonchIcons.Widgets, container = accent.container, tint = accent.onContainer)
                Spacer(Modifier.width(14.dp))
                Text(
                    text = stringResource(R.string.widget_config_background),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            Spacer(Modifier.height(12.dp))
            WidgetBackgroundPicker(
                selected = config.background,
                onSelect = { background -> onUpdate { it.copy(background = background) } },
            )
        }
    }
}

@Composable
private fun ThemeRow(
    config: WidgetConfig,
    onUpdate: ((WidgetConfig) -> WidgetConfig) -> Unit,
    shape: Shape,
) {
    val accent = LocalAccentPalette.current.indigo
    val haptics = LocalHaptics.current
    BonchListRow(shape = shape, contentPadding = PaddingValues(16.dp)) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BonchRowIcon(icon = BonchIcons.Palette, container = accent.container, tint = accent.onContainer)
                Spacer(Modifier.width(14.dp))
                Text(
                    text = stringResource(R.string.widget_config_theme),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            Spacer(Modifier.height(14.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                WidgetTheme.entries.forEachIndexed { index, theme ->
                    SegmentedButton(
                        selected = theme == config.theme,
                        onClick = {
                            haptics.tick()
                            onUpdate { it.copy(theme = theme) }
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = WidgetTheme.entries.size),
                        icon = {},
                        label = { Text(text = stringResource(theme.labelRes), maxLines = 1) },
                    )
                }
            }
            Text(
                text = stringResource(R.string.widget_config_theme_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

@Immutable
private data class ContentSwitch(
    val icon: ImageVector,
    val accent: AccentColors,
    @param:StringRes val titleRes: Int,
    @param:StringRes val subtitleRes: Int,
    val checked: Boolean,
    val apply: (WidgetConfig, Boolean) -> WidgetConfig,
)

@Composable
private fun contentSwitches(kind: WidgetKind, config: WidgetConfig): List<ContentSwitch> {
    val accents = LocalAccentPalette.current
    val shared = listOf(
        ContentSwitch(
            icon = Icons.Default.Person,
            accent = accents.blue,
            titleRes = R.string.widget_config_teacher,
            subtitleRes = R.string.widget_config_teacher_hint,
            checked = config.showTeacher,
            apply = { c, on -> c.copy(showTeacher = on) },
        ),
        ContentSwitch(
            icon = BonchIcons.FactCheck,
            accent = accents.green,
            titleRes = R.string.widget_config_attendance,
            subtitleRes = R.string.widget_config_attendance_hint,
            checked = config.showAttendance,
            apply = { c, on -> c.copy(showAttendance = on) },
        ),
    )
    val own = when (kind) {
        WidgetKind.NEXT_LESSON -> listOf(
            ContentSwitch(
                icon = BonchIcons.Schedule,
                accent = accents.indigo,
                titleRes = R.string.widget_config_countdown,
                subtitleRes = R.string.widget_config_countdown_hint,
                checked = config.showCountdown,
                apply = { c, on -> c.copy(showCountdown = on) },
            ),
            ContentSwitch(
                icon = Icons.AutoMirrored.Filled.List,
                accent = accents.purple,
                titleRes = R.string.widget_config_following,
                subtitleRes = R.string.widget_config_following_hint,
                checked = config.showFollowing,
                apply = { c, on -> c.copy(showFollowing = on) },
            ),
        )

        WidgetKind.TODAY -> listOf(
            ContentSwitch(
                icon = BonchIcons.History,
                accent = accents.orange,
                titleRes = R.string.widget_config_ended,
                subtitleRes = R.string.widget_config_ended_hint,
                checked = config.showEnded,
                apply = { c, on -> c.copy(showEnded = on) },
            ),
            ContentSwitch(
                icon = Icons.Default.Menu,
                accent = accents.teal,
                titleRes = R.string.widget_config_compact,
                subtitleRes = R.string.widget_config_compact_hint,
                checked = config.compactRows,
                apply = { c, on -> c.copy(compactRows = on) },
            ),
        )
    }
    return shared + own
}

internal val WidgetKind.labelRes: Int
    @StringRes get() = when (this) {
        WidgetKind.NEXT_LESSON -> R.string.widget_next_lesson_label
        WidgetKind.TODAY -> R.string.widget_today_label
    }

internal val WidgetTheme.labelRes: Int
    @StringRes get() = when (this) {
        WidgetTheme.APP -> R.string.widget_config_theme_app
        WidgetTheme.LIGHT -> R.string.widget_config_theme_light
        WidgetTheme.DARK -> R.string.widget_config_theme_dark
    }

private const val PREVIEW_HEIGHT_SHARE = 0.4f
private val PreviewGutter = 16.dp
private val PanelCorner = 28.dp

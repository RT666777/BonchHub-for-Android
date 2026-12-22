package org.bonchhub.community.feature.settings.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.BonchSwitchRow
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.settings.ThemeChoice
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.ScrollToTopHandler
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.core.winter.WinterWeather
import org.bonchhub.community.feature.settings.domain.AppIcon
import org.bonchhub.community.feature.widgets.domain.WidgetKind
import org.bonchhub.community.feature.widgets.ui.config.widgetConfigIntent
import org.bonchhub.community.navigation.ProfileAboutDestination
import org.bonchhub.community.navigation.ProfileTermsDestination
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

@Composable
fun AppSettingsRoute(
    onBack: () -> Unit,
    onOpenPage: (Any) -> Unit,
    viewModel: AppSettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleStartEffect(viewModel) {
        viewModel.onWidgetsMayHaveChanged()
        onStopOrDispose {}
    }
    AppSettingsScreen(
        uiState = uiState,
        onBack = onBack,
        onOpenPage = onOpenPage,
        onThemeSelected = viewModel::onThemeSelected,
        onAppIconSelected = viewModel::onAppIconSelected,
        onOpenWidget = { appWidgetId -> context.startActivity(widgetConfigIntent(context, appWidgetId)) },
        onAddWidget = viewModel::onAddWidget,
        onHapticsChanged = viewModel::onHapticsChanged,
        onSnowChanged = viewModel::onSnowChanged,
        onLkPrefersPhoneChanged = viewModel::onLkPrefersPhoneChanged,
        onLkPasswordSheetOpened = viewModel::onLkPasswordSheetOpened,
        onLkPasswordSubmitted = viewModel::onLkPasswordSubmitted,
        events = viewModel.events,
    )
}

@Composable
fun AppSettingsScreen(
    uiState: AppSettingsUiState,
    onBack: () -> Unit,
    onOpenPage: (Any) -> Unit,
    onThemeSelected: (ThemeChoice) -> Unit,
    onAppIconSelected: (AppIcon) -> Unit,
    onOpenWidget: (appWidgetId: Int) -> Unit,
    onAddWidget: (WidgetKind) -> Unit,
    onHapticsChanged: (Boolean) -> Unit,
    onSnowChanged: (Boolean) -> Unit = {},
    onLkPrefersPhoneChanged: (Boolean) -> Unit = {},
    onLkPasswordSheetOpened: () -> Unit = {},
    onLkPasswordSubmitted: (login: String, password: String, enablePhoneFirst: Boolean) -> Unit = { _, _, _ -> },
    events: Flow<AppSettingsEvent> = emptyFlow(),
) {
    val listState = rememberLazyListState()
    var pickingIcon by rememberSaveable { mutableStateOf(false) }
    var showingWidgets by rememberSaveable { mutableStateOf(false) }
    var editingLkPassword by rememberSaveable { mutableStateOf(false) }
    var lkEnableOnSave by rememberSaveable { mutableStateOf(false) }
    val haptics = LocalHaptics.current
    val showsSnow = remember { WinterWeather.isAvailable() }
    val appearanceRows = if (showsSnow) 5 else 4

    LaunchedEffect(events) {
        events.collect { event ->
            when (event) {
                AppSettingsEvent.LkPasswordSaved -> {
                    haptics.confirm()
                    editingLkPassword = false
                }
            }
        }
    }

    DetailScaffold(title = stringResource(R.string.profile_app), onBack = onBack) { padding ->
        ScrollToTopHandler(listState)

        CenteredContent(modifier = Modifier.padding(padding)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp),
            ) {
                item(key = "appearance") {
                    BonchListSection(header = stringResource(R.string.settings_section_appearance)) {
                        ThemeRow(
                            theme = uiState.settings.theme,
                            onThemeSelected = {
                                haptics.tick()
                                onThemeSelected(it)
                            },
                            shape = BonchListDefaults.rowShape(index = 0, count = appearanceRows),
                        )
                        AppIconRow(
                            icon = uiState.appIcon,
                            onClick = { pickingIcon = true },
                            shape = BonchListDefaults.rowShape(index = 1, count = appearanceRows),
                        )
                        WidgetsRow(
                            count = uiState.widgets.size,
                            onClick = { showingWidgets = true },
                            shape = BonchListDefaults.rowShape(index = 2, count = appearanceRows),
                        )
                        HapticsRow(
                            enabled = uiState.settings.hapticsEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) haptics.toggle(true)
                                onHapticsChanged(enabled)
                            },
                            shape = BonchListDefaults.rowShape(index = 3, count = appearanceRows),
                        )
                        if (showsSnow) {
                            SnowRow(
                                enabled = uiState.settings.snowEnabled,
                                onCheckedChange = { enabled ->
                                    haptics.toggle(enabled)
                                    onSnowChanged(enabled)
                                },
                                shape = BonchListDefaults.rowShape(index = 4, count = appearanceRows),
                            )
                        }
                    }
                }

                uiState.lkDirect?.let { lk ->
                    item(key = "lk_direct") {
                        LkDirectSection(
                            state = lk,
                            onPrefersPhoneChanged = { enabled ->
                                haptics.toggle(enabled)
                                onLkPrefersPhoneChanged(enabled)
                            },
                            onOpenPassword = { enableOnSave ->
                                lkEnableOnSave = enableOnSave
                                onLkPasswordSheetOpened()
                                editingLkPassword = true
                            },
                        )
                    }
                }

                item(key = "version") {
                    BonchListSection(header = stringResource(R.string.settings_section_version)) {
                        VersionRow(shape = BonchListDefaults.rowShape(index = 0, count = 1))
                    }
                }

                item(key = "info") {
                    BonchListSection(
                        items = InfoEntry.entries,
                        header = stringResource(R.string.settings_section_info),
                    ) { entry, shape ->
                        InfoRow(entry = entry, shape = shape, onClick = { onOpenPage(entry.route) })
                    }
                }
            }
        }

        if (pickingIcon) {
            AppIconSheet(
                selected = uiState.appIcon,
                onSelect = onAppIconSelected,
                onDismiss = { pickingIcon = false },
            )
        }

        val lk = uiState.lkDirect
        if (editingLkPassword && lk != null) {
            LkPasswordSheet(
                initialLogin = lk.storedLogin.orEmpty(),
                check = uiState.lkPasswordCheck,
                onSubmit = { login, password -> onLkPasswordSubmitted(login, password, lkEnableOnSave) },
                onDismiss = { editingLkPassword = false },
            )
        }

        if (showingWidgets) {
            WidgetsSheet(
                widgets = uiState.widgets,
                canAdd = uiState.canAddWidgets,
                onOpen = onOpenWidget,
                onAdd = onAddWidget,
                onDismiss = { showingWidgets = false },
            )
        }
    }
}

@Composable
private fun AppIconRow(icon: AppIcon, onClick: () -> Unit, shape: Shape) {
    BonchListRow(shape = shape, onClick = onClick) {
        AppIconMark(icon = icon, size = 40.dp)
        Spacer(Modifier.width(14.dp))
        BonchRowText(
            title = stringResource(R.string.settings_app_icon),
            subtitle = stringResource(icon.labelRes),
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

@Composable
private fun ThemeRow(
    theme: ThemeChoice,
    onThemeSelected: (ThemeChoice) -> Unit,
    shape: Shape,
) {
    val accent = LocalAccentPalette.current.indigo

    BonchListRow(shape = shape, contentPadding = PaddingValues(16.dp)) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BonchRowIcon(
                    icon = BonchIcons.Palette,
                    container = accent.container,
                    tint = accent.onContainer,
                )
                Spacer(Modifier.width(14.dp))
                Text(
                    text = stringResource(R.string.settings_theme),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }

            Spacer(Modifier.height(14.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ThemeChoice.entries.forEachIndexed { index, choice ->
                    SegmentedButton(
                        selected = choice == theme,
                        onClick = { onThemeSelected(choice) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = ThemeChoice.entries.size,
                        ),
                        icon = {},
                        label = {
                            Text(text = stringResource(choice.labelRes), maxLines = 1)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun WidgetsRow(count: Int, onClick: () -> Unit, shape: Shape) {
    val accent = LocalAccentPalette.current.cyan

    BonchListRow(shape = shape, onClick = onClick) {
        BonchRowIcon(
            icon = BonchIcons.Widgets,
            container = accent.container,
            tint = accent.onContainer,
        )
        Spacer(Modifier.width(14.dp))
        BonchRowText(
            title = stringResource(R.string.settings_widgets),
            subtitle = if (count > 0) {
                pluralStringResource(R.plurals.settings_widgets_count, count, count)
            } else {
                stringResource(R.string.settings_widgets_none)
            },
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

@Composable
private fun HapticsRow(
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    shape: Shape,
) {
    val accent = LocalAccentPalette.current.purple

    BonchSwitchRow(shape = shape, checked = enabled, onCheckedChange = onCheckedChange) {
        BonchRowIcon(
            icon = BonchIcons.Vibration,
            container = accent.container,
            tint = accent.onContainer,
        )
        Spacer(Modifier.width(14.dp))
        BonchRowText(
            title = stringResource(R.string.settings_haptics),
            subtitle = stringResource(R.string.settings_haptics_subtitle),
            titleMaxLines = 1,
        )
    }
}

@Composable
private fun SnowRow(
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    shape: Shape,
) {
    val accent = LocalAccentPalette.current.cyan

    BonchSwitchRow(shape = shape, checked = enabled, onCheckedChange = onCheckedChange) {
        BonchRowIcon(
            icon = BonchIcons.Snowflake,
            container = accent.container,
            tint = accent.onContainer,
        )
        Spacer(Modifier.width(14.dp))
        BonchRowText(title = stringResource(R.string.settings_snow), titleMaxLines = 1)
    }
}

@Composable
private fun VersionRow(shape: Shape) {
    val accent = LocalAccentPalette.current.teal

    BonchListRow(shape = shape, onClick = null) {
        BonchRowIcon(
            icon = BonchIcons.SystemUpdate,
            container = accent.container,
            tint = accent.onContainer,
        )
        Spacer(Modifier.width(14.dp))
        BonchRowText(
            title = stringResource(R.string.settings_installed_version),
            subtitle = stringResource(
                R.string.profile_version,
                BuildConfig.VERSION_NAME,
                BuildConfig.VERSION_CODE,
            ),
            titleMaxLines = 1,
        )
    }
}

@Composable
private fun InfoRow(entry: InfoEntry, shape: Shape, onClick: () -> Unit) {
    val accent = entry.accent()

    BonchListRow(shape = shape, onClick = onClick) {
        BonchRowIcon(icon = entry.icon(), container = accent.container, tint = accent.onContainer)
        Spacer(Modifier.width(14.dp))
        BonchRowText(
            title = stringResource(entry.titleRes),
            subtitle = stringResource(entry.subtitleRes),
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

private enum class InfoEntry(
    val route: Any,
    @param:StringRes val titleRes: Int,
    @param:StringRes val subtitleRes: Int,
) {
    TERMS(
        route = ProfileTermsDestination,
        titleRes = R.string.terms_title,
        subtitleRes = R.string.terms_subtitle,
    ),
    ABOUT(
        route = ProfileAboutDestination,
        titleRes = R.string.about_title,
        subtitleRes = R.string.about_subtitle,
    ),
}

@Composable
private fun InfoEntry.icon(): ImageVector = when (this) {
    InfoEntry.TERMS -> BonchIcons.Description
    InfoEntry.ABOUT -> Icons.Default.Info
}

@Composable
private fun InfoEntry.accent(): AccentColors = with(LocalAccentPalette.current) {
    when (this@accent) {
        InfoEntry.TERMS -> green
        InfoEntry.ABOUT -> blue
    }
}

private val ThemeChoice.labelRes: Int
    @StringRes get() = when (this) {
        ThemeChoice.SYSTEM -> R.string.settings_theme_system
        ThemeChoice.LIGHT -> R.string.settings_theme_light
        ThemeChoice.DARK -> R.string.settings_theme_dark
    }

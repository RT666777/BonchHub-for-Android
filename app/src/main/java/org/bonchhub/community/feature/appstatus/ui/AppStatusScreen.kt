package org.bonchhub.community.feature.appstatus.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.LoadStatus
import org.bonchhub.community.core.ui.ScrollToTopHandler
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.core.ui.formatUpdatedAt
import org.bonchhub.community.feature.appstatus.domain.AppStats
import org.bonchhub.community.feature.appstatus.domain.MonitoredService
import org.bonchhub.community.feature.appstatus.domain.ServiceAvailability
import org.bonchhub.community.feature.appstatus.domain.ServiceStatus
import java.text.NumberFormat
import java.util.Locale

@Composable
fun AppStatusRoute(
    onBack: () -> Unit,
    viewModel: AppStatusViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    AppStatusScreen(
        uiState = uiState,
        onBack = onBack,
        onRefresh = viewModel::onRefresh,
        onRetryServices = viewModel::onRetryServices,
        onRetryStats = viewModel::onRetryStats,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppStatusScreen(
    uiState: AppStatusUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRetryServices: () -> Unit,
    onRetryStats: () -> Unit,
) {
    val listState = rememberLazyListState()

    DetailScaffold(title = stringResource(R.string.menu_app_status), onBack = onBack) { innerPadding ->
        ScrollToTopHandler(listState)

        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.padding(innerPadding).fillMaxSize(),
        ) {
            CenteredContent {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp),
                ) {
                    item(key = "services") {
                        BonchListSection(
                            items = MonitoredService.entries,
                            header = stringResource(R.string.app_status_services_header),
                            footer = servicesFooter(uiState),
                        ) { service, shape ->
                            ServiceRow(
                                service = service,
                                status = uiState.services?.services
                                    ?.firstOrNull { it.service == service },
                                loadStatus = uiState.servicesStatus,
                                shape = shape,
                                onRetry = onRetryServices,
                            )
                        }
                    }

                    item(key = "stats") {
                        StatsSection(
                            stats = uiState.stats,
                            loadStatus = uiState.statsStatus,
                            onRetry = onRetryStats,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ServiceRow(
    service: MonitoredService,
    status: ServiceStatus?,
    loadStatus: LoadStatus,
    shape: androidx.compose.ui.graphics.Shape,
    onRetry: () -> Unit,
) {
    BonchListRow(shape = shape) {
        BonchRowText(title = stringResource(service.labelRes), titleMaxLines = 1)
        Spacer(Modifier.width(12.dp))
        when {
            status != null -> StatusPill(status.availability)
            loadStatus.hasFailed -> TextButton(onClick = onRetry) {
                Text(stringResource(R.string.action_retry))
            }

            else -> CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        }
    }
}

@Composable
private fun StatusPill(availability: ServiceAvailability) {
    val palette = LocalAccentPalette.current
    val family = when (availability) {
        ServiceAvailability.UP -> palette.green
        ServiceAvailability.DEGRADED -> palette.orange
        ServiceAvailability.DOWN -> palette.red
        ServiceAvailability.UNKNOWN -> null
    }
    val color = family?.accent ?: MaterialTheme.colorScheme.onSurfaceVariant

    Row(verticalAlignment = Alignment.CenterVertically) {
        Dot(color)
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(availability.labelRes),
            style = MaterialTheme.typography.labelLarge,
            color = color,
        )
    }
}

@get:StringRes
private val ServiceAvailability.labelRes: Int
    get() = when (this) {
        ServiceAvailability.UP -> R.string.app_status_online
        ServiceAvailability.DEGRADED -> R.string.app_status_degraded
        ServiceAvailability.DOWN -> R.string.app_status_offline
        ServiceAvailability.UNKNOWN -> R.string.app_status_unknown
    }

@Composable
private fun Dot(color: Color) {
    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
}

@Composable
private fun StatsSection(
    stats: AppStats?,
    loadStatus: LoadStatus,
    onRetry: () -> Unit,
) {
    val rows = listOfNotNull(
        StatRow(R.string.app_status_installations, stats?.uniqueInstallations?.formatted()),
        StatRow(R.string.app_status_registered, stats?.registeredUsers?.formatted()),
        StatRow(
            labelRes = R.string.app_status_daily,
            value = stats?.averageDailyUsers?.rounded(),
            placeholderRes = if (stats != null) R.string.app_status_accumulating else null,
        ),
        StatRow(
            labelRes = R.string.app_status_weekly,
            value = stats?.averageWeeklyUsers?.rounded(),
            placeholderRes = if (stats != null) R.string.app_status_accumulating else null,
        ),
        StatRow(
            labelRes = R.string.app_status_online_now,
            value = stats?.onlineUsers?.formatted(),
            isOnlineCount = (stats?.onlineUsers ?: 0) > 0,
        ),
    )

    BonchListSection(
        items = rows,
        header = stringResource(R.string.app_status_stats_header),
        footer = statsFooter(stats),
    ) { row, shape ->
        BonchListRow(shape = shape) {
            BonchRowText(title = stringResource(row.labelRes), titleMaxLines = 1)
            Spacer(Modifier.width(12.dp))
            when {
                row.value != null -> Text(
                    text = row.value,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (row.isOnlineCount) {
                        LocalAccentPalette.current.green.accent
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )

                row.placeholderRes != null -> Text(
                    text = stringResource(row.placeholderRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                loadStatus.hasFailed -> TextButton(onClick = onRetry) {
                    Text(stringResource(R.string.action_retry))
                }

                else -> CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                )
            }
        }
    }
}

private data class StatRow(
    @param:StringRes val labelRes: Int,
    val value: String?,
    @param:StringRes val placeholderRes: Int? = null,
    val isOnlineCount: Boolean = false,
)

@Composable
private fun servicesFooter(uiState: AppStatusUiState): String {
    val purpose = stringResource(R.string.app_status_services_footer)
    val minutesAgo = uiState.checkedMinutesAgo ?: return purpose
    val checkedAt = uiState.checkedAt ?: return purpose

    val checked = when {
        minutesAgo < 1 -> stringResource(R.string.app_status_checked_just_now)
        minutesAgo < MINUTES_PER_HOUR -> {
            val minutes = minutesAgo.toInt()
            stringResource(
                R.string.app_status_checked_ago,
                pluralStringResource(R.plurals.minutes, minutes, minutes),
            )
        }

        else -> stringResource(R.string.app_status_checked_at, formatUpdatedAt(checkedAt))
    }
    return "$purpose $checked"
}

private const val MINUTES_PER_HOUR = 60

@Composable
private fun statsFooter(stats: AppStats?): String {
    if (stats == null) return stringResource(R.string.app_status_stats_footer_pending)
    val days = stats.effectiveDailyDays
    val weeks = stats.effectiveWeeklyWeeks
    if (days <= 0 && weeks <= 0) return stringResource(R.string.app_status_stats_footer_empty)
    return stringResource(
        R.string.app_status_stats_footer,
        pluralStringResource(R.plurals.days, days, days),
        pluralStringResource(R.plurals.weeks, weeks, weeks),
    )
}

@get:StringRes
private val MonitoredService.labelRes: Int
    get() = when (this) {
        MonitoredService.API -> R.string.app_status_service_api
        MonitoredService.SUT_RU -> R.string.app_status_service_sut
        MonitoredService.LK_SUT_RU -> R.string.app_status_service_lk
    }

private fun Int.formatted(): String = CountFormat.format(this)

private fun Double.rounded(): String = CountFormat.format(Math.round(this))

private val CountFormat: NumberFormat =
    NumberFormat.getIntegerInstance(Locale.forLanguageTag("ru-RU"))

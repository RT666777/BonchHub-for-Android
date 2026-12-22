package org.bonchhub.community.feature.presence.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import org.bonchhub.community.R
import org.bonchhub.community.core.ui.formatDayMonth
import org.bonchhub.community.feature.presence.domain.PresenceLabel
import java.time.LocalTime

@Composable
fun presenceLabelText(label: PresenceLabel): String = when (label) {
    PresenceLabel.Online -> stringResource(R.string.presence_online)
    PresenceLabel.JustNow -> stringResource(R.string.presence_just_now)
    is PresenceLabel.MinutesAgo ->
        pluralStringResource(R.plurals.presence_minutes_ago, label.minutes, label.minutes)
    is PresenceLabel.Today -> stringResource(R.string.presence_today, label.time.clock())
    is PresenceLabel.Yesterday -> stringResource(R.string.presence_yesterday, label.time.clock())
    is PresenceLabel.OnDay -> formatDayMonth(label.date)
}

private fun LocalTime.clock(): String = "%d:%02d".format(hour, minute)

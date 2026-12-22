package org.bonchhub.community.core.ratelimit

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.core.ui.waitText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import java.time.Duration
import java.time.Instant
import javax.inject.Inject

@HiltViewModel
class RateLimitViewModel @Inject constructor(
    private val alerts: RateLimitAlerts,
    private val clock: AppClock,
) : ViewModel() {
    val notice: StateFlow<RateLimitNotice?> = alerts.notice

    fun now(): Instant = clock.instant()

    fun dismiss(shown: RateLimitNotice) = alerts.dismiss(shown)
}

@Composable
fun RateLimitGate(viewModel: RateLimitViewModel = hiltViewModel()) {
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val shown = notice ?: return
    RateLimitSheet(notice = shown, now = viewModel::now, onDismiss = { viewModel.dismiss(shown) })
}

@Composable
private fun RateLimitSheet(
    notice: RateLimitNotice,
    now: () -> Instant,
    onDismiss: () -> Unit,
) {
    val resources = LocalResources.current
    val retryAt = notice.retryAt

    val current by produceState(initialValue = now(), retryAt) {
        if (retryAt == null) return@produceState
        while (true) {
            value = now()
            val remaining = Duration.between(value, retryAt).toMillis()
            if (remaining <= 0) break
            val untilNextSecond = remaining % MILLIS_PER_SECOND
            delay(if (untilNextSecond > MIN_TICK_MILLIS) untilNextSecond else MILLIS_PER_SECOND)
        }
    }

    val retryLine = when {
        retryAt == null -> null
        current >= retryAt -> stringResource(R.string.rate_limit_retry_now)
        else -> stringResource(R.string.rate_limit_retry_in, resources.waitText(retryAt, current))
    }

    BonchModalSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(top = 8.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = BonchIcons.Schedule,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp),
            )

            Spacer(Modifier.height(16.dp))
            Text(
                text = notice.title ?: stringResource(R.string.rate_limit_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(8.dp))
            Text(
                text = notice.message ?: stringResource(R.string.rate_limit_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (retryLine != null) {
                Text(
                    text = retryLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(Modifier.height(24.dp))
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.rate_limit_ok))
            }
        }
    }
}

private const val MILLIS_PER_SECOND = 1_000L

private const val MIN_TICK_MILLIS = 10L

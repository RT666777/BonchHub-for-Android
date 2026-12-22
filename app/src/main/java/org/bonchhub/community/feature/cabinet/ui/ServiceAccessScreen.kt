package org.bonchhub.community.feature.cabinet.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.ui.copyPlainText
import org.bonchhub.community.core.ui.openUrl
import org.bonchhub.community.feature.cabinet.domain.CABINET_URL
import org.bonchhub.community.feature.cabinet.domain.ServiceAccess
import org.bonchhub.community.feature.cabinet.domain.WifiNetwork
import kotlinx.coroutines.launch

@Composable
fun ServiceAccessRoute(onBack: () -> Unit, viewModel: ServiceAccessViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val copied = stringResource(R.string.users_copied)
    val onCopy: (String) -> Unit = { value ->
        scope.launch { if (clipboard.copyPlainText(value)) snackbarHostState.showSnackbar(copied) }
    }
    CabinetPage(
        title = stringResource(R.string.menu_service_access),
        icon = BonchIcons.Wifi,
        emptyTitle = stringResource(R.string.service_access_empty_title),
        uiState = uiState,
        onBack = onBack,
        onRefresh = viewModel::onRefresh,
        onRetry = viewModel::onRetry,
        isEmpty = { it.isEmpty },
        snackbarHostState = snackbarHostState,
    ) { access -> serviceAccessBody(access, onCopy, context::openUrl) }
}

private fun LazyListScope.serviceAccessBody(access: ServiceAccess, onCopy: (String) -> Unit, onOpen: (String) -> Unit) {
    if (access.usesLogin) {
        item(key = "login") { LoginSection(access.login, onCopy, onOpen) }
    }
    access.networks.forEachIndexed { index, network ->
        item(key = "network-$index") { NetworkSection(network, onCopy) }
    }
    if (access.hasLms) {
        item(key = "lms") { LmsSection(access, onCopy, onOpen) }
    }
}

@Composable
private fun LoginSection(login: String?, onCopy: (String) -> Unit, onOpen: (String) -> Unit) {
    AccessSection(
        header = stringResource(R.string.service_access_account),
        footer = stringResource(R.string.service_access_account_footer),
        rows = listOf(
            AccessRow(
                label = R.string.service_access_login,
                value = login ?: stringResource(R.string.service_access_login_missing),
                onClick = login?.let { { onCopy(it) } },
            ),
            AccessRow(
                label = R.string.service_access_password,
                value = stringResource(R.string.service_access_password_reset),
                opensSite = true,
                onClick = { onOpen(CABINET_URL) },
            ),
        ),
    )
}

@Composable
private fun NetworkSection(network: WifiNetwork, onCopy: (String) -> Unit) {
    val skipCertificate = stringResource(R.string.service_access_certificate_skip)
    val footer = listOfNotNull(
        if (network.needsLogin) stringResource(R.string.service_access_login_footer) else null,
        if (network.hasWebSignIn) stringResource(R.string.service_access_web_footer) else null,
    ).joinToString(" ")
    AccessSection(
        header = network.label.ifEmpty { stringResource(R.string.service_access_network) },
        footer = footer.ifEmpty { null },
        rows = buildList {
            add(AccessRow(R.string.service_access_ssid, network.ssid) { onCopy(network.ssid) })
            network.password?.let { add(AccessRow(R.string.service_access_key, it) { onCopy(it) }) }
            network.security?.let { add(AccessRow(R.string.service_access_security, it)) }
            network.eapMethods.firstOrNull()?.let { add(AccessRow(R.string.service_access_eap, it)) }
            network.eapMethods.drop(1).takeIf { it.isNotEmpty() }?.let {
                add(AccessRow(R.string.service_access_eap_inner, it.joinToString(", ")))
            }
            if (network.validatesServerCertificate == false) {
                add(AccessRow(R.string.service_access_certificate, skipCertificate))
            }
        },
    )
}

@Composable
private fun LmsSection(access: ServiceAccess, onCopy: (String) -> Unit, onOpen: (String) -> Unit) {
    AccessSection(
        header = stringResource(R.string.service_access_lms),
        rows = buildList {
            access.lmsUrl?.let { add(AccessRow(R.string.service_access_lms_address, it, opensSite = true) { onOpen(it) }) }
            access.lmsCodeWord?.let { add(AccessRow(R.string.service_access_lms_code, it) { onCopy(it) }) }
            access.lmsSupport?.let { add(AccessRow(R.string.service_access_support, it) { onCopy(it) }) }
        },
    )
}

private class AccessRow(
    @param:StringRes val label: Int,
    val value: String,
    val opensSite: Boolean = false,
    val onClick: (() -> Unit)? = null,
)

@Composable
private fun AccessSection(header: String, rows: List<AccessRow>, footer: String? = null) {
    BonchListSection(items = rows, header = header, footer = footer) { row, shape -> AccessRowView(row, shape) }
}

@Composable
private fun AccessRowView(row: AccessRow, shape: Shape) {
    BonchListRow(shape = shape, onClick = row.onClick) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(row.label),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(text = row.value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        }
        if (row.onClick != null) {
            Spacer(Modifier.width(12.dp))
            Icon(
                imageVector = if (row.opensSite) BonchIcons.OpenInNew else BonchIcons.ContentCopy,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

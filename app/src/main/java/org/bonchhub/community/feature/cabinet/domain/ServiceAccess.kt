package org.bonchhub.community.feature.cabinet.domain

import androidx.compose.runtime.Immutable

@Immutable
data class ServiceAccess(
    val networks: List<WifiNetwork>,
    val login: String?,
    val lmsUrl: String?,
    val lmsCodeWord: String?,
    val lmsSupport: String?,
) {
    val hasLms: Boolean get() = lmsUrl != null || lmsCodeWord != null || lmsSupport != null

    val usesLogin: Boolean get() = login != null || networks.any { it.needsLogin }

    val isEmpty: Boolean get() = networks.isEmpty() && login == null && !hasLms
}

@Immutable
data class WifiNetwork(
    val ssid: String,
    val label: String,
    val password: String?,
    val security: String?,
    val eapMethods: List<String>,
    val hasWebSignIn: Boolean,
    val validatesServerCertificate: Boolean?,
) {
    val needsLogin: Boolean
        get() = eapMethods.isNotEmpty() || security?.contains("enterprise", ignoreCase = true) == true
}

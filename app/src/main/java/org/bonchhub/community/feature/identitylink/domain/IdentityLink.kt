package org.bonchhub.community.feature.identitylink.domain

import androidx.compose.runtime.Immutable
import java.net.URI

@Immutable
data class IdentityLinkConfirmation(
    val clientTitle: String,
    val scopeSummary: String,
    val subjectLabel: String?,
    val returnUrl: String?,
    val student: IdentityLinkStudent,
    val isRelink: Boolean,
)

@Immutable
data class IdentityLinkStudent(
    val firstName: String?,
    val lastName: String?,
    val groupName: String?,
) {
    val displayName: String = listOfNotNull(lastName, firstName)
        .map(String::trim)
        .filter(String::isNotEmpty)
        .joinToString(" ")
}

enum class IdentityLinkFailure {
    CABINET_NOT_LINKED,

    REQUEST_EXPIRED,

    ALREADY_LINKED,

    SIGNED_OUT,

    REFUSED,

    UNAVAILABLE,
    ;

    val isWorthRetrying: Boolean get() = this == UNAVAILABLE
}

@Immutable
data class IdentityLinkRefusal(
    val failure: IdentityLinkFailure,
    val serverMessage: String? = null,
)

private const val LINK_HOST = "link"

private val LINK_CODE = Regex("^[A-Za-z0-9_-]{16,128}$")

fun identityLinkCodeOf(uri: String?): String? {
    val address = uri?.takeIf { it.isNotBlank() } ?: return null
    val parsed = runCatching { URI(address) }.getOrNull() ?: return null
    if (!LINK_HOST.equals(parsed.host, ignoreCase = true)) return null
    val code = parsed.rawPath.orEmpty().trim('/')
    return code.takeIf { LINK_CODE.matches(it) }
}

package org.bonchhub.community.core.lkdirect

import java.io.IOException

sealed class LkDirectException(message: String) : IOException(message) {
    data object NoCredentials : LkDirectException("no cabinet credentials on this device")

    data object CredentialsRejected : LkDirectException("the cabinet refused the stored credentials")

    data object SessionExpired : LkDirectException("the cabinet session has expired")

    data object Offline : LkDirectException("no connection")

    data object Blocked : LkDirectException("the cabinet refused the request (403)")

    data class Unreachable(val requestMayHaveArrived: Boolean) :
        LkDirectException("the cabinet did not answer")

    data class BadStatus(val status: Int) : LkDirectException("the cabinet answered HTTP $status")

    class UnexpectedPage(message: String) : LkDirectException(message)

    class Rejected(message: String) : LkDirectException(message)

    val needsUserAction: Boolean get() = this == NoCredentials || this == CredentialsRejected

    companion object {
        fun forStatus(status: Int): LkDirectException = if (status == 403) Blocked else BadStatus(status)
    }
}

package org.bonchhub.community.feature.messenger.ui.groups

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.res.stringResource
import org.bonchhub.community.R
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import org.bonchhub.community.feature.messenger.data.MembersUnavailableException
import org.bonchhub.community.feature.messenger.domain.GROUP_MAX_MEMBERS
import org.bonchhub.community.feature.messenger.domain.GroupTitleRule
import org.bonchhub.community.feature.messenger.domain.joinNames
import kotlinx.coroutines.CancellationException
import java.io.IOException

enum class GroupOperation { CREATE, ADD_MEMBERS, RENAME, SET_AVATAR, REMOVE_MEMBER, SET_ROLE, LEAVE, MUTE, REFRESH }

enum class GroupFailureKind {
    MEMBERS_UNAVAILABLE, OFFLINE, FORBIDDEN, MEMBER_GONE, NOT_A_MEMBER, FULL, PHOTO, TITLE, OWN_ROLE,
    BAD_REQUEST, SERVER, UNKNOWN,
}

@Immutable
data class GroupFailure(
    val operation: GroupOperation,
    val kind: GroupFailureKind,
    val unavailableUserIds: List<String> = emptyList(),
)

fun groupFailureOf(error: Throwable, operation: GroupOperation): GroupFailure? {
    if (error is CancellationException || error.isShownAsRateLimitAlert) return null
    val kind = when (error) {
        is MembersUnavailableException ->
            return GroupFailure(operation, GroupFailureKind.MEMBERS_UNAVAILABLE, error.userIds)
        is ApiException -> when (error.statusCode) {
            403 -> GroupFailureKind.FORBIDDEN
            404 -> if (operation == GroupOperation.REMOVE_MEMBER || operation == GroupOperation.SET_ROLE) {
                GroupFailureKind.MEMBER_GONE
            } else {
                GroupFailureKind.NOT_A_MEMBER
            }
            409 -> if (operation == GroupOperation.CREATE || operation == GroupOperation.SET_AVATAR) {
                GroupFailureKind.PHOTO
            } else {
                GroupFailureKind.FULL
            }
            400, 422 -> when (operation) {
                GroupOperation.CREATE, GroupOperation.RENAME -> GroupFailureKind.TITLE
                GroupOperation.SET_ROLE -> GroupFailureKind.OWN_ROLE
                else -> GroupFailureKind.BAD_REQUEST
            }
            in 500..599 -> GroupFailureKind.SERVER
            else -> GroupFailureKind.UNKNOWN
        }
        is IOException -> GroupFailureKind.OFFLINE
        else -> GroupFailureKind.UNKNOWN
    }
    return GroupFailure(operation, kind)
}

@Immutable
data class GroupFailureText(val title: String, val message: String)

@Composable
fun groupFailureText(failure: GroupFailure, name: (String) -> String? = { null }): GroupFailureText {
    val title = stringResource(failureTitle(failure.operation))
    return when (failure.kind) {
        GroupFailureKind.MEMBERS_UNAVAILABLE -> {
            val ids = failure.unavailableUserIds
            val names = ids.mapNotNull(name)
            val single = ids.size == 1
            val who = when {
                names.isNotEmpty() && names.size == ids.size && single ->
                    stringResource(R.string.group_error_unavailable_one_named, names[0])
                names.isNotEmpty() && names.size == ids.size ->
                    stringResource(
                        R.string.group_error_unavailable_many_named,
                        joinNames(names, stringResource(R.string.group_service_and)),
                    )
                single -> stringResource(R.string.group_error_unavailable_one)
                else -> stringResource(R.string.group_error_unavailable_many)
            }
            val consequence = stringResource(
                if (failure.operation == GroupOperation.CREATE) {
                    R.string.group_error_unavailable_create
                } else {
                    R.string.group_error_unavailable_add
                },
            )
            GroupFailureText(
                title = stringResource(
                    if (single) R.string.group_error_unavailable_title_one else R.string.group_error_unavailable_title_many,
                ),
                message = "$who ${stringResource(R.string.group_error_unavailable_reason)} $consequence",
            )
        }
        GroupFailureKind.OFFLINE -> GroupFailureText(title, stringResource(R.string.group_error_offline))
        GroupFailureKind.FORBIDDEN -> GroupFailureText(
            title,
            stringResource(
                when (failure.operation) {
                    GroupOperation.RENAME, GroupOperation.SET_AVATAR -> R.string.group_error_forbidden_info
                    GroupOperation.REMOVE_MEMBER -> R.string.group_error_forbidden_remove
                    GroupOperation.SET_ROLE -> R.string.group_error_forbidden_role
                    else -> R.string.group_error_forbidden
                },
            ),
        )
        GroupFailureKind.MEMBER_GONE -> GroupFailureText(title, stringResource(R.string.group_error_member_gone))
        GroupFailureKind.NOT_A_MEMBER -> GroupFailureText(title, stringResource(R.string.group_error_not_member))
        GroupFailureKind.FULL -> GroupFailureText(title, stringResource(R.string.group_error_full, GROUP_MAX_MEMBERS))
        GroupFailureKind.PHOTO -> GroupFailureText(
            title,
            stringResource(
                if (failure.operation == GroupOperation.CREATE) R.string.group_error_photo_create else R.string.group_error_photo,
            ),
        )
        GroupFailureKind.TITLE -> GroupFailureText(
            title,
            stringResource(R.string.group_error_title, GroupTitleRule.MAX_LENGTH),
        )
        GroupFailureKind.OWN_ROLE -> GroupFailureText(title, stringResource(R.string.group_error_own_role))
        GroupFailureKind.BAD_REQUEST -> GroupFailureText(title, stringResource(R.string.group_error_bad_request))
        GroupFailureKind.SERVER -> GroupFailureText(title, stringResource(R.string.group_error_server))
        GroupFailureKind.UNKNOWN -> GroupFailureText(title, stringResource(R.string.group_error_unknown))
    }
}

private fun failureTitle(operation: GroupOperation): Int = when (operation) {
    GroupOperation.CREATE -> R.string.group_error_create
    GroupOperation.ADD_MEMBERS -> R.string.group_error_add
    GroupOperation.RENAME -> R.string.group_error_rename
    GroupOperation.SET_AVATAR -> R.string.group_error_avatar
    GroupOperation.REMOVE_MEMBER -> R.string.group_error_remove
    GroupOperation.SET_ROLE -> R.string.group_error_role
    GroupOperation.LEAVE -> R.string.group_error_leave
    GroupOperation.MUTE -> R.string.group_error_mute
    GroupOperation.REFRESH -> R.string.group_error_refresh
}

@Composable
fun GroupFailureSheet(
    failure: GroupFailure,
    onDismiss: () -> Unit,
    name: (String) -> String? = { null },
    onRemoveUnavailable: ((List<String>) -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
) {
    val text = groupFailureText(failure, name)
    val removes = failure.unavailableUserIds.isNotEmpty() && onRemoveUnavailable != null
    val retries = !removes && onRetry != null &&
        failure.kind in setOf(GroupFailureKind.OFFLINE, GroupFailureKind.SERVER, GroupFailureKind.UNKNOWN)
    org.bonchhub.community.core.designsystem.component.BonchConfirmSheet(
        icon = org.bonchhub.community.core.designsystem.component.BonchIcons.Group,
        title = text.title,
        body = text.message,
        confirmLabel = stringResource(
            when {
                removes -> R.string.group_error_remove_unavailable
                retries -> R.string.group_error_retry
                else -> R.string.group_error_ok
            },
        ),
        onConfirm = {
            onDismiss()
            when {
                removes -> onRemoveUnavailable?.invoke(failure.unavailableUserIds)
                retries -> onRetry?.invoke()
            }
        },
        onDismiss = onDismiss,
    )
}

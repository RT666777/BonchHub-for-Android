package org.bonchhub.community.feature.search.ui

import org.bonchhub.community.feature.search.domain.SearchItem
import org.bonchhub.community.feature.search.domain.SearchKind
import org.bonchhub.community.feature.search.domain.SearchReach
import org.bonchhub.community.feature.search.domain.SearchReachability
import org.bonchhub.community.navigation.AppLink
import org.bonchhub.community.navigation.AppLinkTab
import org.bonchhub.community.navigation.FeedDestination
import org.bonchhub.community.navigation.ProfileEditDestination
import org.bonchhub.community.navigation.ProfileUsernameDestination
import org.bonchhub.community.navigation.PublicProfileDestination
import org.bonchhub.community.navigation.TaskEditorDestination
import org.bonchhub.community.navigation.TasksDestination
import org.bonchhub.community.navigation.TeacherDetailDestination
import org.bonchhub.community.navigation.appLinkOf
import org.bonchhub.community.navigation.requiresAccount

sealed interface SearchTarget {
    data class InMenu(val pages: List<Any>) : SearchTarget

    data class Elsewhere(val link: AppLink) : SearchTarget

    data object MenuRoot : SearchTarget

    data object NeedsAccount : SearchTarget
}

fun searchTargetOf(item: SearchItem, isSignedIn: Boolean): SearchTarget? {
    val target = searchDestinationOf(item) ?: return null
    if (item.isLocked) return SearchTarget.NeedsAccount
    if (isSignedIn) return target
    val personal = when (target) {
        is SearchTarget.InMenu -> target.pages.any(::requiresAccount)
        is SearchTarget.Elsewhere -> (target.link as? AppLink.InTab)?.requiresAccount == true ||
            item.action == ACTION_EDIT_PROFILE
        else -> false
    }
    return if (personal) SearchTarget.NeedsAccount else target
}

fun searchReachability(isSignedIn: Boolean): SearchReachability = SearchReachability { item ->
    when (searchTargetOf(item, isSignedIn)) {
        null -> SearchReach.NOWHERE
        SearchTarget.NeedsAccount -> SearchReach.NEEDS_ACCOUNT
        else -> SearchReach.OPEN
    }
}

internal fun searchDestinationOf(item: SearchItem): SearchTarget? {
    if (item.isCatalog && item.link?.let(::anchorOf) in ANCHORS_THIS_BUILD_LACKS) return null

    when (item.action) {
        ACTION_NEW_TASK -> return SearchTarget.InMenu(listOf(TasksDestination, TaskEditorDestination()))
        ACTION_EDIT_PROFILE -> return SearchTarget.Elsewhere(AppLink.InTab(AppLinkTab.PROFILE, listOf(ProfileEditDestination)))
        ACTION_USERNAME_QR ->
            return SearchTarget.Elsewhere(AppLink.InTab(AppLinkTab.PROFILE, listOf(ProfileUsernameDestination)))
    }

    when (item.kind) {
        SearchKind.TEACHER -> item.teacherId?.takeIf { it > 0 }?.let {
            return SearchTarget.InMenu(listOf(TeacherDetailDestination(it)))
        }
        SearchKind.PERSON, SearchKind.CHAT -> if (item.link == null) {
            item.userId?.takeIf { it.isNotEmpty() }?.let {
                return SearchTarget.InMenu(listOf(PublicProfileDestination(userId = it)))
            }
        }
    }

    return when (val link = appLinkOf(item.link)) {
        null -> null
        is AppLink.User -> SearchTarget.InMenu(listOf(PublicProfileDestination(username = link.username)))
        is AppLink.InTab -> when {
            link.tab != AppLinkTab.MENU -> SearchTarget.Elsewhere(link)
            link.pages.isEmpty() -> SearchTarget.MenuRoot
            link.pages.first() == FeedDestination -> SearchTarget.Elsewhere(link)
            else -> SearchTarget.InMenu(link.pages)
        }
    }
}

private fun anchorOf(link: String): String? =
    link.substringAfter('?', "").split('&').firstOrNull { it.startsWith("highlight=") }?.substringAfter('=')

private val ANCHORS_THIS_BUILD_LACKS = setOf("app-animations", "app-skip-weekends", "privacy-online-status")

private const val ACTION_NEW_TASK = "task.create"
private const val ACTION_EDIT_PROFILE = "profile.edit"
private const val ACTION_USERNAME_QR = "profile.qr"

package org.bonchhub.community.feature.announcements.ui

import org.bonchhub.community.core.notifications.PushLinks
import org.bonchhub.community.navigation.AppLink
import org.bonchhub.community.navigation.appLinkOf
import java.net.URI

sealed interface AnnouncementLinkTarget {
    data class InApp(val link: AppLink) : AnnouncementLinkTarget

    data class Web(val url: String) : AnnouncementLinkTarget {
        val host: String get() = runCatching { URI(url).host }.getOrNull()?.removePrefix("www.") ?: url
    }
}

fun announcementLinkTarget(link: String?): AnnouncementLinkTarget? {
    val address = link?.trim()?.takeIf(String::isNotEmpty) ?: return null
    appLinkOf(address)?.let { return AnnouncementLinkTarget.InApp(it) }
    val scheme = runCatching { URI(address).scheme }.getOrNull() ?: return null
    if (scheme.equals(PushLinks.SCHEME, ignoreCase = true)) return null
    return AnnouncementLinkTarget.Web(address)
}

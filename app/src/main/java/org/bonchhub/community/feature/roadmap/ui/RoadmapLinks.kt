package org.bonchhub.community.feature.roadmap.ui

import org.bonchhub.community.navigation.AppLink
import org.bonchhub.community.navigation.appLinkOf

sealed interface RoadmapLinkTarget {
    data class InApp(val link: AppLink) : RoadmapLinkTarget

    data class Web(val url: String) : RoadmapLinkTarget
}

fun roadmapLinkTarget(link: String?): RoadmapLinkTarget? {
    val address = link?.trim()?.takeIf(String::isNotEmpty) ?: return null
    appLinkOf(address)?.let { return RoadmapLinkTarget.InApp(it) }
    return if (address.startsWith(HTTPS, ignoreCase = true) && address.length > HTTPS.length) {
        RoadmapLinkTarget.Web(address)
    } else {
        null
    }
}

private const val HTTPS = "https://"

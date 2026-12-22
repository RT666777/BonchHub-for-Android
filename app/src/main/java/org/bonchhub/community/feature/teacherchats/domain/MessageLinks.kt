package org.bonchhub.community.feature.teacherchats.domain

import org.bonchhub.community.core.ui.webLinkRanges

fun webLinksIn(text: String): List<String> =
    webLinkRanges(text).map { text.substring(it) }.distinct()

sealed interface LinkCopy {
    data class One(val url: String) : LinkCopy
    data class Several(val urls: List<String>) : LinkCopy {
        val joined: String get() = urls.joinToString("\n")
    }
}

fun linkCopyFor(text: String): LinkCopy? {
    val links = webLinksIn(text)
    return when {
        links.isEmpty() -> null
        links.size > 1 -> LinkCopy.Several(links)
        links.single() == text.trim() -> null
        else -> LinkCopy.One(links.single())
    }
}

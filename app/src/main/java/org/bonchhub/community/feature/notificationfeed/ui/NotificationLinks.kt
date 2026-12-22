package org.bonchhub.community.feature.notificationfeed.ui

import org.bonchhub.community.core.notifications.PushLinks
import org.bonchhub.community.feature.messages.ui.MessagesSection
import org.bonchhub.community.feature.messenger.domain.ChatSummary
import org.bonchhub.community.feature.notificationfeed.domain.FeedEvent
import org.bonchhub.community.navigation.AppLink
import org.bonchhub.community.navigation.AppLinkTab
import org.bonchhub.community.navigation.ChatDestination
import org.bonchhub.community.navigation.appLinkOf

fun feedEventLink(event: FeedEvent): AppLink? =
    appLinkOf(event.link) ?: appLinkOf(PushLinks.fallback(event.kind, emptyMap()))

fun feedChatLink(chat: ChatSummary): AppLink = AppLink.InTab(
    tab = AppLinkTab.MESSAGES,
    pages = listOf(ChatDestination(chatId = chat.chatId)),
    messagesSection = MessagesSection.USERS,
)

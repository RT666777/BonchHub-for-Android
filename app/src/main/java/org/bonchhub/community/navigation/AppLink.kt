package org.bonchhub.community.navigation

import org.bonchhub.community.core.notifications.PushLinks
import org.bonchhub.community.feature.menu.ui.MenuEntry
import org.bonchhub.community.feature.messages.ui.MessagesSection
import org.bonchhub.community.feature.username.domain.Username
import java.net.URI
import java.time.LocalDate
import java.time.format.DateTimeParseException

sealed interface AppLink {
    data class InTab(
        val tab: AppLinkTab,
        val pages: List<Any> = emptyList(),
        val messagesSection: MessagesSection? = null,
        val scheduleDate: LocalDate? = null,
    ) : AppLink {
        val requiresAccount: Boolean get() = pages.any(::requiresAccount)

        fun withoutAccountPages(): InTab = copy(pages = pages.takeWhile { !requiresAccount(it) })
    }

    data class User(val username: String) : AppLink
}

enum class AppLinkTab(val graph: Any, val root: Any) {
    SCHEDULE(ScheduleGraph, ScheduleDestination),
    MENU(MenuGraph, MenuDestination),
    MESSAGES(MessagesGraph, MessagesDestination),
    PROFILE(ProfileGraph, ProfileDestination),
    FEED(FeedGraph, FeedDestination),
}

fun resolveAppLink(links: List<String>): AppLink? =
    links.firstNotNullOfOrNull(::appLinkOf) ?: links.firstNotNullOfOrNull(::appLinkTabOf)

fun appLinkOf(link: String?): AppLink? {
    val parts = LinkParts.of(link) ?: return null
    val tail = parts.path.drop(1)

    return when (parts.path.first()) {
        SCHEDULE -> when {
            tail.isEmpty() -> AppLink.InTab(
                AppLinkTab.SCHEDULE,
                scheduleDate = parts.query[PushLinks.KEY_DATE]?.let(::dateOrNull),
            )
            tail == listOf(SCHEDULE_CHANGES) ->
                AppLink.InTab(AppLinkTab.SCHEDULE, listOf(ScheduleChangesDestination))
            else -> null
        }

        MENU -> when {
            tail.isEmpty() -> AppLink.InTab(AppLinkTab.MENU)
            tail.size == 1 -> menuPage(tail[0])?.let { AppLink.InTab(AppLinkTab.MENU, listOf(it)) }
            else -> null
        }

        MESSAGES -> messagesLink(tail)

        PROFILE -> when {
            tail.isEmpty() -> AppLink.InTab(AppLinkTab.PROFILE)
            tail == listOf(LEGACY_UNIVERSITY) ->
                AppLink.InTab(AppLinkTab.MENU, listOf(AutoAttendanceDestination))
            tail.size == 1 -> profilePage(tail[0])?.let { AppLink.InTab(AppLinkTab.PROFILE, listOf(it)) }
            tail == listOf(FRIENDS, FRIEND_REQUESTS) ->
                AppLink.InTab(AppLinkTab.PROFILE, listOf(ProfileFriendsDestination(requests = true)))
            else -> null
        }

        SUGGESTION -> if (tail.isEmpty()) {
            AppLink.InTab(AppLinkTab.PROFILE, listOf(ProfileSuggestionDestination))
        } else {
            null
        }

        USER -> parts.rawPath.drop(1).singleOrNull()
            ?.takeIf { Username.validate(it) == null }
            ?.let(AppLink::User)

        REVIEW -> {
            val teacherId = parts.query[TEACHER_QUERY]?.toIntOrNull()?.takeIf { it > 0 }
            if (tail.size == 1 && tail[0].toLongOrNull() != null && teacherId != null) {
                AppLink.InTab(
                    AppLinkTab.MENU,
                    listOf(TeachersDestination, TeacherDetailDestination(teacherId)),
                )
            } else {
                null
            }
        }

        TASKS -> parts.rawPath.drop(1).singleOrNull()
            ?.takeIf(::isTaskReference)
            ?.let { AppLink.InTab(AppLinkTab.MENU, listOf(TasksDestination, TaskEditorDestination(reference = it))) }

        FEED -> {
            val postId = tail.takeIf { it.size == 2 && it[0] == WALL_POST }?.get(1)?.toLongOrNull()?.takeIf { it > 0 }
            postId?.let {
                AppLink.InTab(
                    AppLinkTab.MENU,
                    listOf(FeedDestination, FeedPostDestination(it, startReply = parts.query["reply"] == "1")),
                )
            }
        }

        WALL -> {
            val postId = tail.takeIf { it.size == 2 && it[0] == WALL_POST }?.get(1)?.toLongOrNull()?.takeIf { it > 0 }
            postId?.let { AppLink.InTab(AppLinkTab.PROFILE, listOf(WallPostDestination(it))) }
        }

        GROUP -> {
            val postId = tail.takeIf { it.size == 2 && it[0] == WALL_POST }?.get(1)?.toLongOrNull()?.takeIf { it > 0 }
            postId?.let { AppLink.InTab(AppLinkTab.MENU, listOf(GroupBoardDestination(postId = it))) }
        }

        else -> null
    }
}

fun appLinkTabOf(link: String?): AppLink? {
    val parts = LinkParts.of(link) ?: return null
    val tab = when (parts.path.first()) {
        SCHEDULE -> AppLinkTab.SCHEDULE
        MENU -> AppLinkTab.MENU
        MESSAGES -> AppLinkTab.MESSAGES
        PROFILE -> AppLinkTab.PROFILE
        else -> return null
    }
    return AppLink.InTab(tab)
}

internal fun requiresAccount(page: Any): Boolean =
    MenuEntry.entries.any { it.requiresAccount && it.route == page } ||
        page is ChatDestination ||
        page is TeacherThreadDestination ||
        page is GroupFilesDestination ||
        page == ProfileUsernameDestination ||
        page is ProfileFriendsDestination ||
        page == ProfileNotificationsDestination ||
        page == ProfilePrivacyDestination ||
        page == ProfileAcademicInfoDestination ||
        page == ProfileMySuggestionsDestination ||
        page is TaskEditorDestination ||
        page == NotificationFeedDestination ||
        page is GroupBoardDestination ||
        page is GroupComposerDestination ||
        page == GroupAssistantsDestination ||
        page is FeedComposerDestination ||
        page == FeedMutedAuthorsDestination ||
        page == DatingWizardDestination ||
        page == DatingEditorDestination ||
        page == DatingSettingsDestination ||
        page == DatingBlockedDestination ||
        page == DatingSentLikesDestination ||
        page is DatingLikeDestination ||
        page is DatingProfileDestination

private fun dateOrNull(value: String): LocalDate? =
    try {
        LocalDate.parse(value)
    } catch (_: DateTimeParseException) {
        null
    }

private fun menuPage(slug: String): Any? = when (slug) {
    "feed" -> FeedDestination
    "dating" -> DatingDestination.takeIf { MenuEntry.DATING.isAvailable }
    "tasks" -> TasksDestination
    "notifications" -> NotificationFeedDestination
    "group" -> GroupBoardDestination()
    "diary" -> DiaryDestination
    "attestation" -> AttestationDestination
    "electives" -> ElectivesDestination
    "teacher-survey" -> TeacherSurveyDestination
    "certificates" -> CertificatesDestination
    "wifi" -> ServiceAccessDestination
    "zachetka" -> RecordBookDestination
    "study-plan" -> StudyPlanDestination
    "semester-progress" -> SemesterProgressDestination
    "auto-attendance" -> AutoAttendanceDestination
    "teachers" -> TeachersDestination
    "users" -> PublicUsersDestination
    "navigator" -> NavigatorDestination()
    else -> null
}

private fun profilePage(slug: String): Any? = when (slug) {
    "username" -> ProfileUsernameDestination
    FRIENDS -> ProfileFriendsDestination()
    "notifications" -> ProfileNotificationsDestination
    "calendar" -> ProfileCalendarDestination
    "privacy" -> ProfilePrivacyDestination
    "academic-info" -> ProfileAcademicInfoDestination
    "app" -> ProfileAppDestination
    "my-suggestions" -> ProfileMySuggestionsDestination
    "roadmap" -> ProfileRoadmapDestination
    else -> null
}

private fun messagesLink(tail: List<String>): AppLink? = when {
    tail.isEmpty() -> AppLink.InTab(AppLinkTab.MESSAGES)
    tail == listOf("users") -> AppLink.InTab(AppLinkTab.MESSAGES, messagesSection = MessagesSection.USERS)
    tail == listOf("teachers") ->
        AppLink.InTab(AppLinkTab.MESSAGES, messagesSection = MessagesSection.TEACHERS)
    tail == listOf("files") -> AppLink.InTab(
        AppLinkTab.MESSAGES,
        pages = listOf(GroupFilesDestination()),
        messagesSection = MessagesSection.TEACHERS,
    )
    tail.size == 2 && tail[0] == "chat" -> tail[1].toLongOrNull()?.takeIf { it > 0 }?.let { chatId ->
        AppLink.InTab(
            AppLinkTab.MESSAGES,
            pages = listOf(ChatDestination(chatId = chatId)),
            messagesSection = MessagesSection.USERS,
        )
    }
    else -> null
}

fun followedAppLinkOf(address: String?, scheme: String): String? {
    val trimmed = address?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
    val allowedHost = TASKS.equals(uri.authority, ignoreCase = true) || FEED.equals(uri.authority, ignoreCase = true)
    if (!scheme.equals(uri.scheme, ignoreCase = true) || !allowedHost) return null
    val link = PushLinks.SCHEME + trimmed.substring(uri.scheme.length)
    return link.takeIf { appLinkOf(it) != null }
}

fun calendarEventLinkOf(address: String?): String? {
    val link = address?.trim() ?: return null
    val target = appLinkOf(link) as? AppLink.InTab ?: return null
    return link.takeIf { target.tab == AppLinkTab.SCHEDULE && target.pages.isEmpty() && target.scheduleDate != null }
}

private class LinkParts(val path: List<String>, val rawPath: List<String>, val query: Map<String, String>) {
    companion object {
        fun of(link: String?): LinkParts? {
            val address = link?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val uri = runCatching { URI(address) }.getOrNull() ?: return null
            if (!PushLinks.SCHEME.equals(uri.scheme, ignoreCase = true)) return null
            val raw = listOfNotNull(uri.authority) +
                uri.path.orEmpty().split('/').filter(String::isNotEmpty)
            if (raw.isEmpty()) return null
            val query = uri.query.orEmpty().split('&').mapNotNull { pair ->
                val name = pair.substringBefore('=')
                val value = pair.substringAfter('=', missingDelimiterValue = "")
                if (name.isEmpty() || value.isEmpty()) null else name to value
            }.toMap()
            return LinkParts(raw.map(String::lowercase), raw, query)
        }
    }
}

private const val SCHEDULE = "schedule"
private const val SCHEDULE_CHANGES = "changes"
private const val MENU = "menu"
private const val MESSAGES = "messages"
private const val PROFILE = "profile"
private const val SUGGESTION = "suggestion"
private const val USER = "user"
private const val REVIEW = "review"
private const val WALL = "wall"
private const val FEED = "feed"
private const val TASKS = "tasks"
private const val GROUP = "group"

private fun isTaskReference(value: String): Boolean =
    value.length in 1..64 && value.all { it.isLetterOrDigit() && it.code < 128 || it == '-' }
private const val WALL_POST = "post"
private const val TEACHER_QUERY = "teacher"
private const val LEGACY_UNIVERSITY = "university"
private const val FRIENDS = "friends"
private const val FRIEND_REQUESTS = "requests"

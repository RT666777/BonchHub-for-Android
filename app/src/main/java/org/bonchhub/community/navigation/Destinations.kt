package org.bonchhub.community.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Person
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import kotlinx.serialization.Serializable

@Serializable
data object ScheduleGraph

@Serializable
data object ScheduleDestination

@Serializable
data object ScheduleChangesDestination

@Serializable
data object MenuGraph

@Serializable
data object MenuDestination

@Serializable
data object MessagesGraph

@Serializable
data object MessagesDestination

@Serializable
data class ChatDestination(val chatId: Long = 0L, val peerUserId: String = "")

@Serializable
data object NewChatDestination

@Serializable
data object GroupCreateDestination

@Serializable
data class GroupInfoDestination(val chatId: Long)

@Serializable
data class GroupEditDestination(val chatId: Long)

@Serializable
data class GroupAddMembersDestination(val chatId: Long)

@Serializable
data class TeacherThreadDestination(val threadId: String)

@Serializable
data class TeacherComposeDestination(val recipientId: String = "")

@Serializable
data class GroupFilesDestination(val senderName: String = "")

@Serializable
data object ProfileGraph

@Serializable
data object ProfileDestination

@Serializable
data object ProfileEditDestination

@Serializable
data object ProfileUsernameDestination

@Serializable
data class ProfileFriendsDestination(val requests: Boolean = false)

@Serializable
data class CardStickersDestination(val addAwardId: Int = 0)

@Serializable
data object ProfileNotificationsDestination

@Serializable
data object ProfileCalendarDestination

@Serializable
data object ProfilePrivacyDestination

@Serializable
data object ProfileAcademicInfoDestination

@Serializable
data object ProfileAppDestination

@Serializable
data object ProfileSuggestionDestination

@Serializable
data object ProfileMySuggestionsDestination

@Serializable
data object ProfileRoadmapDestination

@Serializable
data class ProfileSuggestionDetailDestination(val suggestionId: Int)

@Serializable
data object ProfileTermsDestination

@Serializable
data object ProfileAboutDestination

@Serializable
data object ProfileSessionsDestination

@Serializable
data object ProfileDeleteAccountDestination

@Serializable
data object SignInDestination

@Serializable
data object DiaryDestination

@Serializable
data class DiarySubjectDestination(val subject: String)

@Serializable
data object LeaderboardDestination

@Serializable
data object AttestationDestination

@Serializable
data object ElectivesDestination

@Serializable
data object TeacherSurveyDestination

@Serializable
data object CertificatesDestination

@Serializable
data object ServiceAccessDestination

@Serializable
data object LibraryDestination

@Serializable
data object RecordBookDestination

@Serializable
data object StudyPlanDestination

@Serializable
data object SemesterProgressDestination

@Serializable
data class SubjectCourseDestination(val subjectKey: String)

@Serializable
data object TasksDestination

@Serializable
data class SearchSectionDestination(val query: String, val section: String, val title: String)

@Serializable
data object NotificationFeedDestination

@Serializable
data class TaskEditorDestination(val reference: String = "", val lessonId: String = "")

@Serializable
data class GroupBoardDestination(val postId: Long = 0)

@Serializable
data class GroupComposerDestination(
    val kind: String = "",
    val postId: Long = 0,
    val resolve: Boolean = false,
    val lessonId: String = "",
    val sourceTask: String = "",
)

@Serializable
data object GroupAssistantsDestination

@Serializable
data object DatingDestination

@Serializable
data object DatingWizardDestination

@Serializable
data object DatingEditorDestination

@Serializable
data object DatingSettingsDestination

@Serializable
data object DatingBlockedDestination

@Serializable
data object DatingSentLikesDestination

@Serializable
data class DatingLikeDestination(val likeId: String)

@Serializable
data class DatingProfileDestination(val userId: String)

@Serializable
data object AutoAttendanceDestination

@Serializable
data object TeachersDestination

@Serializable
data class TeacherDetailDestination(val teacherId: Int)

@Serializable
data object PublicUsersDestination

@Serializable
data class PublicProfileDestination(val userId: String = "", val username: String = "")

@Serializable
data class WallPostDestination(val postId: Long)

@Serializable
data object AppStatusDestination

@Serializable
data object FeedGraph

@Serializable
data object FeedDestination

@Serializable
data class FeedPostDestination(val postId: Long, val startReply: Boolean = false)

@Serializable
data class FeedComposerDestination(val postId: Long = 0L)

@Serializable
data object FeedMutedAuthorsDestination

@Serializable
data class NavigatorDestination(val placeId: String = "")

enum class TopLevelDestination(
    val route: Any,
    val startRoute: Any,
    @param:StringRes val labelRes: Int,
) {
    MENU(
        route = MenuGraph,
        startRoute = MenuDestination,
        labelRes = R.string.nav_menu,
    ),
    MESSAGES(
        route = MessagesGraph,
        startRoute = MessagesDestination,
        labelRes = R.string.nav_messages,
    ),
    SCHEDULE(
        route = ScheduleGraph,
        startRoute = ScheduleDestination,
        labelRes = R.string.nav_schedule,
    ),
    PROFILE(
        route = ProfileGraph,
        startRoute = ProfileDestination,
        labelRes = R.string.nav_profile,
    ),
    FEED(
        route = FeedGraph,
        startRoute = FeedDestination,
        labelRes = R.string.feed_title,
    ),
}

val TopLevelDestination.icon: ImageVector
    @Composable get() = when (this) {
        TopLevelDestination.MENU -> Icons.AutoMirrored.Outlined.List
        TopLevelDestination.MESSAGES -> Icons.Outlined.Email
        TopLevelDestination.SCHEDULE -> Icons.Outlined.DateRange
        TopLevelDestination.PROFILE -> Icons.Outlined.Person
        TopLevelDestination.FEED -> BonchIcons.Newspaper
    }

val TopLevelDestination.selectedIcon: ImageVector
    @Composable get() = when (this) {
        TopLevelDestination.MENU -> Icons.AutoMirrored.Filled.List
        TopLevelDestination.MESSAGES -> Icons.Filled.Email
        TopLevelDestination.SCHEDULE -> Icons.Filled.DateRange
        TopLevelDestination.PROFILE -> Icons.Filled.Person
        TopLevelDestination.FEED -> BonchIcons.NewspaperFilled
    }

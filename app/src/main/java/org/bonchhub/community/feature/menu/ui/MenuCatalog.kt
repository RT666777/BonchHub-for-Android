package org.bonchhub.community.feature.menu.ui

import androidx.annotation.StringRes
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.R
import org.bonchhub.community.feature.cabinet.domain.LIBRARY_URL
import org.bonchhub.community.navigation.AppStatusDestination
import org.bonchhub.community.navigation.AttestationDestination
import org.bonchhub.community.navigation.AutoAttendanceDestination
import org.bonchhub.community.navigation.CertificatesDestination
import org.bonchhub.community.navigation.DatingDestination
import org.bonchhub.community.navigation.DiaryDestination
import org.bonchhub.community.navigation.ElectivesDestination
import org.bonchhub.community.navigation.FeedDestination
import org.bonchhub.community.navigation.GroupBoardDestination
import org.bonchhub.community.navigation.LibraryDestination
import org.bonchhub.community.navigation.NavigatorDestination
import org.bonchhub.community.navigation.PublicUsersDestination
import org.bonchhub.community.navigation.RecordBookDestination
import org.bonchhub.community.navigation.SemesterProgressDestination
import org.bonchhub.community.navigation.ServiceAccessDestination
import org.bonchhub.community.navigation.StudyPlanDestination
import org.bonchhub.community.navigation.TasksDestination
import org.bonchhub.community.navigation.TeacherSurveyDestination
import org.bonchhub.community.navigation.TeachersDestination

enum class MenuSection(
    @param:StringRes val titleRes: Int,
    val entries: List<MenuEntry>,
    @param:StringRes val lockedFooterRes: Int? = null,
) {
    STUDY(
        titleRes = R.string.menu_section_study,
        entries = listOf(
            MenuEntry.TASKS,
            MenuEntry.GROUP_BOARD,
            MenuEntry.DIARY,
            MenuEntry.ATTESTATION,
            MenuEntry.RECORD_BOOK,
            MenuEntry.STUDY_PLAN,
            MenuEntry.SEMESTER_PROGRESS,
        ),
        lockedFooterRes = R.string.menu_section_locked_footer,
    ),
    UNIVERSITY(
        titleRes = R.string.menu_section_university,
        entries = listOf(
            MenuEntry.NAVIGATOR,
            MenuEntry.AUTO_ATTENDANCE,
            MenuEntry.TEACHERS,
        ),
    ),
    CABINET(
        titleRes = R.string.menu_section_cabinet,
        entries = listOf(
            MenuEntry.ELECTIVES,
            MenuEntry.TEACHER_SURVEY,
            MenuEntry.CERTIFICATES,
            MenuEntry.SERVICE_ACCESS,
            MenuEntry.LIBRARY,
        ),
    ),
    COMMUNITY(
        titleRes = R.string.menu_section_community,
        entries = listOf(
            MenuEntry.FEED,
            MenuEntry.DATING,
            MenuEntry.PUBLIC_USERS,
            MenuEntry.APP_STATUS,
        ).filter { it.isAvailable },
    ),
}

enum class MenuEntry(
    val route: Any,
    @param:StringRes val titleRes: Int,
    @param:StringRes val subtitleRes: Int,
    val requiresAccount: Boolean = false,
    val isComingSoon: Boolean = false,
    val url: String? = null,
) {
    FEED(
        route = FeedDestination,
        titleRes = R.string.menu_feed,
        subtitleRes = R.string.menu_feed_subtitle,
    ),
    DATING(
        route = DatingDestination,
        titleRes = R.string.menu_dating,
        subtitleRes = R.string.menu_dating_subtitle,
        requiresAccount = true,
    ),
    TASKS(
        route = TasksDestination,
        titleRes = R.string.menu_tasks,
        subtitleRes = R.string.menu_tasks_subtitle,
        requiresAccount = true,
    ),
    GROUP_BOARD(
        route = GroupBoardDestination(),
        titleRes = R.string.menu_group_board,
        subtitleRes = R.string.menu_group_board_subtitle,
        requiresAccount = true,
    ),
    DIARY(
        route = DiaryDestination,
        titleRes = R.string.menu_diary,
        subtitleRes = R.string.menu_diary_subtitle,
        requiresAccount = true,
    ),
    ATTESTATION(
        route = AttestationDestination,
        titleRes = R.string.menu_attestation,
        subtitleRes = R.string.menu_attestation_subtitle,
        requiresAccount = true,
    ),
    RECORD_BOOK(
        route = RecordBookDestination,
        titleRes = R.string.menu_record_book,
        subtitleRes = R.string.menu_record_book_subtitle,
        requiresAccount = true,
    ),
    STUDY_PLAN(
        route = StudyPlanDestination,
        titleRes = R.string.menu_study_plan,
        subtitleRes = R.string.menu_study_plan_subtitle,
        requiresAccount = true,
    ),

    SEMESTER_PROGRESS(
        route = SemesterProgressDestination,
        titleRes = R.string.semester_progress_title,
        subtitleRes = R.string.menu_semester_progress_subtitle,
    ),
    TEACHERS(
        route = TeachersDestination,
        titleRes = R.string.menu_teachers,
        subtitleRes = R.string.menu_teachers_subtitle,
    ),
    PUBLIC_USERS(
        route = PublicUsersDestination,
        titleRes = R.string.menu_public_users,
        subtitleRes = R.string.menu_public_users_subtitle,
        requiresAccount = true,
    ),
    NAVIGATOR(
        route = NavigatorDestination(),
        titleRes = R.string.menu_navigator,
        subtitleRes = R.string.menu_navigator_subtitle,
    ),

    AUTO_ATTENDANCE(
        route = AutoAttendanceDestination,
        titleRes = R.string.auto_attendance_title,
        subtitleRes = R.string.menu_auto_attendance_subtitle,
        requiresAccount = true,
    ),
    ELECTIVES(
        route = ElectivesDestination,
        titleRes = R.string.menu_electives,
        subtitleRes = R.string.menu_electives_subtitle,
        requiresAccount = true,
    ),
    TEACHER_SURVEY(
        route = TeacherSurveyDestination,
        titleRes = R.string.menu_teacher_survey,
        subtitleRes = R.string.menu_teacher_survey_subtitle,
        requiresAccount = true,
    ),
    CERTIFICATES(
        route = CertificatesDestination,
        titleRes = R.string.menu_certificates,
        subtitleRes = R.string.menu_certificates_subtitle,
        requiresAccount = true,
    ),
    SERVICE_ACCESS(
        route = ServiceAccessDestination,
        titleRes = R.string.menu_service_access,
        subtitleRes = R.string.menu_service_access_subtitle,
        requiresAccount = true,
    ),
    LIBRARY(
        route = LibraryDestination,
        titleRes = R.string.menu_library,
        subtitleRes = R.string.menu_library_subtitle,
        url = LIBRARY_URL,
    ),
    APP_STATUS(
        route = AppStatusDestination,
        titleRes = R.string.menu_app_status,
        subtitleRes = R.string.menu_app_status_subtitle,
    ),
    ;

    val isAvailable: Boolean
        get() = this != DATING || BuildConfig.DATING_ENABLED
}

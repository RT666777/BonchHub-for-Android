# Screen map

Open any route with `bash Scripts/demo.sh ROUTE`. Paths are relative to the repository root.

## Tabs

| Screen | Route | Start here | Demo data |
|---|---|---|---|
| Schedule | `schedule` | [ScheduleScreen](../app/src/main/java/org/bonchhub/community/feature/schedule/ui/ScheduleScreen.kt), [LessonCard](../app/src/main/java/org/bonchhub/community/feature/schedule/ui/components/LessonCard.kt) | [MockScheduleRemoteDataSource](../app/src/main/java/org/bonchhub/community/feature/schedule/data/remote/MockScheduleRemoteDataSource.kt) |
| Schedule changes | `schedule/changes` | [ScheduleChangesScreen](../app/src/main/java/org/bonchhub/community/feature/schedule/ui/ScheduleChangesScreen.kt) | [MockScheduleChangesRemoteDataSource](../app/src/main/java/org/bonchhub/community/feature/schedule/data/remote/MockScheduleChangesRemoteDataSource.kt) |
| Class details | From a class in the schedule | [LessonDetailSheet](../app/src/main/java/org/bonchhub/community/feature/lesson/ui/LessonDetailSheet.kt) | [LessonRemoteDataSource](../app/src/main/java/org/bonchhub/community/feature/lesson/data/LessonRemoteDataSource.kt) |
| Chats | `messages/users` | [MessagesScreen](../app/src/main/java/org/bonchhub/community/feature/messages/ui/MessagesScreen.kt), [messenger](../app/src/main/java/org/bonchhub/community/feature/messenger) | [MockMessengerBackend](../app/src/main/java/org/bonchhub/community/feature/messenger/data/mock/MockMessengerBackend.kt) |
| Teacher chats | `messages/teachers` | [TeacherThreadScreen](../app/src/main/java/org/bonchhub/community/feature/teacherchats/ui/TeacherThreadScreen.kt) | [TeacherChatsDataModule](../app/src/main/java/org/bonchhub/community/feature/teacherchats/data/TeacherChatsDataModule.kt) |
| Group files | `messages/files` | [GroupFilesScreen](../app/src/main/java/org/bonchhub/community/feature/teacherchats/ui/GroupFilesScreen.kt) | [TeacherChatsDataModule](../app/src/main/java/org/bonchhub/community/feature/teacherchats/data/TeacherChatsDataModule.kt) |
| Menu | `menu` | [MenuScreen](../app/src/main/java/org/bonchhub/community/feature/menu/ui/MenuScreen.kt) | Per section |
| Profile | `profile` | [ProfileScreen](../app/src/main/java/org/bonchhub/community/feature/profile/ui/ProfileScreen.kt) | [AccountRemoteDataSource](../app/src/main/java/org/bonchhub/community/core/account/AccountRemoteDataSource.kt) |

## Study

| Screen | Route | Start here | Demo data |
|---|---|---|---|
| Tasks | `menu/tasks` | [TasksScreen](../app/src/main/java/org/bonchhub/community/feature/tasks/ui/TasksScreen.kt) | [MockTasksRemoteDataSource](../app/src/main/java/org/bonchhub/community/feature/tasks/data/MockTasksRemoteDataSource.kt) |
| Group board | `menu/group` | [GroupBoardScreen](../app/src/main/java/org/bonchhub/community/feature/groupboard/ui/GroupBoardScreen.kt) | [MockGroupBoardRemoteDataSource](../app/src/main/java/org/bonchhub/community/feature/groupboard/data/MockGroupBoardRemoteDataSource.kt) |
| Diary | `menu/diary` | [DiaryScreen](../app/src/main/java/org/bonchhub/community/feature/diary/ui/DiaryScreen.kt) | [DiaryData](../app/src/main/java/org/bonchhub/community/feature/diary/data/DiaryData.kt) |
| Attestation | `menu/attestation` | [AttestationScreen](../app/src/main/java/org/bonchhub/community/feature/attestation/ui/AttestationScreen.kt) | [AttestationData](../app/src/main/java/org/bonchhub/community/feature/attestation/data/AttestationData.kt) |
| Grade book | `menu/zachetka` | [RecordBookScreen](../app/src/main/java/org/bonchhub/community/feature/recordbook/ui/RecordBookScreen.kt) | [RecordBookData](../app/src/main/java/org/bonchhub/community/feature/recordbook/data/RecordBookData.kt) |
| Study plan | `menu/study-plan` | [StudyPlanScreen](../app/src/main/java/org/bonchhub/community/feature/studyplan/ui/StudyPlanScreen.kt) | [StudyPlanData](../app/src/main/java/org/bonchhub/community/feature/studyplan/data/StudyPlanData.kt) |
| Semester progress | `menu/semester-progress` | [SemesterProgressScreen](../app/src/main/java/org/bonchhub/community/feature/semester/ui/SemesterProgressScreen.kt) | [SemesterProgressData](../app/src/main/java/org/bonchhub/community/feature/semester/data/SemesterProgressData.kt) |

## University

| Screen | Route | Start here | Demo data |
|---|---|---|---|
| Navigator | `menu/navigator` | [NavigatorScreen](../app/src/main/java/org/bonchhub/community/feature/navigator/ui/NavigatorScreen.kt) | Bundled plans in [assets/navigator](../app/src/main/assets/navigator) |
| Auto attendance | `menu/auto-attendance` | [AutoAttendanceScreen](../app/src/main/java/org/bonchhub/community/feature/university/ui/AutoAttendanceScreen.kt) | [UniversityData](../app/src/main/java/org/bonchhub/community/feature/university/data/UniversityData.kt) |
| Teachers | `menu/teachers` | [TeachersScreen](../app/src/main/java/org/bonchhub/community/feature/teachers/ui/TeachersScreen.kt) | [TeachersData](../app/src/main/java/org/bonchhub/community/feature/teachers/data/TeachersData.kt) |

## Cabinet

The server reads these sections from the university cabinet, and the phone does it when the server cannot, see [Cabinet.md](Modules/Cabinet.md). The library entry opens the university website.

| Screen | Route | Start here | Demo data |
|---|---|---|---|
| Electives | `menu/electives` | [ElectivesScreen](../app/src/main/java/org/bonchhub/community/feature/cabinet/ui/ElectivesScreen.kt) | [MockCabinetServicesRemoteDataSource](../app/src/main/java/org/bonchhub/community/feature/cabinet/data/MockCabinetServicesRemoteDataSource.kt) |
| Teacher survey | `menu/teacher-survey` | [TeacherSurveyScreen](../app/src/main/java/org/bonchhub/community/feature/cabinet/ui/TeacherSurveyScreen.kt) | [MockCabinetServicesRemoteDataSource](../app/src/main/java/org/bonchhub/community/feature/cabinet/data/MockCabinetServicesRemoteDataSource.kt) |
| Certificates | `menu/certificates` | [CertificatesScreen](../app/src/main/java/org/bonchhub/community/feature/cabinet/ui/CertificatesScreen.kt) | [MockCabinetServicesRemoteDataSource](../app/src/main/java/org/bonchhub/community/feature/cabinet/data/MockCabinetServicesRemoteDataSource.kt) |
| Wi-Fi and LMS | `menu/wifi` | [ServiceAccessScreen](../app/src/main/java/org/bonchhub/community/feature/cabinet/ui/ServiceAccessScreen.kt) | [MockCabinetServicesRemoteDataSource](../app/src/main/java/org/bonchhub/community/feature/cabinet/data/MockCabinetServicesRemoteDataSource.kt) |

## People

| Screen | Route | Start here | Demo data |
|---|---|---|---|
| Feed | `menu/feed` | [FeedScreen](../app/src/main/java/org/bonchhub/community/feature/feed/ui/FeedScreen.kt) | [MockFeedRemoteDataSource](../app/src/main/java/org/bonchhub/community/feature/feed/data/MockFeedRemoteDataSource.kt) |
| Dating | `menu/dating` | [DatingScreen](../app/src/main/java/org/bonchhub/community/feature/dating/ui/DatingScreen.kt) | [MockDatingRemoteDataSource](../app/src/main/java/org/bonchhub/community/feature/dating/data/MockDatingRemoteDataSource.kt) |
| Users | `menu/users` | [PublicUsersScreen](../app/src/main/java/org/bonchhub/community/feature/users/ui/PublicUsersScreen.kt) | [PublicUsersData](../app/src/main/java/org/bonchhub/community/feature/users/data/PublicUsersData.kt) |
| Friends | `profile/friends` | [FriendsScreen](../app/src/main/java/org/bonchhub/community/feature/social/ui/FriendsScreen.kt) | [MockSocialGraph](../app/src/main/java/org/bonchhub/community/feature/social/data/MockSocialGraph.kt) |
| Profile wall | `profile` | [wall](../app/src/main/java/org/bonchhub/community/feature/wall) | [MockWallRemoteDataSource](../app/src/main/java/org/bonchhub/community/feature/wall/data/MockWallRemoteDataSource.kt) |
| Statistics | From the menu | [AppStatusScreen](../app/src/main/java/org/bonchhub/community/feature/appstatus/ui/AppStatusScreen.kt) | [AppStatusData](../app/src/main/java/org/bonchhub/community/feature/appstatus/data/AppStatusData.kt) |

## Settings

| Screen | Route | Start here | Demo data |
|---|---|---|---|
| App | `profile/app` | [AppSettingsScreen](../app/src/main/java/org/bonchhub/community/feature/settings/ui/AppSettingsScreen.kt) | Not needed |
| Notifications | `profile/notifications` | [NotificationsScreen](../app/src/main/java/org/bonchhub/community/feature/notifications/ui/NotificationsScreen.kt) | [NotificationPreferencesRepository](../app/src/main/java/org/bonchhub/community/core/notifications/NotificationPreferencesRepository.kt) |
| Privacy | `profile/privacy` | [PrivacyScreen](../app/src/main/java/org/bonchhub/community/feature/privacy/ui/PrivacyScreen.kt) | [PrivacyData](../app/src/main/java/org/bonchhub/community/feature/privacy/data/PrivacyData.kt) |
| Classes in the calendar | `profile/calendar` | [CalendarSyncScreen](../app/src/main/java/org/bonchhub/community/feature/calendarsync/ui/CalendarSyncScreen.kt) | [SemesterScheduleData](../app/src/main/java/org/bonchhub/community/feature/calendarsync/data/SemesterScheduleData.kt) |
| Roadmap | `profile/roadmap` | [RoadmapScreen](../app/src/main/java/org/bonchhub/community/feature/roadmap/ui/RoadmapScreen.kt) | [RoadmapData](../app/src/main/java/org/bonchhub/community/feature/roadmap/data/RoadmapData.kt) |

## Shared parts

| Part | Where |
|---|---|
| Links and routes | [AppLink](../app/src/main/java/org/bonchhub/community/navigation/AppLink.kt) |
| Search | [catalog.json](../app/src/main/assets/search/catalog.json), [spotlight](../app/src/main/java/org/bonchhub/community/feature/spotlight) |
| Notification list | [NotificationFeedScreen](../app/src/main/java/org/bonchhub/community/feature/notificationfeed/ui/NotificationFeedScreen.kt), route `menu/notifications` |
| Student card | [cardmetal](../app/src/main/java/org/bonchhub/community/feature/cardmetal), [cardstickers](../app/src/main/java/org/bonchhub/community/feature/cardstickers) |
| Awards | [awards](../app/src/main/java/org/bonchhub/community/feature/awards) |
| Rate limit messages | [core/ratelimit](../app/src/main/java/org/bonchhub/community/core/ratelimit) |
| Widgets | [widgets](../app/src/main/java/org/bonchhub/community/feature/widgets) |
| First launch | [onboarding](../app/src/main/java/org/bonchhub/community/feature/onboarding) |

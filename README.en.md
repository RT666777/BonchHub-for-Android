<picture>
  <source media="(prefers-color-scheme: dark)" srcset="Documentation/Assets/cover-dark.svg">
  <img alt="Bonch Hub. A day of classes: the past one is marked, the current one counts down" src="Documentation/Assets/cover-light.svg" width="100%">
</picture>

<p align="center">
  <a href="https://github.com/RT666777/BonchHub-for-Android/actions/workflows/build.yml"><img alt="Build" src="https://github.com/RT666777/BonchHub-for-Android/actions/workflows/build.yml/badge.svg"></a>
  <img alt="Android 10+" src="https://img.shields.io/badge/Android-10%2B-34A853">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF">
  <a href="LICENSE"><img alt="Apache 2.0" src="https://img.shields.io/badge/code-Apache%202.0-FF9500"></a>
</p>
<p align="center"><a href="README.md">Русский</a> · <b>English</b></p>

# Bonch Hub for Android

An app for students of SPbGUT, a university in Saint Petersburg. It shows the timetable, grades and messages from the university account. It also has campus maps, student chats, a feed and tasks. The interface is in Russian.

This is the source code of the Android app and its widgets. The server is not included, so the default build runs on made-up data. The iPhone version is in [BonchHub-iOS](https://github.com/RT666777/BonchHub-iOS).

<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="Documentation/Assets/screens/schedule-dark.webp"><img alt="Schedule" src="Documentation/Assets/screens/schedule-light.webp" width="32%"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="Documentation/Assets/screens/navigator-dark.webp"><img alt="Navigator" src="Documentation/Assets/screens/navigator-light.webp" width="32%"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="Documentation/Assets/screens/users-dark.webp"><img alt="Messages" src="Documentation/Assets/screens/users-light.webp" width="32%"></picture>
</p>
<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="Documentation/Assets/screens/tasks-dark.webp"><img alt="Tasks" src="Documentation/Assets/screens/tasks-light.webp" width="32%"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="Documentation/Assets/screens/diary-dark.webp"><img alt="Diary" src="Documentation/Assets/screens/diary-light.webp" width="32%"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="Documentation/Assets/screens/feed-dark.webp"><img alt="Feed" src="Documentation/Assets/screens/feed-light.webp" width="32%"></picture>
</p>

<details>
<summary>Four more screens</summary>

<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="Documentation/Assets/screens/profile-dark.webp"><img alt="Profile" src="Documentation/Assets/screens/profile-light.webp" width="32%"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="Documentation/Assets/screens/group-dark.webp"><img alt="Group" src="Documentation/Assets/screens/group-light.webp" width="32%"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="Documentation/Assets/screens/teachers-dark.webp"><img alt="Teachers" src="Documentation/Assets/screens/teachers-light.webp" width="32%"></picture>
</p>
<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="Documentation/Assets/screens/semester-progress-dark.webp"><img alt="Semester progress" src="Documentation/Assets/screens/semester-progress-light.webp" width="32%"></picture>
</p>

</details>

## Sections of the app

**Tabs**

| Section | Contents |
|---|---|
| Menu | The sections in the table below |
| Messages | Private and group chats, messages with teachers, group files |
| Schedule | Group timetable, changes to it, comparison with other groups, room photos, attendance |
| Profile | Student card, wall, friends, awards, settings |

**Menu**

| Section | Contents |
|---|---|
| Tasks | A personal to-do list, a task can be linked to a class |
| Group | Announcements and homework |
| Diary | Grades, absences and the average grade |
| Attestation, Grade book, Study plan | Data from the university account |
| Semester progress | How many classes of each subject have passed and how many remain |
| Navigator | Floor plans, room search and a route to the room |
| Auto attendance | Automatic mark when a class starts |
| Teachers | Schedules and reviews |
| Feed | Posts by students and communities |
| Dating | Student profiles |
| Users, Statistics | The list of users and app figures |

**Widgets:** next class and the timetable of the day.

## Run it with an AI agent

Use an agent that can run commands on your computer, such as Claude Code. Copy a prompt and send it.

**Run in the emulator**

```text
Clone https://github.com/RT666777/BonchHub-for-Android, read AGENTS.md and run the app in the emulator. If something is missing on this computer, tell me what to install.
```

**Install on your phone**

```text
Clone https://github.com/RT666777/BonchHub-for-Android, read AGENTS.md and install the app with demo data on my phone. It is connected by cable. Tell me what to tap.
```

**Change something**

```text
Clone https://github.com/RT666777/BonchHub-for-Android, read AGENTS.md and do this: <describe the change>. Check it in the emulator and show me screenshots before and after.
```

**Send a change to the project**

```text
Check my changes against AGENTS.md and CONTRIBUTING.md, fork https://github.com/RT666777/BonchHub-for-Android and open a pull request. Show me what it will contain before you send it.
```

## Run it by hand

You need a computer with macOS or Linux and [Android Studio](https://developer.android.com/studio), plus an emulator or a phone with Android 10 or newer. After cloning, one command checks all of that, builds the app and opens it:

```bash
bash Scripts/setup.sh
```

The same in Android Studio, including on Windows:

1. Open the project folder and wait for the Gradle sync.
2. Choose the **app** configuration and an emulator or a phone.
3. Press **Run**.

There is no need to sign in: the app opens as a made-up student.

This script builds the app, opens a given screen and saves a screenshot:

```bash
bash Scripts/demo.sh menu/navigator
```

The [screen map](Documentation/Features.md) lists the other routes.

## Code

The app uses Kotlin and Jetpack Compose. Minimum version: Android 10.

Shared parts are in [core](app/src/main/java/org/bonchhub/community/core), sections of the app are in [feature](app/src/main/java/org/bonchhub/community/feature).

| Folder | Contents |
|---|---|
| [navigation](app/src/main/java/org/bonchhub/community/navigation) | Tabs, transitions and links to screens |
| [schedule](app/src/main/java/org/bonchhub/community/feature/schedule), [lesson](app/src/main/java/org/bonchhub/community/feature/lesson), [comparison](app/src/main/java/org/bonchhub/community/feature/comparison) | Timetable, class details, timetable comparison |
| [messenger](app/src/main/java/org/bonchhub/community/feature/messenger), [messages](app/src/main/java/org/bonchhub/community/feature/messages), [teacherchats](app/src/main/java/org/bonchhub/community/feature/teacherchats) | Chats, the Messages tab, messages with teachers and group files ([notes](Documentation/Modules/Messenger.md)) |
| [navigator](app/src/main/java/org/bonchhub/community/feature/navigator) | Campus map and routes ([notes](Documentation/Modules/Navigator.md)) |
| [menu](app/src/main/java/org/bonchhub/community/feature/menu), [search](app/src/main/java/org/bonchhub/community/feature/search), [spotlight](app/src/main/java/org/bonchhub/community/feature/spotlight) | Menu and in-app search |
| [tasks](app/src/main/java/org/bonchhub/community/feature/tasks), [groupboard](app/src/main/java/org/bonchhub/community/feature/groupboard), [announcements](app/src/main/java/org/bonchhub/community/feature/announcements) | Tasks, the Group section, announcements |
| [diary](app/src/main/java/org/bonchhub/community/feature/diary), [attestation](app/src/main/java/org/bonchhub/community/feature/attestation), [recordbook](app/src/main/java/org/bonchhub/community/feature/recordbook), [studyplan](app/src/main/java/org/bonchhub/community/feature/studyplan), [semester](app/src/main/java/org/bonchhub/community/feature/semester) | Diary, attestation, grade book, study plan, semester progress |
| [teachers](app/src/main/java/org/bonchhub/community/feature/teachers), [teachertags](app/src/main/java/org/bonchhub/community/feature/teachertags) | Teachers and reviews |
| [feed](app/src/main/java/org/bonchhub/community/feature/feed), [wall](app/src/main/java/org/bonchhub/community/feature/wall), [dating](app/src/main/java/org/bonchhub/community/feature/dating), [social](app/src/main/java/org/bonchhub/community/feature/social), [users](app/src/main/java/org/bonchhub/community/feature/users) | Feed, profile wall, dating, friends, users |
| [profile](app/src/main/java/org/bonchhub/community/feature/profile), [cardmetal](app/src/main/java/org/bonchhub/community/feature/cardmetal), [cardstickers](app/src/main/java/org/bonchhub/community/feature/cardstickers), [awards](app/src/main/java/org/bonchhub/community/feature/awards), [username](app/src/main/java/org/bonchhub/community/feature/username), [academicinfo](app/src/main/java/org/bonchhub/community/feature/academicinfo) | Profile, student card, awards |
| [auth](app/src/main/java/org/bonchhub/community/feature/auth), [identitylink](app/src/main/java/org/bonchhub/community/feature/identitylink), [university](app/src/main/java/org/bonchhub/community/feature/university) | Sign-in, linking the university account, auto attendance |
| [notifications](app/src/main/java/org/bonchhub/community/feature/notifications), [notificationfeed](app/src/main/java/org/bonchhub/community/feature/notificationfeed), [presence](app/src/main/java/org/bonchhub/community/feature/presence), [privacy](app/src/main/java/org/bonchhub/community/feature/privacy), [settings](app/src/main/java/org/bonchhub/community/feature/settings) | Notifications, online status, privacy, settings |
| [calendarsync](app/src/main/java/org/bonchhub/community/feature/calendarsync), [widgets](app/src/main/java/org/bonchhub/community/feature/widgets) | Classes in the phone calendar, widgets |
| [onboarding](app/src/main/java/org/bonchhub/community/feature/onboarding), [roadmap](app/src/main/java/org/bonchhub/community/feature/roadmap), [feedback](app/src/main/java/org/bonchhub/community/feature/feedback), [appstatus](app/src/main/java/org/bonchhub/community/feature/appstatus) | First launch, roadmap, suggestions, statistics |
| [core/network](app/src/main/java/org/bonchhub/community/core/network), [core/lkdirect](app/src/main/java/org/bonchhub/community/core/lkdirect) | Requests to the server and the university account ([notes](Documentation/Modules/Network.md)) |
| [core/designsystem](app/src/main/java/org/bonchhub/community/core/designsystem) | Theme and shared interface elements |
| [core/winter](app/src/main/java/org/bonchhub/community/core/winter) | Winter background from December to February |
| [core/mock](app/src/main/java/org/bonchhub/community/core/mock) | Shared demo data |

[Architecture](Documentation/Architecture.md) explains how the parts connect.

## A fork with real accounts

You need a server access key from the project owner. Then follow the [setup guide](Documentation/Configuration.md).

> [!WARNING]
> A fork author can technically read the university password entered in their build. Only install builds from people you trust.

## Bugs and suggestions

Use [Issues](https://github.com/RT666777/BonchHub-for-Android/issues), in Russian or English. Before a pull request, read the [rules](CONTRIBUTING.md) and the [development guide](Documentation/Development.md). Report vulnerabilities [privately](SECURITY.md).

## Use of AI

Most of the app was created with the help of AI. If you work on the code with an AI agent, please prefer Claude Opus or a higher-tier model. Ready prompts are [above](#run-it-with-an-ai-agent), instructions for agents are in [AGENTS.md](AGENTS.md).

## License

The code is under [Apache 2.0](LICENSE). It does not cover university branding, building plans or directories, see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). The campus directories include staff work contacts, which may be out of date.

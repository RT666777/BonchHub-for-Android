# Bonch Hub: guide for coding agents

Native Android app for students of SPbGUT, written in Kotlin and Jetpack Compose. The interface is in Russian. No server is included: the default build runs on demo data and needs no account.

## Started from a link

If the user gave you only a link to this repository and a short request, do this without asking for details:

1. Clone the repository into a new folder, unless you are already inside it.
2. Run `bash Scripts/setup.sh`. It checks the computer, builds the app and opens it on an emulator or a connected phone with demo data. The first build downloads libraries, so allow a long timeout.
3. If it prints `TODO` lines, tell the user in plain words what to install or click. Wait, then run it again.
4. Open the saved screenshot `build/screenshots/schedule-light.png`, check that it shows the timetable and show it to the user.
5. Continue with the rest of the request.

Do not run `sudo` yourself. Do not accept Android SDK licences for the user. Never ask for a university login or password: the demo needs neither.

The maintainers prefer Claude Opus or a higher-tier model for changes to this code. If you are a smaller model, tell the user before editing.

## Commands

| Task | Command | Needs |
|---|---|---|
| Check the computer, build and run | `bash Scripts/setup.sh` | Android Studio, an emulator or a phone |
| Fast checks, run before every commit | `bash Scripts/check.sh` | Python 3, Git |
| Build the demo | `./gradlew :app:assembleDebug` | Java 17+, Android SDK |
| Unit tests | `./gradlew :app:testDebugUnitTest` | Java 17+, Android SDK |
| Build, open a screen, save a screenshot | `bash Scripts/demo.sh menu/navigator` | An emulator or a phone |
| Install on a connected phone | `bash Scripts/install.sh` | A phone with USB debugging |
| Screenshots of the main screens | `bash Scripts/screenshots.sh` | An emulator |

Without the Android SDK you can only run the fast checks. Say in your report that the build was not run; CI builds and tests every push.

## Where things are

All Kotlin code is in `app/src/main/java/org/bonchhub/community/`.

| Path | Contents |
|---|---|
| `feature/` | One package per feature, split into `data/`, `domain/` and `ui/` |
| `core/` | Shared code: network, database, design system, time, notifications |
| `core/mock/` | Shared demo people, groups and timetable |
| `navigation/` | Destinations, tabs and links to screens |
| `core/network/` | HTTP clients and session. Read [its guide](Documentation/Modules/Network.md) before changing it |
| `feature/messenger/` | Chats. Read [its guide](Documentation/Modules/Messenger.md) before changing it |
| `feature/navigator/` | Campus map and routes. Read [its guide](Documentation/Modules/Navigator.md) before changing it |

Outside that folder: `app/src/main/assets/` holds maps, the search catalogue and the demo catalogue, `app/src/mock/assets/` is packed only into demo builds, `app/schemas/` is written by Room.

Step-by-step instructions for common work are in `.claude/skills/*/SKILL.md`. They are plain Markdown, so read them even if your tool does not load skills by itself: `setup`, `install-on-phone`, `run-demo`, `add-screen`, `add-demo-data`.

[Documentation/Features.md](Documentation/Features.md) maps every screen to its files, demo data and route. Start there.

## Rules

1. **Demo first.** Every feature must work with `BuildConfig.USE_MOCK_DATA` and no network. When you add a request, add its demo answer in the same change.
2. **No comments** in Kotlin, Gradle or XML files. Explain decisions in the pull request or in `Documentation/Modules/`. `check.sh` enforces this.
3. **No secrets or real students.** Keys belong in the ignored `local.properties`. Do not open, print or commit it. Invent people for demo data.
4. **Interface text is Russian**, short and addressed to a student. It lives in `res/values/strings.xml`. Match the wording of nearby screens.
5. **Keep changes narrow.** No drive-by formatting, renames or new dependencies.

## Things that break easily

- A remote data source has two implementations, `Mock…` and `Retrofit…`. A changed interface needs both.
- Changing a Room entity needs a higher database version and a migration in `core/database/BonchHubDatabase.kt`. Commit the new file in `app/schemas/`.
- Do not apply the Kotlin Gradle plugin: the Android Gradle plugin brings Kotlin itself.
- Time comes from `AppClock`, not from `LocalDate.now()`, or tests cannot control it.
- Links inside the app use the scheme `bonchhub`. The scheme registered in the system is `bonchhub-demo`. A new screen needs a route in `navigation/AppLink.kt` and an entry in `app/src/main/assets/search/catalog.json`.
- The minimum version is Android 10. Guard newer APIs with `Build.VERSION.SDK_INT`.
- The release build is shrunk by R8. Code reached by reflection needs a rule in `app/proguard-rules.pro`.

## Done means

- `bash Scripts/check.sh` passes, and so do the unit tests where the Android SDK is available.
- The screen opens in demo mode, in light and dark appearance.
- `Documentation/Features.md` is updated if a screen was added or moved.
- The report says what was checked and what was not.

Commit messages are in English, imperative, one subject line: `Show room photos in lesson details`.

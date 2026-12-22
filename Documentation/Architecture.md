# Architecture

One Gradle module, `app`. [BonchHubApplication](../app/src/main/java/org/bonchhub/community/BonchHubApplication.kt) starts Hilt and, in the demo, signs in the fictional student through [DemoFirstLaunch](../app/src/main/java/org/bonchhub/community/core/mock/DemoFirstLaunch.kt). [MainActivity](../app/src/main/java/org/bonchhub/community/MainActivity.kt) hosts one Compose tree. [BonchHubApp](../app/src/main/java/org/bonchhub/community/navigation/BonchHubApp.kt) owns the tabs and the navigation graph.

~~~mermaid
flowchart LR
    UI[Compose screen] --> VM[ViewModel]
    VM --> Repo[Repository]
    Repo --> Room[Room and DataStore]
    Repo --> Source[Remote data source]
    Source --> Mock[Mock: demo data]
    Source --> Api[Retrofit: server]
    Room --> Widget[Glance widgets]
~~~

## Layers

Each package in [feature](../app/src/main/java/org/bonchhub/community/feature) has up to three parts:

- `data/`: requests, storage and the repository. A Hilt module chooses between the `Mock…` and `Retrofit…` source by `BuildConfig.USE_MOCK_DATA`.
- `domain/`: models and rules without Android types. Most unit tests cover this part.
- `ui/`: Compose screens and view models.

Screens show stored data first and refresh it afterwards. Sections that are read as a whole are saved as documents by [core/database/cache](../app/src/main/java/org/bonchhub/community/core/database/cache). Schedule, tasks and chats have their own tables.

## Trace a feature

Start in [MenuCatalog](../app/src/main/java/org/bonchhub/community/feature/menu/ui/MenuCatalog.kt), which lists the menu sections. A search result carries a route from [catalog.json](../app/src/main/assets/search/catalog.json), parsed by [AppLink](../app/src/main/java/org/bonchhub/community/navigation/AppLink.kt). Destinations are declared in [Destinations](../app/src/main/java/org/bonchhub/community/navigation/Destinations.kt).

[MockUniversity](../app/src/main/java/org/bonchhub/community/core/mock/MockUniversity.kt) reads the fictional university from [catalog.json](../app/src/main/assets/mock/catalog.json), and [MockTimetable](../app/src/main/java/org/bonchhub/community/core/mock/MockTimetable.kt) builds the timetable. Check both the demo and the live source when changing a model.

---
name: add-demo-data
description: Make a Bonch Hub feature work in demo mode, without a server or an account.
---

1. Declare an interface for the remote data source, with a `Mock…` and a `Retrofit…` implementation. Choose between them in the Hilt module by `BuildConfig.USE_MOCK_DATA`. Follow `feature/tasks/data/TasksDataModule.kt`.
2. Answer in the shape of the server, so the mapping code runs in the demo too.
3. Take people, groups and subjects from `MockUniversitySource`. Invent new ones in `app/src/main/assets/mock/catalog.json`.
4. Build dates from `AppClock`, so the demo never looks out of date.
5. Make actions work too: sending, editing and deleting should change the demo state.
6. Large files such as pictures go to `app/src/mock/assets`, which is not packed into live builds.

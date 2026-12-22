---
name: add-screen
description: Add a new screen or menu section to Bonch Hub, with its route, search entry and demo data.
---

1. Create a package in `app/src/main/java/org/bonchhub/community/feature/` with `data/`, `domain/` and `ui/` as needed. Follow `feature/roadmap` for a small screen.
2. Declare a destination in `navigation/Destinations.kt` and add its `composable` in `navigation/BonchHubApp.kt`.
3. For a menu section, add an entry to `MenuEntry` and to its section in `feature/menu/ui/MenuCatalog.kt`.
4. Add the route in `navigation/AppLink.kt` and a case to `AppLinkTest`.
5. Add an entry with a `bonchhub://` link to `app/src/main/assets/search/catalog.json`.
6. Put the text into `app/src/main/res/values/strings.xml`.
7. Give the screen demo data; see the `add-demo-data` skill.
8. Add a row to `Documentation/Features.md`.
9. Run `bash Scripts/check.sh` and the unit tests, then `bash Scripts/demo.sh ROUTE` in light and dark appearance.

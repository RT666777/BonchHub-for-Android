# Navigator

Campus map with search and indoor routes for two buildings: `b22` and `m61`.

`assets/navigator/*.json` → `data/` loaders → `domain/` → `NavigatorViewModel` → `ui/`

- **One graph per building.** Stairs and lifts are ordinary weighted edges, so a route across floors needs no special case. Route modes filter edges; do not build separate graphs.
- **Distances follow corridors.** "Nearest" uses the graph, never a straight line through walls.
- **Lifts and outdoor paths are read from the graph**, not declared. `m61` has stairs only, so it offers no route modes.
- **Server points become ordinary places.** `CampusContentComposer` attaches them to the nearest corridor node, so search, cards and routes work unchanged. Overlay data that does not match the bundled plan is skipped silently by design.
- **Only `b22` has an overlay and timetable rooms.** `ScheduleRoomLocator` uses the bundled graph, so server data cannot change which room a class is in.
- **An open map never changes.** New overlay data is saved and shown the next time the screen opens.
- **The overlay is parsed before it is saved**, so a broken answer never replaces a good copy.
- **An unknown asset format is refused as a whole** instead of being read halfway.

The JSON files are generated. Do not reformat or edit them by hand. `NavigatorAssetsTest` checks the bundled files, and `Scripts/check.sh` expects contacts in both directories.

Preview: `bash Scripts/demo.sh menu/navigator`. The map needs a few seconds to load.

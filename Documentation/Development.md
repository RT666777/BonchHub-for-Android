# Development

Run `bash Scripts/setup.sh` after cloning. It checks the computer, builds the app and opens it on an emulator or a connected phone with demo data.

To work in Android Studio, open the project folder and choose the **app** configuration. Gradle runs on JDK 25 and downloads it by itself when it is missing.

| Check | Command |
|---|---|
| Files, comments, documentation links, app data | `bash Scripts/check.sh` |
| Unit tests | `./gradlew :app:testDebugUnitTest` |
| Release build with R8 | `./gradlew :app:assembleRelease` |
| Tests on a device | `./gradlew :app:connectedDebugAndroidTest` |

CI runs the first three on every push.

To open a screen and save a screenshot, run `bash Scripts/demo.sh menu/navigator`. [Features.md](Features.md) lists the routes. Let the map finish loading before capturing a screenshot. `FRESH=1` removes the demo app first and shows its first launch.

For a smoke test, open several days in the schedule, select another floor in the navigator, send a message in a sample conversation and check the profile. Then turn off the network and open the app again.

README screenshots come from the Screenshots workflow. Download them with `gh run download RUN_ID -D build/screenshots` and run `python3 Scripts/make_gallery.py`. `Scripts/make_cover.py` draws the cover and `Scripts/make_medals.py` draws the demo medals.
